package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.WorkflowTask;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowTaskRepository extends JpaRepository<WorkflowTask, Long> {
    List<WorkflowTask> findByInstanceIdOrderByIdAsc(Long instanceId);
    List<WorkflowTask> findByInstanceIdAndNodeKeyAndStatusOrderByIdAsc(Long instanceId, String nodeKey, String status);
    List<WorkflowTask> findAllByOrderByIdDesc();
    List<WorkflowTask> findByStatusOrderByIdAsc(String status);
    List<WorkflowTask> findByStatusAndAssigneeOrderByIdAsc(String status, String assignee);
    List<WorkflowTask> findByAssigneeOrderByIdDesc(String assignee);
}
