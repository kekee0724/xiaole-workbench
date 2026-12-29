package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.WorkflowDefinition;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowDefinitionRepository extends JpaRepository<WorkflowDefinition, Long> {
    Optional<WorkflowDefinition> findByCode(String code);
}
