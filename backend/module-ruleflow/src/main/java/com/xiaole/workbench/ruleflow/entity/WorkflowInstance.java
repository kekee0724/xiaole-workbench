package com.xiaole.workbench.ruleflow.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 流程实例：version 乐观锁防止并发审批覆盖状态。 */
@Entity
@Table(name = "workflow_instances")
public class WorkflowInstance extends BaseEntity {

    @Column(name = "definition_code", nullable = false, length = 80)
    private String definitionCode;

    @Column(name = "business_type", nullable = false, length = 40)
    private String businessType;

    @Column(name = "business_id", nullable = false, length = 80)
    private String businessId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "RUNNING";

    @Column(name = "current_node_key", nullable = false, length = 60)
    private String currentNodeKey = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "variables_json", nullable = false, columnDefinition = "JSON")
    private String variablesJson = "{}";

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;

    @Column(name = "started_by", nullable = false, length = 60)
    private String startedBy = "demo-employee-01";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getDefinitionCode() { return definitionCode; }
    public void setDefinitionCode(String definitionCode) { this.definitionCode = definitionCode; }
    public String getBusinessType() { return businessType; }
    public void setBusinessType(String businessType) { this.businessType = businessType; }
    public String getBusinessId() { return businessId; }
    public void setBusinessId(String businessId) { this.businessId = businessId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCurrentNodeKey() { return currentNodeKey; }
    public void setCurrentNodeKey(String currentNodeKey) { this.currentNodeKey = currentNodeKey; }
    public String getVariablesJson() { return variablesJson; }
    public void setVariablesJson(String variablesJson) { this.variablesJson = variablesJson; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getStartedBy() { return startedBy; }
    public void setStartedBy(String startedBy) { this.startedBy = startedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
