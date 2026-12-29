package com.xiaole.workbench.executive.service;

import com.xiaole.workbench.executive.entity.Employee;
import com.xiaole.workbench.executive.repository.EmployeeRepository;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.DecisionSummary;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.StartInstanceRequest;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.RuleflowIntegrationService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 总裁看板 ↔ 规则流程引擎联动：员工任务超时由规则判定并触发催办流程，
 * 流程终态回调更新员工催办标记（reminder_count / reminded_at），状态流转留痕。
 */
@Service
public class ExecutiveOverdueService {

    private final EmployeeRepository employeeRepository;
    private final RuleEngineService ruleEngineService;
    private final WorkflowService workflowService;
    private final RuleflowIntegrationService integrationService;

    public ExecutiveOverdueService(
            EmployeeRepository employeeRepository,
            RuleEngineService ruleEngineService,
            WorkflowService workflowService,
            RuleflowIntegrationService integrationService) {
        this.employeeRepository = employeeRepository;
        this.ruleEngineService = ruleEngineService;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
    }

    @Transactional
    public Map<String, Object> checkOverdue(String name) {
        Employee employee = employeeRepository.findByName(name)
                .orElseThrow(() -> new IllegalArgumentException("员工不存在: " + name));
        LocalDateTime lastUpdate = employee.getUpdatedAt() == null
                ? LocalDateTime.now().minusHours(3) : employee.getUpdatedAt();
        long overdueMinutes = Math.max(0, Duration.between(lastUpdate, LocalDateTime.now()).toMinutes());
        DecisionSummary decision = ruleEngineService.evaluateForIntegration(
                "executive_task_overdue", "employee", name,
                Map.of("overdueMinutes", overdueMinutes, "status", employee.getStatus(),
                        "task", employee.getTask()));
        if (!"REMIND".equals(String.valueOf(decision.routes().getOrDefault("action", "")))) {
            return Map.of("employee", name, "ruleMatched", false, "overdueMinutes", overdueMinutes,
                    "message", "任务未达到超时催办阈值");
        }
        IntegrationEvent event = integrationService.record(
                "executive_overdue_remind", "module-executive", "employee", name,
                Map.of("employee", name, "task", employee.getTask(),
                        "status", employee.getStatus(), "overdueMinutes", overdueMinutes,
                        "tags", decision.tags()),
                "PENDING", "超时规则命中，触发催办流程");
        var instance = workflowService.start(new StartInstanceRequest(
                "executive_overdue_remind", "employee", name,
                "任务超时催办：" + name + "（超时 " + overdueMinutes + " 分钟）", "timeout-rule",
                Map.of("employee", name, "task", employee.getTask(),
                        "overdueMinutes", overdueMinutes)));
        return Map.of("employee", name, "ruleMatched", true, "overdueMinutes", overdueMinutes,
                "instanceId", instance.id(), "eventId", event.getId(),
                "tags", decision.tags(), "message", "规则命中并触发超时催办流程");
    }

    @Transactional
    public void onApproved(IntegrationEvent event) {
        employeeRepository.findByName(event.getBusinessId()).ifPresent(employee -> {
            employee.setReminderCount((employee.getReminderCount() == null ? 0 : employee.getReminderCount()) + 1);
            employee.setRemindedAt(LocalDateTime.now());
            employeeRepository.save(employee);
        });
    }

    @Transactional
    public void onRejected(IntegrationEvent event, String reason) {
        employeeRepository.findByName(event.getBusinessId()).ifPresent(employee -> {
            employee.setTask(employee.getTask() + "｜催办驳回：" + reason);
            employeeRepository.save(employee);
        });
    }
}
