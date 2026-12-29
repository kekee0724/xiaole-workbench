package com.xiaole.workbench.ruleflow.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 规则引擎 + 流程引擎 REST DTO，统一由 common.ApiResponse 包裹。 */
public final class RuleflowDtos {

    private RuleflowDtos() {}

    public record ConditionSpec(String field, String operator, Object value) {}
    public record ConditionGroup(String combinator, List<ConditionSpec> conditions) {}
    public record ActionSpec(String type, String key, Object value, String label) {}

    public record RuleDto(
            Long id, String code, String name, String category, String description,
            boolean enabled, String conflictStrategy, int activeVersion,
            List<RuleVersionDto> versions, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record RuleVersionDto(
            Long id, Long definitionId, int versionNo, String status,
            String conditionsJson, String actionsJson, int priority,
            String conflictStrategy, String changeNote, LocalDateTime publishedAt,
            LocalDateTime createdAt) {}

    public record RuleUpsertRequest(
            String code, String name, String category, String description,
            Boolean enabled, String conflictStrategy,
            String conditionsJson, String actionsJson, Integer priority, String changeNote,
            Boolean publish) {}

    public record VersionCreateRequest(
            String conditionsJson, String actionsJson, Integer priority,
            String conflictStrategy, String changeNote, Boolean publish) {}

    public record VersionTargetRequest(Integer versionNo) {}

    public record EvaluateRequest(
            String businessType, String businessId, Map<String, Object> fields,
            String ruleCode) {}

    public record ConditionExplanation(
            String field, String operator, Object expected, Object actual,
            boolean passed, String note) {}

    public record RuleOutcome(
            String ruleCode, String ruleName, int versionNo, boolean matched,
            String conflictStrategy, String reason,
            List<ConditionExplanation> explanations, List<ActionSpec> actions) {}

    public record DecisionSummary(
            boolean intercepted, String interceptReason,
            List<String> tags, Map<String, Object> routes, double bonusScore) {}

    public record EvaluateResult(
            String businessType, String businessId, Map<String, Object> fields,
            String strategy, List<RuleOutcome> outcomes, List<ActionSpec> actions,
            DecisionSummary decision, List<Long> logIds) {}

    public record LogDto(
            Long id, String ruleCode, int versionNo, String ruleName, boolean matched,
            String conflictStrategy, Map<String, Object> input,
            List<ConditionExplanation> explanations, List<ActionSpec> actions,
            String reason, String businessType, String businessId, LocalDateTime createdAt) {}

    public record NodeSpec(
            String key, String name, String type, String assignee, List<String> assignees,
            String approveMode, String conditionJson, Integer timeoutMinutes,
            String onReject, List<String> nextNodes) {}

    public record WorkflowDefinitionDto(
            Long id, String code, String name, String description, int version,
            boolean enabled, List<NodeSpec> nodes, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record WorkflowUpsertRequest(
            String code, String name, String description, Boolean enabled, List<NodeSpec> nodes) {}

    public record StartInstanceRequest(
            String definitionCode, String businessType, String businessId,
            String title, String startedBy, Map<String, Object> variables) {}

    public record InstanceDto(
            Long id, String definitionCode, String businessType, String businessId,
            String title, String status, String currentNodeKey,
            Map<String, Object> variables, Long version, String startedBy,
            LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record TaskDto(
            Long id, Long instanceId, String nodeKey, String nodeName, String assignee,
            String status, String approveMode, String action, String comment,
            String idempotencyKey, int reminderCount, LocalDateTime lastRemindedAt,
            LocalDateTime dueAt, Long version, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record HistoryDto(
            Long id, Long instanceId, Long taskId, String actor, String action,
            String comment, String idempotencyKey, Map<String, Object> detail,
            LocalDateTime createdAt) {}

    public record TaskActionRequest(
            String actor, String comment, String idempotencyKey, String toAssignee,
            Long expectedVersion) {}

    public record ApproveResult(
            boolean idempotentHit, String message, InstanceDto instance,
            boolean nodeCompleted, boolean instanceAdvanced, TaskDto task) {}

    public record RemindResult(
            int remindedTasks, List<TaskDto> tasks, String message) {}

    public record EventDto(
            Long id, String eventType, String sourceModule, String businessType,
            String businessId, Map<String, Object> payload, String status,
            String resultNote, LocalDateTime createdAt) {}

    public record InstanceDetailDto(
            InstanceDto instance, List<TaskDto> tasks, List<HistoryDto> history,
            List<EventDto> events) {}

    public record OverviewDto(
            long ruleCount, long activeVersionCount, long logCount,
            long workflowDefinitionCount, long instanceCount,
            long pendingTaskCount, long overdueTaskCount, long eventCount,
            List<RuleDto> rules, List<WorkflowDefinitionDto> workflows,
            List<EventDto> integrationHighlights) {}
}
