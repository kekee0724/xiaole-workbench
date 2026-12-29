package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.WorkflowInstance;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowInstanceRepository extends JpaRepository<WorkflowInstance, Long> {
    List<WorkflowInstance> findAllByOrderByIdDesc();
    List<WorkflowInstance> findByStatusOrderByIdDesc(String status);
    List<WorkflowInstance> findByBusinessTypeAndBusinessIdOrderByIdDesc(String businessType, String businessId);
}
