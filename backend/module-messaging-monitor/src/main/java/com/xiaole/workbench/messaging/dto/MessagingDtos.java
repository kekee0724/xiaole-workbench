package com.xiaole.workbench.messaging.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 微信看板 REST DTO（camelCase，统一 common.ApiResponse 包装）。 */
public final class MessagingDtos {

    private MessagingDtos() {
    }

    /** 数据源与快照状态。 */
    public record StatusOut(
            String sourceName,
            boolean sourceOnline,
            LocalDateTime latestSnapshotAt,
            long snapshotCount,
            int conversationCount,
            int messageCount,
            int unreadCount,
            int retentionDays,
            int refreshIntervalSeconds,
            String role) {
    }

    /** 会话列表项。 */
    public record ConversationOut(
            long id,
            String externalKey,
            String title,
            int unreadCount,
            String lastMessagePreview,
            LocalDateTime lastMessageAt,
            int messageCount) {
    }

    public record ConversationListResult(
            LocalDateTime snapshotAt,
            List<ConversationOut> conversations) {
    }

    /** 一条消息气泡。direction: me / them / system。 */
    public record MessageOut(
            long id,
            String direction,
            String senderLabel,
            String content,
            LocalDateTime sentAt) {
    }

    /** 会话详情（含全部消息）。 */
    public record ConversationDetail(
            ConversationOut conversation,
            List<MessageOut> messages) {
    }

    /** 手动刷新结果。 */
    public record RefreshResult(
            long snapshotId,
            LocalDateTime capturedAt,
            int conversationCount,
            int messageCount,
            int prunedSnapshots) {
    }

    /** 过期快照清理结果。 */
    public record CleanupResult(
            int deletedSnapshots,
            int retentionDays,
            LocalDateTime cutoff) {
    }

    /** seed 结果：seeded 为本次新建快照数（0/1），total 为快照总数。 */
    public record SeedResult(int seeded, long total) {
    }
}
