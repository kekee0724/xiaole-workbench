package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.RuleExecutionLog;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleExecutionLogRepository extends JpaRepository<RuleExecutionLog, Long> {
    List<RuleExecutionLog> findTop200ByOrderByIdDesc();
    List<RuleExecutionLog> findTop200ByRuleCodeOrderByIdDesc(String ruleCode);
    List<RuleExecutionLog> findTop200ByBusinessTypeAndBusinessIdOrderByIdDesc(String businessType, String businessId);
}
