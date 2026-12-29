package com.xiaole.workbench.executive.service;

import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskActionRequest;
import com.xiaole.workbench.ruleflow.repository.IntegrationEventRepository;
import com.xiaole.workbench.ruleflow.repository.WorkflowTaskRepository;
import com.xiaole.workbench.ruleflow.service.RuleflowSeedService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 总裁看板任务超时催办演示记录（幂等）：
 * 演示员工「短剧剪剪」任务超时 180 分钟 → 规则命中 → 触发催办流程 → 超时扫描催办 →
 * 流程终态回调把员工催办标记更新（reminder_count / reminded_at），全流程留痕。
 */
@Service
public class ExecutiveIntegrationSeedService {

    private static final String DEMO_EMPLOYEE = "短剧剪剪";

    private final EmployeeService employeeService;
    private final RuleflowSeedService ruleflowSeedService;
    private final ExecutiveOverdueService overdueService;
    private final WorkflowService workflowService;
    private final WorkflowTaskRepository taskRepository;
    private final JdbcTemplate jdbcTemplate;
    private final IntegrationEventRepository eventRepository;

    public ExecutiveIntegrationSeedService(
            EmployeeService employeeService,
            RuleflowSeedService ruleflowSeedService,
            ExecutiveOverdueService overdueService,
            WorkflowService workflowService,
            WorkflowTaskRepository taskRepository,
            JdbcTemplate jdbcTemplate,
            IntegrationEventRepository eventRepository) {
        this.employeeService = employeeService;
        this.ruleflowSeedService = ruleflowSeedService;
        this.overdueService = overdueService;
        this.workflowService = workflowService;
        this.taskRepository = taskRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.eventRepository = eventRepository;
    }

    @PostConstruct
    public void initialize() {
        if (!eventRepository.findByEventTypeOrderByIdDesc("executive_overdue_remind").isEmpty()) return;
        seedDemo();
    }

    public synchronized Map<String, Object> seedDemo() {
        if (!eventRepository.findByEventTypeOrderByIdDesc("executive_overdue_remind").isEmpty()) {
            return Map.of("seeded", false, "idempotent", true);
        }
        // 将演示员工任务最后更新时间置为 180 分钟前，真实触发超时规则（不触发 JPA @UpdateTimestamp）
        jdbcTemplate.update(
                "UPDATE executive_employees SET updated_at = ? WHERE name = ?",
                LocalDateTime.now().minusMinutes(180), DEMO_EMPLOYEE);
        Map<String, Object> triggered = overdueService.checkOverdue(DEMO_EMPLOYEE);
        Long instanceId = (Long) triggered.get("instanceId");
        var task = taskRepository.findByStatusOrderByIdAsc("PENDING").stream()
                .filter(t -> t.getInstanceId().equals(instanceId)).findFirst().orElseThrow();
        // 设任务截止时间已到，执行超时扫描催办（记录催办次数与时间）
        jdbcTemplate.update("UPDATE workflow_tasks SET due_at = ? WHERE id = ?",
                LocalDateTime.now().minusMinutes(10), task.getId());
        var scan = workflowService.scanTimeouts();
        // 审批通过触发回调，更新员工催办标记
        workflowService.approve(task.getId(), new TaskActionRequest("demo-director-01",
                "已确认超时，发起催办并回调更新员工状态", "seed-executive-overdue", null, null));
        return Map.of("seeded", true, "employee", DEMO_EMPLOYEE,
                "instanceId", instanceId, "taskId", task.getId(),
                "scanRemindedTasks", scan.remindedTasks());
    }
}
