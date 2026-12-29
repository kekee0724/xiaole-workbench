package com.xiaole.workbench.ruleflow.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 跨模块联动事件/回调记录：规则触发流程、流程回调业务状态均在此留痕。 */
@Entity
@Table(name = "ruleflow_integration_events")
public class IntegrationEvent extends BaseEntity {

    @Column(name = "event_type", nullable = false, length = 60)
    private String eventType;

    @Column(name = "source_module", nullable = false, length = 40)
    private String sourceModule;

    @Column(name = "business_type", nullable = false, length = 40)
    private String businessType;

    @Column(name = "business_id", nullable = false, length = 80)
    private String businessId = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload_json", nullable = false, columnDefinition = "JSON")
    private String payloadJson = "{}";

    @Column(name = "status", nullable = false, length = 30)
    private String status = "PENDING";

    @Column(name = "result_note", nullable = false, length = 500)
    private String resultNote = "";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getSourceModule() { return sourceModule; }
    public void setSourceModule(String sourceModule) { this.sourceModule = sourceModule; }
    public String getBusinessType() { return businessType; }
    public void setBusinessType(String businessType) { this.businessType = businessType; }
    public String getBusinessId() { return businessId; }
    public void setBusinessId(String businessId) { this.businessId = businessId; }
    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getResultNote() { return resultNote; }
    public void setResultNote(String resultNote) { this.resultNote = resultNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
