package com.xiaole.workbench.ruleflow.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 规则执行日志：逐条记录命中/未命中原因、每个条件的实际值与期望值、最终动作。 */
@Entity
@Table(name = "rule_execution_logs")
public class RuleExecutionLog extends BaseEntity {

    @Column(name = "rule_code", nullable = false, length = 80)
    private String ruleCode;

    @Column(name = "version_no", nullable = false)
    private int versionNo;

    @Column(name = "rule_name", nullable = false, length = 120)
    private String ruleName = "";

    @Column(name = "matched", nullable = false)
    private boolean matched;

    @Column(name = "conflict_strategy", nullable = false, length = 24)
    private String conflictStrategy = "FIRST_MATCH";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "input_json", nullable = false, columnDefinition = "JSON")
    private String inputJson = "{}";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "explanations_json", nullable = false, columnDefinition = "JSON")
    private String explanationsJson = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "actions_json", nullable = false, columnDefinition = "JSON")
    private String actionsJson = "[]";

    @Column(name = "reason", nullable = false, length = 500)
    private String reason = "";

    @Column(name = "business_type", nullable = false, length = 40)
    private String businessType = "";

    @Column(name = "business_id", nullable = false, length = 80)
    private String businessId = "";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getRuleCode() { return ruleCode; }
    public void setRuleCode(String ruleCode) { this.ruleCode = ruleCode; }
    public int getVersionNo() { return versionNo; }
    public void setVersionNo(int versionNo) { this.versionNo = versionNo; }
    public String getRuleName() { return ruleName; }
    public void setRuleName(String ruleName) { this.ruleName = ruleName; }
    public boolean isMatched() { return matched; }
    public void setMatched(boolean matched) { this.matched = matched; }
    public String getConflictStrategy() { return conflictStrategy; }
    public void setConflictStrategy(String conflictStrategy) { this.conflictStrategy = conflictStrategy; }
    public String getInputJson() { return inputJson; }
    public void setInputJson(String inputJson) { this.inputJson = inputJson; }
    public String getExplanationsJson() { return explanationsJson; }
    public void setExplanationsJson(String explanationsJson) { this.explanationsJson = explanationsJson; }
    public String getActionsJson() { return actionsJson; }
    public void setActionsJson(String actionsJson) { this.actionsJson = actionsJson; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getBusinessType() { return businessType; }
    public void setBusinessType(String businessType) { this.businessType = businessType; }
    public String getBusinessId() { return businessId; }
    public void setBusinessId(String businessId) { this.businessId = businessId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
