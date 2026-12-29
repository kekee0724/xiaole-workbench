package com.xiaole.workbench.ruleflow.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 审批历史留痕：谁、何时、动作、意见与流转细节。 */
@Entity
@Table(name = "workflow_task_history")
public class WorkflowTaskHistory extends BaseEntity {

    @Column(name = "instance_id", nullable = false)
    private Long instanceId;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "actor", nullable = false, length = 60)
    private String actor = "";

    @Column(name = "action", nullable = false, length = 30)
    private String action;

    @Column(name = "comment", nullable = false, length = 500)
    private String comment = "";

    @Column(name = "idempotency_key", nullable = false, length = 120)
    private String idempotencyKey = "";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detail_json", nullable = false, columnDefinition = "JSON")
    private String detailJson = "{}";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getInstanceId() { return instanceId; }
    public void setInstanceId(Long instanceId) { this.instanceId = instanceId; }
    public Long getTaskId() { return taskId; }
    public void setTaskId(Long taskId) { this.taskId = taskId; }
    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getDetailJson() { return detailJson; }
    public void setDetailJson(String detailJson) { this.detailJson = detailJson; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
