package com.xiaole.workbench.ruleflow.service;

import com.xiaole.workbench.ruleflow.dto.RuleflowDtos;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.ApproveResult;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.HistoryDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.InstanceDetailDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.InstanceDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.NodeSpec;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.RemindResult;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.StartInstanceRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskActionRequest;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.WorkflowDefinitionDto;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.WorkflowUpsertRequest;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.entity.WorkflowDefinition;
import com.xiaole.workbench.ruleflow.entity.WorkflowInstance;
import com.xiaole.workbench.ruleflow.entity.WorkflowTask;
import com.xiaole.workbench.ruleflow.entity.WorkflowTaskHistory;
import com.xiaole.workbench.ruleflow.repository.WorkflowDefinitionRepository;
import com.xiaole.workbench.ruleflow.repository.WorkflowInstanceRepository;
import com.xiaole.workbench.ruleflow.repository.WorkflowTaskHistoryRepository;
import com.xiaole.workbench.ruleflow.repository.WorkflowTaskRepository;
import com.xiaole.workbench.ruleflow.support.BusinessCallback;
import com.xiaole.workbench.ruleflow.support.ConditionEvaluator;
import com.xiaole.workbench.ruleflow.support.JsonSupport;
import com.xiaole.workbench.ruleflow.support.RuleflowConflictException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 流程引擎状态机：串行审批、并行会签（ALL）、或签（ANY）、驳回退回（INITIATOR/PREVIOUS）、
 * 转办、超时催办、实例级流程变量、完整审批历史、幂等防重复流转与乐观锁防并发覆盖。
 * 终态通过 BusinessCallback 同进程回调业务模块；生产环境改为消费 IntegrationEvent 消息队列。
 */
@Service
public class WorkflowService {

    private static final Logger log = LoggerFactory.getLogger(WorkflowService.class);

    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowInstanceRepository instanceRepository;
    private final WorkflowTaskRepository taskRepository;
    private final WorkflowTaskHistoryRepository historyRepository;
    private final RuleflowIntegrationService integrationService;
    private final ObjectProvider<BusinessCallback> callbackProvider;

    public WorkflowService(
            WorkflowDefinitionRepository definitionRepository,
            WorkflowInstanceRepository instanceRepository,
            WorkflowTaskRepository taskRepository,
            WorkflowTaskHistoryRepository historyRepository,
            RuleflowIntegrationService integrationService,
            ObjectProvider<BusinessCallback> callbackProvider) {
        this.definitionRepository = definitionRepository;
        this.instanceRepository = instanceRepository;
        this.taskRepository = taskRepository;
        this.historyRepository = historyRepository;
        this.integrationService = integrationService;
        this.callbackProvider = callbackProvider;
    }

    public List<WorkflowDefinitionDto> listDefinitions() {
        return definitionRepository.findAll().stream().map(this::toDefinitionDto).toList();
    }

    @Transactional
    public WorkflowDefinitionDto upsertDefinition(WorkflowUpsertRequest req) {
        if (req == null || req.code() == null || req.code().isBlank()) {
            throw new IllegalArgumentException("流程 code 不能为空");
        }
        String nodes = JsonSupport.write(req.nodes() == null ? List.of() : req.nodes());
        WorkflowDefinition def = definitionRepository.findByCode(req.code().trim()).orElseGet(WorkflowDefinition::new);
        def.setCode(req.code().trim());
        def.setName(req.name() == null || req.name().isBlank() ? def.getCode() : req.name().trim());
        def.setDescription(req.description() == null ? "" : req.description().trim());
        def.setNodesJson(nodes);
        def.setEnabled(req.enabled() == null || req.enabled());
        if (def.getVersion() == 0) def.setVersion(1);
        else def.setVersion(def.getVersion() + 1);
        return toDefinitionDto(definitionRepository.save(def));
    }

    public List<InstanceDto> listInstances(String status, String businessType, String businessId) {
        List<WorkflowInstance> items = instanceRepository.findAllByOrderByIdDesc();
        return items.stream()
                .filter(i -> status == null || status.isBlank() || i.getStatus().equals(status))
                .filter(i -> businessType == null || businessType.isBlank() || i.getBusinessType().equals(businessType))
                .filter(i -> businessId == null || businessId.isBlank() || i.getBusinessId().equals(businessId))
                .map(this::toInstanceDto).toList();
    }

    public InstanceDetailDto instanceDetail(long id) {
        WorkflowInstance instance = requireInstance(id);
        List<TaskDto> tasks = taskRepository.findByInstanceIdOrderByIdAsc(id).stream()
                .map(this::toTaskDto).toList();
        List<HistoryDto> history = historyRepository.findByInstanceIdOrderByIdAsc(id).stream()
                .map(this::toHistoryDto).toList();
        List<RuleflowDtos.EventDto> events = integrationService.listEvents(
                null, instance.getBusinessType(), instance.getBusinessId(), 50);
        return new InstanceDetailDto(toInstanceDto(instance), tasks, history, events);
    }

    public List<HistoryDto> instanceHistory(long id) {
        requireInstance(id);
        return historyRepository.findByInstanceIdOrderByIdAsc(id).stream()
                .map(this::toHistoryDto).toList();
    }

    public List<TaskDto> listTasks(String status, String assignee) {
        if (assignee != null && !assignee.isBlank()) {
            return taskRepository.findByAssigneeOrderByIdDesc(assignee.trim()).stream()
                    .filter(t -> status == null || status.isBlank() || t.getStatus().equals(status))
                    .map(this::toTaskDto).toList();
        }
        if (status != null && !status.isBlank()) {
            return taskRepository.findByStatusOrderByIdAsc(status.trim()).stream()
                    .map(this::toTaskDto).toList();
        }
        return taskRepository.findAllByOrderByIdDesc().stream().map(this::toTaskDto).toList();
    }

    /** 发起流程实例：按节点条件与流程变量激活首个审批节点。 */
    @Transactional
    public InstanceDto start(StartInstanceRequest req) {
        if (req == null || req.definitionCode() == null || req.definitionCode().isBlank()) {
            throw new IllegalArgumentException("definitionCode 不能为空");
        }
        WorkflowDefinition def = definitionRepository.findByCode(req.definitionCode().trim())
                .orElseThrow(() -> new IllegalArgumentException("流程定义不存在: " + req.definitionCode()));
        if (!def.isEnabled()) throw new IllegalArgumentException("流程定义已停用: " + def.getCode());
        List<NodeSpec> nodes = parseNodes(def.getNodesJson());
        Map<String, Object> variables = req.variables() == null ? Map.of() : req.variables();
        WorkflowInstance instance = new WorkflowInstance();
        instance.setDefinitionCode(def.getCode());
        instance.setBusinessType(req.businessType() == null ? "general" : req.businessType());
        instance.setBusinessId(req.businessId() == null ? "" : req.businessId());
        instance.setTitle(req.title() == null || req.title().isBlank()
                ? def.getName() + " #" + req.businessId() : req.title().trim());
        instance.setStatus("RUNNING");
        instance.setCurrentNodeKey("");
        instance.setVariablesJson(JsonSupport.write(variables));
        instance.setStartedBy(req.startedBy() == null || req.startedBy().isBlank()
                ? "demo-employee-01" : req.startedBy().trim());
        instance = instanceRepository.save(instance);
        saveHistory(instance.getId(), 0L, instance.getStartedBy(), "START",
                "发起流程 " + def.getCode(), Map.of("variables", variables));
        activateNextNode(instance, nodes, -1);
        return toInstanceDto(requireInstance(instance.getId()));
    }

    /** 审批通过：幂等键 + 状态校验 + 乐观锁；会签全部通过才流转，或签任一通过即流转。 */
    @Transactional
    public ApproveResult approve(long taskId, TaskActionRequest req) {
        String key = idempotencyKey(req);
        if (!key.isEmpty()) {
            var existing = historyRepository.findFirstByIdempotencyKey(key);
            if (existing.isPresent()) {
                WorkflowTask task = taskRepository.findById(taskId).orElse(null);
                return new ApproveResult(true, "幂等命中：该请求已处理，未重复流转",
                        toInstanceDto(requireInstance(existing.get().getInstanceId())),
                        false, false, task == null ? null : toTaskDto(task));
            }
        }
        WorkflowTask task = requireTask(taskId);
        checkVersion(task, req);
        if (!"PENDING".equals(task.getStatus())) {
            return new ApproveResult(true, "任务已处理（status=" + task.getStatus() + "），未重复流转",
                    toInstanceDto(requireInstance(task.getInstanceId())), false, false, toTaskDto(task));
        }
        WorkflowInstance instance = requireInstance(task.getInstanceId());
        if (!"RUNNING".equals(instance.getStatus())) {
            throw new RuleflowConflictException("流程实例已结束，无法继续审批");
        }
        WorkflowDefinition def = definitionRepository.findByCode(instance.getDefinitionCode())
                .orElseThrow(() -> new IllegalArgumentException("流程定义不存在"));
        List<NodeSpec> nodes = parseNodes(def.getNodesJson());
        NodeSpec node = findNode(nodes, task.getNodeKey());

        task.setStatus("APPROVED");
        task.setAction("APPROVE");
        task.setComment(req == null || req.comment() == null ? "" : req.comment().trim());
        task.setIdempotencyKey(key);
        task = taskRepository.saveAndFlush(task);
        saveHistory(instance.getId(), task.getId(), actor(req, task.getAssignee()), "APPROVE",
                task.getComment(), key, Map.of("idempotencyKey", key, "nodeKey", task.getNodeKey()));

        boolean nodeCompleted = completeNodeIfNeeded(instance, node, task);
        if (!nodeCompleted) {
            return new ApproveResult(false, "会签进行中：本节点仍有待签任务，流程未流转",
                    toInstanceDto(instance), false, false, toTaskDto(task));
        }
        int nodeIndex = indexOfNode(nodes, task.getNodeKey());
        boolean advanced = activateNextNode(instance, nodes, nodeIndex);
        return new ApproveResult(false, advanced ? "审批通过，流程已流转" : "审批通过，流程已结束",
                toInstanceDto(requireInstance(instance.getId())), true, advanced, toTaskDto(task));
    }

    /** 驳回：INITIATOR 退回发起人并终态回调；PREVIOUS 退回上一审批节点重建任务并留痕。 */
    @Transactional
    public ApproveResult reject(long taskId, TaskActionRequest req) {
        String key = idempotencyKey(req);
        if (!key.isEmpty()) {
            var existing = historyRepository.findFirstByIdempotencyKey(key);
            if (existing.isPresent()) {
                WorkflowTask task = taskRepository.findById(taskId).orElse(null);
                return new ApproveResult(true, "幂等命中：该请求已处理，未重复驳回",
                        toInstanceDto(requireInstance(existing.get().getInstanceId())),
                        false, false, task == null ? null : toTaskDto(task));
            }
        }
        WorkflowTask task = requireTask(taskId);
        checkVersion(task, req);
        if (!"PENDING".equals(task.getStatus())) {
            return new ApproveResult(true, "任务已处理（status=" + task.getStatus() + "），未重复驳回",
                    toInstanceDto(requireInstance(task.getInstanceId())), false, false, toTaskDto(task));
        }
        WorkflowInstance instance = requireInstance(task.getInstanceId());
        WorkflowDefinition def = definitionRepository.findByCode(instance.getDefinitionCode())
                .orElseThrow(() -> new IllegalArgumentException("流程定义不存在"));
        List<NodeSpec> nodes = parseNodes(def.getNodesJson());
        NodeSpec node = findNode(nodes, task.getNodeKey());
        String reason = req == null || req.comment() == null || req.comment().isBlank()
                ? "审批驳回" : req.comment().trim();

        task.setStatus("REJECTED");
        task.setAction("REJECT");
        task.setComment(reason);
        task.setIdempotencyKey(key);
        task = taskRepository.saveAndFlush(task);
        saveHistory(instance.getId(), task.getId(), actor(req, task.getAssignee()), "REJECT",
                reason, key, Map.of("idempotencyKey", key, "nodeKey", task.getNodeKey()));
        cancelNodeRemaining(instance.getId(), task.getNodeKey(), task.getId());

        boolean toPrevious = "PREVIOUS".equalsIgnoreCase(node.onReject() == null ? "" : node.onReject());
        int nodeIndex = indexOfNode(nodes, task.getNodeKey());
        if (toPrevious && nodeIndex > 0) {
            for (int i = nodeIndex - 1; i >= 0; i--) {
                NodeSpec prev = nodes.get(i);
                if ("APPROVAL".equalsIgnoreCase(prev.type())) {
                    instance.setCurrentNodeKey(prev.key());
                    instanceRepository.save(instance);
                    createTasksForNode(instance, prev);
                    saveHistory(instance.getId(), task.getId(), "system", "RETURN_TO_PREVIOUS",
                            "驳回退回上一节点 " + prev.name(), Map.of("from", task.getNodeKey(), "to", prev.key()));
                    return new ApproveResult(false, "已退回上一节点 " + prev.name(),
                            toInstanceDto(requireInstance(instance.getId())), true, true, toTaskDto(task));
                }
            }
        }
        finishInstance(instance, "REJECTED", reason);
        return new ApproveResult(false, "已驳回并退回发起人，业务状态回调已执行",
                toInstanceDto(requireInstance(instance.getId())), true, false, toTaskDto(task));
    }

    /** 转办：原任务置 TRANSFERRED，同节点生成新处理人任务并留痕。 */
    @Transactional
    public TaskDto transfer(long taskId, TaskActionRequest req) {
        if (req == null || req.toAssignee() == null || req.toAssignee().isBlank()) {
            throw new IllegalArgumentException("转办需要指定 toAssignee");
        }
        WorkflowTask task = requireTask(taskId);
        checkVersion(task, req);
        if (!"PENDING".equals(task.getStatus())) {
            throw new RuleflowConflictException("仅 PENDING 任务可转办，当前状态: " + task.getStatus());
        }
        String comment = req.comment() == null ? "" : req.comment().trim();
        task.setStatus("TRANSFERRED");
        task.setAction("TRANSFER");
        task.setComment(comment);
        task = taskRepository.saveAndFlush(task);
        saveHistory(task.getInstanceId(), task.getId(), actor(req, task.getAssignee()), "TRANSFER",
                "转办给 " + req.toAssignee().trim() + (comment.isEmpty() ? "" : "：" + comment),
                Map.of("toAssignee", req.toAssignee().trim()));

        WorkflowTask next = newTask(requireInstance(task.getInstanceId()), task.getNodeKey(),
                task.getNodeName(), req.toAssignee().trim(), task.getApproveMode(), task.getDueAt());
        return toTaskDto(taskRepository.save(next));
    }

    /** 手动催办单个待办任务，记录催办次数与时间。 */
    @Transactional
    public TaskDto remind(long taskId, String actor) {
        WorkflowTask task = requireTask(taskId);
        if (!"PENDING".equals(task.getStatus())) {
            throw new IllegalArgumentException("仅 PENDING 任务可催办，当前状态: " + task.getStatus());
        }
        task.setReminderCount(task.getReminderCount() + 1);
        task.setLastRemindedAt(LocalDateTime.now());
        task = taskRepository.save(task);
        saveHistory(task.getInstanceId(), task.getId(), actor == null ? "system" : actor,
                "REMIND", "超时催办第 " + task.getReminderCount() + " 次",
                Map.of("reminderCount", task.getReminderCount(), "dueAt",
                        task.getDueAt() == null ? "" : task.getDueAt().toString()));
        return toTaskDto(task);
    }

    /** 超时扫描：对每个到期未完成任务记录催办，不自动通过（自动通过默认关闭）。 */
    @Transactional
    public RemindResult scanTimeouts() {
        LocalDateTime now = LocalDateTime.now();
        List<TaskDto> reminded = new ArrayList<>();
        for (WorkflowTask task : taskRepository.findByStatusOrderByIdAsc("PENDING")) {
            if (task.getDueAt() != null && !task.getDueAt().isAfter(now)) {
                reminded.add(remind(task.getId(), "timeout-scanner"));
            }
        }
        return new RemindResult(reminded.size(), reminded,
                reminded.isEmpty() ? "无到期任务" : "已催办 " + reminded.size() + " 条到期任务（不自动通过）");
    }

    private boolean completeNodeIfNeeded(WorkflowInstance instance, NodeSpec node, WorkflowTask approved) {
        if (node == null || !"ALL".equalsIgnoreCase(node.approveMode() == null ? "" : node.approveMode())) {
            cancelNodeRemaining(instance.getId(), approved.getNodeKey(), approved.getId());
            return true;
        }
        List<WorkflowTask> pending = taskRepository.findByInstanceIdAndNodeKeyAndStatusOrderByIdAsc(
                instance.getId(), approved.getNodeKey(), "PENDING");
        return pending.isEmpty();
    }

    private void cancelNodeRemaining(Long instanceId, String nodeKey, Long excludeTaskId) {
        for (WorkflowTask other : taskRepository.findByInstanceIdAndNodeKeyAndStatusOrderByIdAsc(
                instanceId, nodeKey, "PENDING")) {
            if (other.getId().equals(excludeTaskId)) continue;
            other.setStatus("CANCELLED");
            other.setAction("SKIPPED");
            taskRepository.save(other);
            saveHistory(instanceId, other.getId(), "system", "CANCEL",
                    "节点已由其他处理人完成，取消剩余待办", Map.of("nodeKey", nodeKey));
        }
    }

    /** 激活下一满足条件的审批节点；若遍历至 END 则实例通过并回调业务状态。 */
    private boolean activateNextNode(WorkflowInstance instance, List<NodeSpec> nodes, int fromIndex) {
        Map<String, Object> variables = JsonSupport.map(instance.getVariablesJson());
        for (int i = fromIndex + 1; i < nodes.size(); i++) {
            NodeSpec node = nodes.get(i);
            if ("END".equalsIgnoreCase(node.type())) {
                finishInstance(instance, "APPROVED", "全部节点通过");
                return false;
            }
            if (!"APPROVAL".equalsIgnoreCase(node.type())) continue;
            if (!conditionPass(node.conditionJson(), variables)) {
                saveHistory(instance.getId(), 0L, "system", "SKIP_NODE",
                        "节点 " + node.name() + " 条件不满足，自动跳过",
                        Map.of("nodeKey", node.key(), "variables", variables));
                continue;
            }
            instance.setCurrentNodeKey(node.key());
            instanceRepository.save(instance);
            createTasksForNode(instance, node);
            saveHistory(instance.getId(), 0L, "system", "NODE_ENTERED",
                    "进入节点 " + node.name() + "（" + (node.approveMode() == null ? "SINGLE" : node.approveMode()) + "）",
                    Map.of("nodeKey", node.key(), "assignees", assignees(node)));
            return true;
        }
        finishInstance(instance, "APPROVED", "全部节点通过");
        return false;
    }

    private void createTasksForNode(WorkflowInstance instance, NodeSpec node) {
        LocalDateTime due = node.timeoutMinutes() == null || node.timeoutMinutes() <= 0
                ? null : LocalDateTime.now().plusMinutes(node.timeoutMinutes());
        for (String assignee : assignees(node)) {
            taskRepository.save(newTask(instance, node.key(), node.name(), assignee,
                    node.approveMode() == null ? "SINGLE" : node.approveMode().toUpperCase(), due));
        }
    }

    private WorkflowTask newTask(
            WorkflowInstance instance, String nodeKey, String nodeName,
            String assignee, String approveMode, LocalDateTime dueAt) {
        WorkflowTask task = new WorkflowTask();
        task.setInstanceId(instance.getId());
        task.setNodeKey(nodeKey);
        task.setNodeName(nodeName);
        task.setAssignee(assignee);
        task.setStatus("PENDING");
        task.setApproveMode(approveMode);
        task.setDueAt(dueAt);
        return task;
    }

    private void finishInstance(WorkflowInstance instance, String status, String reason) {
        if ("RUNNING".equals(instance.getStatus())) {
            instance.setStatus(status);
            instance.setCurrentNodeKey("");
            instanceRepository.save(instance);
            for (WorkflowTask pending : taskRepository.findByStatusOrderByIdAsc("PENDING")) {
                if (pending.getInstanceId().equals(instance.getId())) {
                    pending.setStatus("CANCELLED");
                    pending.setAction("PROCESS_FINISHED");
                    taskRepository.save(pending);
                }
            }
            saveHistory(instance.getId(), 0L, "system", status, reason, Map.of());
            dispatchCallback(instance, status, reason);
        }
    }

    /** 同进程回调分发：按 businessType/businessId 找到 PENDING 联动事件并调用匹配 BusinessCallback。 */
    private void dispatchCallback(WorkflowInstance instance, String status, String reason) {
        IntegrationEvent event = integrationService.latestPending(
                instance.getBusinessType(), instance.getBusinessId(), instance.getDefinitionCode());
        if (event == null) return;
        boolean approved = "APPROVED".equals(status);
        for (BusinessCallback callback : callbackProvider.orderedStream().toList()) {
            List<String> supported = List.of(callback.eventType().split(","));
            if (!supported.contains(event.getEventType())) continue;
            try {
                if (approved) callback.onApproved(event);
                else callback.onRejected(event, reason);
                integrationService.updateStatus(event,
                        approved ? "CALLBACK_OK" : "CALLBACK_REJECTED",
                        (approved ? "审批通过回调成功：" : "审批驳回回调成功：") + reason);
            } catch (RuntimeException ex) {
                log.warn("business callback failed: event={}, type={}", event.getId(), event.getEventType(), ex);
                integrationService.updateStatus(event, "CALLBACK_FAILED", ex.getMessage());
            }
        }
    }

    private void saveHistory(Long instanceId, Long taskId, String actor,
            String action, String comment, Map<String, Object> detail) {
        saveHistory(instanceId, taskId, actor, action, comment, "", detail);
    }

    private void saveHistory(Long instanceId, Long taskId, String actor,
            String action, String comment, String idempotencyKey, Map<String, Object> detail) {
        WorkflowTaskHistory history = new WorkflowTaskHistory();
        history.setInstanceId(instanceId);
        history.setTaskId(taskId == null ? 0L : taskId);
        history.setActor(actor == null ? "" : actor);
        history.setAction(action);
        history.setComment(comment == null ? "" : comment);
        history.setIdempotencyKey(idempotencyKey == null ? "" : idempotencyKey);
        history.setDetailJson(JsonSupport.write(detail == null ? Map.of() : detail));
        historyRepository.save(history);
    }

    private void checkVersion(WorkflowTask task, TaskActionRequest req) {
        if (req != null && req.expectedVersion() != null
                && !req.expectedVersion().equals(task.getVersion())) {
            throw new RuleflowConflictException("乐观锁冲突：任务已由其他请求更新（expected v"
                    + req.expectedVersion() + ", current v" + task.getVersion() + "）");
        }
    }

    private boolean conditionPass(String conditionJson, Map<String, Object> variables) {
        return conditionJson == null || conditionJson.isBlank()
                || ConditionEvaluator.evaluate(conditionJson, variables).passed();
    }

    private static List<String> assignees(NodeSpec node) {
        if (node == null) return List.of("demo-employee-01");
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (node.assignees() != null) {
            for (String s : node.assignees()) {
                if (s != null && !s.isBlank()) result.add(s.trim());
            }
        }
        if (node.assignee() != null && !node.assignee().isBlank()) {
            for (String s : node.assignee().split(",")) {
                if (!s.isBlank()) result.add(s.trim());
            }
        }
        if (result.isEmpty()) result.add("demo-employee-01");
        return new ArrayList<>(result);
    }

    private static String idempotencyKey(TaskActionRequest req) {
        return req == null || req.idempotencyKey() == null ? "" : req.idempotencyKey().trim();
    }

    private static String actor(TaskActionRequest req, String fallback) {
        return req == null || req.actor() == null || req.actor().isBlank() ? fallback : req.actor().trim();
    }

    private static List<NodeSpec> parseNodes(String nodesJson) {
        return JsonSupport.read(nodesJson,
                new com.fasterxml.jackson.core.type.TypeReference<List<NodeSpec>>() {});
    }

    private static NodeSpec findNode(List<NodeSpec> nodes, String key) {
        for (NodeSpec n : nodes) {
            if (n.key().equals(key)) return n;
        }
        return null;
    }

    private static int indexOfNode(List<NodeSpec> nodes, String key) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).key().equals(key)) return i;
        }
        return -1;
    }

    private WorkflowInstance requireInstance(long id) {
        return instanceRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("流程实例不存在: " + id));
    }

    private WorkflowTask requireTask(long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("流程任务不存在: " + id));
    }

    private WorkflowDefinitionDto toDefinitionDto(WorkflowDefinition def) {
        return new WorkflowDefinitionDto(def.getId(), def.getCode(), def.getName(),
                def.getDescription(), def.getVersion(), def.isEnabled(),
                parseNodes(def.getNodesJson()), def.getCreatedAt(), def.getUpdatedAt());
    }

    private InstanceDto toInstanceDto(WorkflowInstance i) {
        return new InstanceDto(i.getId(), i.getDefinitionCode(), i.getBusinessType(),
                i.getBusinessId(), i.getTitle(), i.getStatus(), i.getCurrentNodeKey(),
                JsonSupport.map(i.getVariablesJson()), i.getVersion(), i.getStartedBy(),
                i.getCreatedAt(), i.getUpdatedAt());
    }

    private TaskDto toTaskDto(WorkflowTask t) {
        return new TaskDto(t.getId(), t.getInstanceId(), t.getNodeKey(), t.getNodeName(),
                t.getAssignee(), t.getStatus(), t.getApproveMode(), t.getAction(), t.getComment(),
                t.getIdempotencyKey(), t.getReminderCount(), t.getLastRemindedAt(), t.getDueAt(),
                t.getVersion(), t.getCreatedAt(), t.getUpdatedAt());
    }

    private HistoryDto toHistoryDto(WorkflowTaskHistory h) {
        return new HistoryDto(h.getId(), h.getInstanceId(), h.getTaskId(), h.getActor(),
                h.getAction(), h.getComment(), h.getIdempotencyKey(),
                JsonSupport.map(h.getDetailJson()), h.getCreatedAt());
    }
}
