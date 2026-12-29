package com.xiaole.workbench.lottery.service;

import com.xiaole.workbench.lottery.entity.LotteryEntry;
import com.xiaole.workbench.lottery.repository.LotteryRepository;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.DecisionSummary;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.StartInstanceRequest;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.RuleflowIntegrationService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 抽奖看板 ↔ 规则流程引擎联动：
 * - 领奖金额阈值规则决定审批链（小额主管一签 / 大额主管+财务会签），改规则阈值即可改链路；
 * - 重复参与拦截规则在同一平台+同一活动重复登记/参与时拦截并落命中日志；
 * - 流程终态回调更新 resultNote 与集成事件。
 * 同进程 Service 调用，生产环境可替换为消息队列事件。
 */
@Service
public class LotteryIntegrationService {

    private final LotteryRepository repository;
    private final RuleEngineService ruleEngineService;
    private final WorkflowService workflowService;
    private final RuleflowIntegrationService integrationService;

    public LotteryIntegrationService(
            LotteryRepository repository,
            RuleEngineService ruleEngineService,
            WorkflowService workflowService,
            RuleflowIntegrationService integrationService) {
        this.repository = repository;
        this.ruleEngineService = ruleEngineService;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
    }

    /** 重复参与/重复登记规则判定，命中 INTERCEPT 时返回明确拦截原因（已落命中日志）。 */
    public String checkDuplicate(String platform, String organizer, String title, long duplicateCount) {
        DecisionSummary decision = ruleEngineService.evaluateForIntegration(
                "lottery_duplicate_entry", "lottery_entry",
                platform + ":" + organizer + ":" + title,
                Map.of("platform", platform == null ? "" : platform,
                        "organizer", organizer == null ? "" : organizer,
                        "title", title == null ? "" : title,
                        "duplicateCount", duplicateCount));
        if (decision.intercepted()) {
            integrationService.record("lottery_duplicate_intercept", "module-lottery",
                    "lottery_entry", platform + ":" + organizer + ":" + title,
                    Map.of("platform", platform == null ? "" : platform,
                            "organizer", organizer == null ? "" : organizer,
                            "title", title == null ? "" : title,
                            "duplicateCount", duplicateCount),
                    "INTERCEPTED", decision.interceptReason());
        }
        return decision.intercepted() ? decision.interceptReason() : "";
    }

    /** 中奖条目发起领奖审批；金额阈值规则输出 approvalChain=large/small 决定流程定义。 */
    @Transactional
    public Map<String, Object> claim(long entryId) {
        LotteryEntry entry = repository.findById(entryId)
                .orElseThrow(() -> new IllegalArgumentException("抽奖记录不存在: " + entryId));
        if (!"won".equals(entry.getStatus())) {
            throw new IllegalArgumentException("仅 status=won 的中奖条目可发起领奖审批");
        }
        long duplicateCount = Math.max(0, repository.countByPlatformAndOrganizerAndTitle(
                entry.getPlatform(), entry.getOrganizer(), entry.getTitle()) - 1);
        String interceptReason = checkDuplicate(entry.getPlatform(), entry.getOrganizer(),
                entry.getTitle(), duplicateCount);
        if (!interceptReason.isEmpty()) {
            throw new IllegalArgumentException("规则拦截：" + interceptReason);
        }
        double prizeValue = entry.getPrizeValue() == null ? 0 : entry.getPrizeValue();
        DecisionSummary threshold = ruleEngineService.evaluateForIntegration(
                "lottery_claim_threshold", "lottery_entry", String.valueOf(entryId),
                Map.of("prizeValue", prizeValue, "platform", entry.getPlatform(),
                        "title", entry.getTitle()));
        String chain = String.valueOf(threshold.routes().getOrDefault("approvalChain", "small"));
        String definitionCode = "large".equals(chain) ? "lottery_claim_large" : "lottery_claim_small";
        IntegrationEvent event = integrationService.record(
                definitionCode, "module-lottery", "lottery_entry", String.valueOf(entryId),
                Map.of("entryId", entryId, "prizeValue", prizeValue, "approvalChain", chain,
                        "title", entry.getTitle(), "prize", entry.getPrize()),
                "PENDING", "金额阈值规则判定 chain=" + chain);
        var instance = workflowService.start(new StartInstanceRequest(
                definitionCode, "lottery_entry", String.valueOf(entryId),
                "领奖审批（" + chain + "）：" + entry.getTitle(), "demo-employee-01",
                Map.of("entryId", entryId, "prizeValue", prizeValue,
                        "approvalChain", chain, "definitionCode", definitionCode)));
        entry.setResultNote("领奖审批中（" + chain + "，流程 #" + instance.id() + "）");
        repository.save(entry);
        return Map.of("entryId", entryId, "approvalChain", chain,
                "definitionCode", definitionCode, "instanceId", instance.id(),
                "eventId", event.getId(), "prizeValue", prizeValue);
    }

    @Transactional
    public void onApproved(IntegrationEvent event) {
        repository.findById(Long.parseLong(event.getBusinessId())).ifPresent(entry -> {
            String chain = String.valueOf(
                    com.xiaole.workbench.ruleflow.support.JsonSupport.map(event.getPayloadJson())
                            .getOrDefault("approvalChain", "small"));
            entry.setResultNote("领奖审批通过（" + chain + "，流程回调，事件 #" + event.getId() + "）");
            repository.save(entry);
        });
    }

    @Transactional
    public void onRejected(IntegrationEvent event, String reason) {
        repository.findById(Long.parseLong(event.getBusinessId())).ifPresent(entry -> {
            entry.setResultNote("领奖审批驳回：" + reason);
            repository.save(entry);
        });
    }
}
