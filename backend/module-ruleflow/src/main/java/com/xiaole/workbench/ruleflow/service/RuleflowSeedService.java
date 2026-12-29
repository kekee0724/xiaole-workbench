package com.xiaole.workbench.ruleflow.service;

import com.xiaole.workbench.ruleflow.dto.RuleflowDtos;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.NodeSpec;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.StartInstanceRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskActionRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.WorkflowUpsertRequest;
import com.xiaole.workbench.ruleflow.repository.RuleDefinitionRepository;
import com.xiaole.workbench.ruleflow.repository.WorkflowDefinitionRepository;
import com.xiaole.workbench.ruleflow.support.JsonSupport;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 规则流程模块幂等演示数据 seed：
 * - 风控规则组（黑名单/大额转人工/频次/设备风险/可信快速通过/默认）、抽奖金额阈值与重复参与拦截、
 *   敏感文档权限、员工任务超时、知识库发布门控；
 * - 报销流、请假流与业务联动流程定义；
 * - 命中日志与已完成/进行中/被驳回三类流转样例（全部为虚构演示标签，相对时间）。
 * 具体业务联动记录由各业务模块在自身 seed 中通过真实 service 调用生成，保证关联 ID 真实。
 */
@Service
public class RuleflowSeedService {

    private final RuleDefinitionRepository definitionRepository;
    private final WorkflowDefinitionRepository workflowDefinitionRepository;
    private final RuleEngineService ruleEngineService;
    private final WorkflowService workflowService;
    private final RuleflowIntegrationService integrationService;

    public RuleflowSeedService(
            RuleDefinitionRepository definitionRepository,
            WorkflowDefinitionRepository workflowDefinitionRepository,
            RuleEngineService ruleEngineService,
            WorkflowService workflowService,
            RuleflowIntegrationService integrationService) {
        this.definitionRepository = definitionRepository;
        this.workflowDefinitionRepository = workflowDefinitionRepository;
        this.ruleEngineService = ruleEngineService;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
    }

    @PostConstruct
    public void initialize() {
        var result = seedIfEmpty();
        System.out.println("[module-ruleflow] seed on startup: " + result);
    }

    @Transactional
    public synchronized Map<String, Object> seedIfEmpty() {
        if (definitionRepository.count() > 0 || workflowDefinitionRepository.count() > 0) {
            return Map.of("seeded", false, "idempotent", true,
                    "rules", definitionRepository.count(),
                    "workflows", workflowDefinitionRepository.count());
        }
        seedRules();
        seedWorkflows();
        seedRuleLogs();
        seedWorkflowSamples();
        return Map.of("seeded", true, "idempotent", false,
                "rules", definitionRepository.count(),
                "workflows", workflowDefinitionRepository.count());
    }

    private void seedRules() {
        // 风控规则组：按 priority 升序，FIRST_MATCH 命中首个规则
        createRule("risk_blacklist", "黑名单拦截", "risk_control",
                "高风险主体直接拦截；scenario=风控规则组-黑名单", 10,
                cond("OR",
                        cmp("platform", "EQ", "blacklist"),
                        cmp("riskScore", "GTE", 90)),
                List.of(action("INTERCEPT", "", "命中黑名单或风险分>=90", "黑名单/高风险拦截")));

        createRule("risk_large_manual", "大额转人工", "risk_control",
                "金额>=5000 转人工复核；scenario=风控规则组-大额", 20,
                cond("AND", cmp("amount", "GTE", 5000)),
                List.of(action("TAG", "", "LARGE_AMOUNT", "大额标记"),
                        action("ROUTE", "reviewChannel", "manual", "转人工复核")));

        createRule("risk_frequency_limit", "频次限制", "risk_control",
                "当日参与>=10 次拦截；scenario=风控规则组-频次", 30,
                cond("AND", cmp("dailyCount", "GTE", 10)),
                List.of(action("INTERCEPT", "", "当日参与频次超限", "频次拦截")));

        createRule("risk_device", "设备风险打标", "risk_control",
                "设备风险分>=80 打标；scenario=风控规则组-设备风险", 40,
                cond("AND", cmp("deviceRisk", "GTE", 80)),
                List.of(action("TAG", "", "DEVICE_RISK", "设备风险标记")));

        createRule("risk_trusted_fast", "可信快速通过", "risk_control",
                "可信主体走快速通道；scenario=风控规则组-可信", 90,
                cond("AND", cmp("trusted", "EQ", true)),
                List.of(action("ROUTE", "reviewChannel", "fast", "可信快速通道"),
                        action("BONUS", "", 10, "可信加分 +10")));

        createRule("risk_default", "默认放行", "risk_control",
                "兜底默认动作；scenario=风控规则组-默认", 100,
                cond("AND"),
                List.of(action("TAG", "", "DEFAULT_PASS", "默认放行")));

        // 抽奖领奖金额阈值：v1 阈值 200；v2 DRAFT 阈值 500，用于发布/回滚前后结论变化演示
        var threshold = ruleEngineService.createRule(new RuleflowDtos.RuleUpsertRequest(
                "lottery_claim_threshold", "抽奖领奖金额阈值", "lottery",
                "prizeValue>=200 走大额财务会签，否则小额主管一签；改规则阈值即可改审批链",
                true, "FIRST_MATCH",
                JsonSupport.write(cond("AND", cmp("prizeValue", "GTE", 200))),
                JsonSupport.write(List.of(
                        action("ROUTE", "approvalChain", "large", "大额财务会签"),
                        action("TAG", "", "LARGE_CLAIM", "大额领奖标记"))),
                10, "v1 阈值 200 元", true));
        ruleEngineService.createVersion("lottery_claim_threshold", new RuleflowDtos.VersionCreateRequest(
                JsonSupport.write(cond("AND", cmp("prizeValue", "GTE", 500))),
                JsonSupport.write(List.of(
                        action("ROUTE", "approvalChain", "large", "大额财务会签"),
                        action("TAG", "", "LARGE_CLAIM", "大额领奖标记"))),
                10, "FIRST_MATCH", "v2 草稿：阈值调高至 500 元（待发布）", false));

        createRule("lottery_duplicate_entry", "重复参与拦截", "lottery",
                "同一平台+同一活动重复登记/参与拦截并落命中日志", 10,
                cond("AND", cmp("duplicateCount", "GTE", 1), cmp("platform", "NOT_EMPTY", null)),
                List.of(action("INTERCEPT", "", "同一平台+同一活动重复参与，规则拦截", "重复参与拦截")));

        createRule("knowledge_sensitive_access", "敏感文档检索拦截", "knowledge",
                "restricted 文档对非 restricted 检索角色拦截并落命中日志", 10,
                cond("AND", cmp("documentAccessScope", "EQ", "restricted"),
                        cmp("requestedScope", "NE", "restricted")),
                List.of(action("INTERCEPT", "", "敏感文档仅 restricted 权限可见，已拦截检索", "敏感文档拦截")));

        createRule("knowledge_publish_gate", "知识库发布权限门控", "knowledge",
                "restricted 文档不得直接发布到 public 作用域", 20,
                cond("AND", cmp("accessScope", "EQ", "restricted"), cmp("targetScope", "EQ", "public")),
                List.of(action("INTERCEPT", "", "敏感文档不得发布至 public 作用域", "发布门控拦截")));

        createRule("executive_task_overdue", "员工任务超时判定", "executive",
                "任务超时>=60分钟且未完成则打标并路由催办", 10,
                cond("AND", cmp("overdueMinutes", "GTE", 60), cmp("status", "NE", "done")),
                List.of(action("TAG", "", "OVERDUE", "超时打标"),
                        action("ROUTE", "action", "REMIND", "触发催办")));
    }

    private void seedWorkflows() {
        saveWorkflow("knowledge_publish", "知识库发布审批", "解析完成 INDEXED → 审核 → 发布回调",
                List.of(startNode(), approvalNode("review", "内容审核", "demo-reviewer-01",
                        "SINGLE", 120, "INITIATOR", null), endNode()));
        saveWorkflow("expense_approval", "报销审批流", "金额>=5000 加总监节点（流程变量条件）",
                List.of(startNode(),
                        approvalNode("lead", "主管审批", "demo-lead-01", "SINGLE", 240, "INITIATOR", null),
                        approvalNode("director", "总监审批", "demo-director-01", "SINGLE", 240, "INITIATOR",
                                JsonSupport.write(cond("AND", cmp("amount", "GTE", 5000)))),
                        endNode()));
        saveWorkflow("leave_approval", "请假审批流", "天数>=3 加 HR 节点（流程变量条件）",
                List.of(startNode(),
                        approvalNode("hr", "HR 审批", "demo-hr-01", "SINGLE", 240, "INITIATOR",
                                JsonSupport.write(cond("AND", cmp("days", "GTE", 3)))),
                        approvalNode("lead", "主管审批", "demo-lead-01", "SINGLE", 240, "INITIATOR", null),
                        endNode()));
        saveWorkflow("lottery_claim_small", "小额领奖审批链", "小额：主管一签",
                List.of(startNode(),
                        approvalNode("lead", "主管一签", "demo-lead-01", "SINGLE", 720, "INITIATOR", null),
                        endNode()));
        saveWorkflow("lottery_claim_large", "大额领奖审批链", "大额：主管 + 财务会签（全部通过才流转）",
                List.of(startNode(),
                        new NodeSpec("joint", "主管与财务会签", "APPROVAL", "",
                                List.of("demo-lead-01", "demo-finance-01"), "ALL", null, 720,
                                "INITIATOR", null),
                        endNode()));
        saveWorkflow("executive_overdue_remind", "员工任务超时催办", "超时规则命中后生成催办待办并回调更新任务催办标记",
                List.of(startNode(),
                        approvalNode("remind", "超时催办确认", "demo-director-01", "SINGLE", 30, "INITIATOR", null),
                        endNode()));
    }

    /** 风控与规则冲突策略的演示命中/未命中日志（逐项解释）。 */
    private void seedRuleLogs() {
        ruleEngineService.evaluate(null, "risk_demo", "demo-risk-blacklist",
                Map.of("platform", "blacklist", "riskScore", 95, "amount", 200, "dailyCount", 1,
                        "deviceRisk", 20, "trusted", false));
        ruleEngineService.evaluate(null, "risk_demo", "demo-risk-large",
                Map.of("platform", "weibo", "riskScore", 30, "amount", 8000, "dailyCount", 2,
                        "deviceRisk", 30, "trusted", false));
        ruleEngineService.evaluate(null, "risk_demo", "demo-risk-trusted",
                Map.of("platform", "weibo", "riskScore", 10, "amount", 100, "dailyCount", 1,
                        "deviceRisk", 10, "trusted", true));
        ruleEngineService.evaluate(null, "risk_demo", "demo-risk-frequency",
                Map.of("platform", "weibo", "riskScore", 20, "amount", 100, "dailyCount", 12,
                        "deviceRisk", 10, "trusted", false));
    }

    /** 报销/请假流转样例：已完成、进行中、被驳回各有样例。 */
    private void seedWorkflowSamples() {
        integrationService.record("expense_approval", "module-ruleflow", "expense", "demo-expense-01",
                Map.of("amount", 3200, "scenario", "报销流-已完成-小额免总监"), "CALLBACK_OK", "演示样例预置");
        var expenseDone = workflowService.start(new StartInstanceRequest("expense_approval", "expense",
                "demo-expense-01", "报销单 demo-expense-01（3200元）", "demo-employee-01",
                Map.of("amount", 3200)));
        approveFirstPending(expenseDone.id(), "demo-lead-01", "小额报销通过", "seed-expense-done");

        integrationService.record("expense_approval", "module-ruleflow", "expense", "demo-expense-02",
                Map.of("amount", 12000, "scenario", "报销流-进行中-大额待总监"), "PENDING", "等待审批");
        var expenseRunning = workflowService.start(new StartInstanceRequest("expense_approval", "expense",
                "demo-expense-02", "报销单 demo-expense-02（12000元）", "demo-employee-02",
                Map.of("amount", 12000)));
        approveFirstPending(expenseRunning.id(), "demo-lead-01", "主管已通过，待总监", "seed-expense-run");

        integrationService.record("leave_approval", "module-ruleflow", "leave", "demo-leave-01",
                Map.of("days", 5, "scenario", "请假流-被驳回"), "PENDING", "等待审批");
        var leaveRejected = workflowService.start(new StartInstanceRequest("leave_approval", "leave",
                "demo-leave-01", "请假单 demo-leave-01（5天）", "demo-employee-03",
                Map.of("days", 5)));
        rejectFirstPending(leaveRejected.id(), "demo-hr-01", "排期冲突，退回发起人", "seed-leave-reject");

        integrationService.record("leave_approval", "module-ruleflow", "leave", "demo-leave-02",
                Map.of("days", 1, "scenario", "请假流-进行中-1天免HR"), "PENDING", "等待主管审批");
        workflowService.start(new StartInstanceRequest("leave_approval", "leave",
                "demo-leave-02", "请假单 demo-leave-02（1天）", "demo-employee-04",
                Map.of("days", 1)));
    }

    private void approveFirstPending(Long instanceId, String actor, String comment, String key) {
        var pending = workflowService.listTasks("PENDING", null).stream()
                .filter(t -> t.instanceId().equals(instanceId)).findFirst().orElseThrow();
        workflowService.approve(pending.id(),
                new TaskActionRequest(actor, comment, key, null, null));
    }

    private void rejectFirstPending(Long instanceId, String actor, String comment, String key) {
        var pending = workflowService.listTasks("PENDING", null).stream()
                .filter(t -> t.instanceId().equals(instanceId)).findFirst().orElseThrow();
        workflowService.reject(pending.id(),
                new TaskActionRequest(actor, comment, key, null, null));
    }

    private void createRule(String code, String name, String category, String description,
            int priority, Map<String, Object> conditions, List<Map<String, Object>> actions) {
        ruleEngineService.createRule(new RuleflowDtos.RuleUpsertRequest(
                code, name, category, description, true, "FIRST_MATCH",
                JsonSupport.write(conditions), JsonSupport.write(actions),
                priority, "seed 初始版本", true));
    }

    private void saveWorkflow(String code, String name, String description, List<NodeSpec> nodes) {
        workflowService.upsertDefinition(new WorkflowUpsertRequest(code, name, description, true, nodes));
    }

    private static Map<String, Object> cond(String combinator, Map<String, Object>... items) {
        return Map.of("combinator", combinator, "conditions", List.of(items));
    }

    private static Map<String, Object> cmp(String field, String operator, Object value) {
        return value == null
                ? Map.of("field", field, "operator", operator)
                : Map.of("field", field, "operator", operator, "value", value);
    }

    private static Map<String, Object> action(String type, String key, Object value, String label) {
        return key.isEmpty()
                ? Map.of("type", type, "value", value, "label", label)
                : Map.of("type", type, "key", key, "value", value, "label", label);
    }

    private static NodeSpec startNode() {
        return new NodeSpec("start", "发起", "START", "demo-employee-01", null,
                "SINGLE", null, null, null, null);
    }

    private static NodeSpec endNode() {
        return new NodeSpec("end", "结束", "END", "", null,
                "SINGLE", null, null, null, null);
    }

    private static NodeSpec approvalNode(String key, String name, String assignee,
            String approveMode, int timeoutMinutes, String onReject, String conditionJson) {
        return new NodeSpec(key, name, "APPROVAL", assignee, null,
                approveMode, conditionJson, timeoutMinutes, onReject, null);
    }
}
