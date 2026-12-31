package com.xiaole.workbench.outsourcing.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

/**
 * 一条外包登记记录，对应表 outsourcing_records。
 * 字段与移植源 server/src/schema.ts 一致，model 枚举另含 xiaoyang。
 */
@Entity
@Table(name = "outsourcing_records")
public class OutsourcingRecord extends BaseEntity {

    @Column(name = "occurred_date", nullable = false, length = 10)
    private String occurredDate;

    @Column(name = "occurred_time", length = 5)
    private String occurredTime;

    @Column(name = "model", nullable = false, length = 20)
    private String model;

    @Column(name = "task_type", nullable = false, length = 20)
    private String taskType;

    @Column(name = "summary", nullable = false, length = 500)
    private String summary;

    @Column(name = "source", nullable = false, length = 200)
    private String source = "";

    @Column(name = "status", nullable = false, length = 20)
    private String status = "进行中";

    @Column(name = "result", nullable = false, length = 1000)
    private String result = "";

    /** 是否新开会话：true 是 / false 否 / null 未登记。 */
    @Column(name = "new_session")
    private Boolean newSession;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getOccurredDate() {
        return occurredDate;
    }

    public void setOccurredDate(String occurredDate) {
        this.occurredDate = occurredDate;
    }

    public String getOccurredTime() {
        return occurredTime;
    }

    public void setOccurredTime(String occurredTime) {
        this.occurredTime = occurredTime;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public Boolean getNewSession() {
        return newSession;
    }

    public void setNewSession(Boolean newSession) {
        this.newSession = newSession;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
