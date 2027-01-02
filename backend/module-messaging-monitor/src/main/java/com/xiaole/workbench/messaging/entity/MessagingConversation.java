package com.xiaole.workbench.messaging.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

/** 快照中的一个会话，对应表 messaging_conversations（snapshot_id 关联所属快照）。 */
@Entity
@Table(name = "messaging_conversations")
public class MessagingConversation extends BaseEntity {

    @Column(name = "snapshot_id", nullable = false)
    private Long snapshotId;

    @Column(name = "external_key", nullable = false, length = 64)
    private String externalKey;

    @Column(name = "title", nullable = false, length = 100)
    private String title;

    @Column(name = "unread_count", nullable = false)
    private int unreadCount;

    @Column(name = "last_message_preview", nullable = false, length = 500)
    private String lastMessagePreview = "";

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getSnapshotId() {
        return snapshotId;
    }

    public void setSnapshotId(Long snapshotId) {
        this.snapshotId = snapshotId;
    }

    public String getExternalKey() {
        return externalKey;
    }

    public void setExternalKey(String externalKey) {
        this.externalKey = externalKey;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public int getUnreadCount() {
        return unreadCount;
    }

    public void setUnreadCount(int unreadCount) {
        this.unreadCount = unreadCount;
    }

    public String getLastMessagePreview() {
        return lastMessagePreview;
    }

    public void setLastMessagePreview(String lastMessagePreview) {
        this.lastMessagePreview = lastMessagePreview;
    }

    public LocalDateTime getLastMessageAt() {
        return lastMessageAt;
    }

    public void setLastMessageAt(LocalDateTime lastMessageAt) {
        this.lastMessageAt = lastMessageAt;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
