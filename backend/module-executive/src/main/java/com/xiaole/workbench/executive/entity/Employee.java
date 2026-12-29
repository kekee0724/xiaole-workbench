package com.xiaole.workbench.executive.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "executive_employees",
        uniqueConstraints = @UniqueConstraint(name = "uk_executive_employees_name", columnNames = "name"))
public class Employee extends BaseEntity {
    @Column(name = "name", nullable = false, length = 40)
    private String name;

    @Column(name = "floor", nullable = false)
    private Integer floor;

    @Column(name = "duty", nullable = false, length = 60)
    private String duty;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "task", nullable = false, length = 200)
    private String task;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    /** 规则流程联动：超时催办次数与最近催办时间（最小字段改动）。 */
    @Column(name = "reminder_count", nullable = false)
    private Integer reminderCount = 0;

    @Column(name = "reminded_at")
    private LocalDateTime remindedAt;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getFloor() { return floor; }
    public void setFloor(Integer floor) { this.floor = floor; }
    public String getDuty() { return duty; }
    public void setDuty(String duty) { this.duty = duty; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTask() { return task; }
    public void setTask(String task) { this.task = task; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public Integer getReminderCount() { return reminderCount; }
    public void setReminderCount(Integer reminderCount) { this.reminderCount = reminderCount; }
    public LocalDateTime getRemindedAt() { return remindedAt; }
    public void setRemindedAt(LocalDateTime remindedAt) { this.remindedAt = remindedAt; }
}
