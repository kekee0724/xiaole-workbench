package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.WorkflowTaskHistory;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowTaskHistoryRepository extends JpaRepository<WorkflowTaskHistory, Long> {
    List<WorkflowTaskHistory> findByInstanceIdOrderByIdAsc(Long instanceId);
    Optional<WorkflowTaskHistory> findFirstByIdempotencyKey(String idempotencyKey);
}
