package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.RuleVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuleVersionRepository extends JpaRepository<RuleVersion, Long> {
    Optional<RuleVersion> findByDefinitionIdAndVersionNo(Long definitionId, int versionNo);
    Optional<RuleVersion> findByDefinitionIdAndStatus(Long definitionId, String status);
    List<RuleVersion> findByDefinitionIdOrderByVersionNoDesc(Long definitionId);
    List<RuleVersion> findByStatusOrderByPriorityAscIdAsc(String status);
}
