package com.xiaole.workbench.messaging.service;

import com.xiaole.workbench.messaging.dto.MessagingDtos.CleanupResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.ConversationDetail;
import com.xiaole.workbench.messaging.dto.MessagingDtos.ConversationListResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.ConversationOut;
import com.xiaole.workbench.messaging.dto.MessagingDtos.MessageOut;
import com.xiaole.workbench.messaging.dto.MessagingDtos.RefreshResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.SeedResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.StatusOut;
import com.xiaole.workbench.messaging.entity.MessagingConversation;
import com.xiaole.workbench.messaging.entity.MessagingMessage;
import com.xiaole.workbench.messaging.entity.MessagingSnapshot;
import com.xiaole.workbench.messaging.repository.MessagingConversationRepository;
import com.xiaole.workbench.messaging.repository.MessagingMessageRepository;
import com.xiaole.workbench.messaging.repository.MessagingSnapshotRepository;
import com.xiaole.workbench.messaging.source.SnapshotSource;
import com.xiaole.workbench.messaging.source.SnapshotSource.ConversationData;
import com.xiaole.workbench.messaging.source.SnapshotSource.MessageData;
import com.xiaole.workbench.messaging.source.SnapshotSource.SnapshotData;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 微信看板服务（开源脱敏版）：从 {@link SnapshotSource} 抓取快照落库，
 * 展示最新一帧快照的会话列表 / 消息气泡 / 搜索，并按留存期清理过期快照。
 *
 * <p>鉴权为演示口径：请求头 {@code X-Workbench-Role: VIEWER|ADMIN}，
 * VIEWER 只读，ADMIN 可刷新 / 清理 / seed；不硬编码任何真实密码。
 * 生产使用请替换为正式登录鉴权。</p>
 */
@Service
public class MessagingService {

    private static final Logger log = LoggerFactory.getLogger(MessagingService.class);
    private static final Set<String> DIRECTIONS = Set.of("me", "them", "system");

    public enum Role {
        VIEWER,
        ADMIN
    }

    private final SnapshotSource source;
    private final MessagingSnapshotRepository snapshotRepository;
    private final MessagingConversationRepository conversationRepository;
    private final MessagingMessageRepository messageRepository;
    private final int retentionDays;
    private final int refreshIntervalSeconds;

    public MessagingService(
            SnapshotSource source,
            MessagingSnapshotRepository snapshotRepository,
            MessagingConversationRepository conversationRepository,
            MessagingMessageRepository messageRepository,
            @Value("${messaging.monitor.retention-days:7}") int retentionDays,
            @Value("${messaging.monitor.refresh-interval-seconds:60}") int refreshIntervalSeconds) {
        this.source = source;
        this.snapshotRepository = snapshotRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.retentionDays = Math.max(1, retentionDays);
        this.refreshIntervalSeconds = Math.max(5, refreshIntervalSeconds);
    }

    /** 解析角色头：缺失或无效直接 403（演示鉴权口径，见类注释）。 */
    public Role requireRole(String header) {
        if (header != null) {
            String value = header.trim().toUpperCase();
            if (value.equals(Role.VIEWER.name())) {
                return Role.VIEWER;
            }
            if (value.equals(Role.ADMIN.name())) {
                return Role.ADMIN;
            }
        }
        throw new MessagingAccessException("缺少或无效的角色头 X-Workbench-Role（VIEWER/ADMIN）");
    }

    public Role requireAdmin(String header) {
        Role role = requireRole(header);
        if (role != Role.ADMIN) {
            throw new MessagingAccessException("该操作需要 ADMIN 角色");
        }
        return role;
    }

    /** 启动时空表自动抓一帧演示快照，并清理过期快照（与既有模块 seed 口径一致）。 */
    @PostConstruct
    @Transactional
    public void init() {
        if (snapshotRepository.count() == 0) {
            MessagingSnapshot snapshot = captureAndSave();
            log.info("[module-messaging-monitor] initialized demo snapshot: {} conversations",
                    snapshot.getConversationCount());
        }
        pruneExpired();
    }

    @Transactional(readOnly = true)
    public StatusOut status(Role role) {
        MessagingSnapshot latest = latestOrNull();
        List<MessagingConversation> conversations = latest == null
                ? List.of()
                : conversationRepository.findBySnapshotIdOrderBySortOrderAscIdAsc(latest.getId());
        int unread = conversations.stream().mapToInt(MessagingConversation::getUnreadCount).sum();
        return new StatusOut(
                source.name(),
                source.online(),
                latest == null ? null : latest.getCapturedAt(),
                snapshotRepository.count(),
                latest == null ? 0 : latest.getConversationCount(),
                latest == null ? 0 : latest.getMessageCount(),
                unread,
                retentionDays,
                refreshIntervalSeconds,
                role.name());
    }

    /** 最新快照的会话列表；query 非空时按标题 / 预览 / 消息正文包含匹配过滤。 */
    @Transactional(readOnly = true)
    public ConversationListResult listConversations(String query) {
        MessagingSnapshot latest = latestOrNull();
        if (latest == null) {
            return new ConversationListResult(null, List.of());
        }
        List<MessagingConversation> conversations =
                conversationRepository.findBySnapshotIdOrderBySortOrderAscIdAsc(latest.getId());
        Map<Long, List<MessagingMessage>> messagesByConversation = messagesOf(conversations);
        String keyword = query == null ? "" : query.trim().toLowerCase();
        List<ConversationOut> out = new ArrayList<>();
        for (MessagingConversation conversation : conversations) {
            List<MessagingMessage> messages =
                    messagesByConversation.getOrDefault(conversation.getId(), List.of());
            if (!keyword.isEmpty() && !matches(conversation, messages, keyword)) {
                continue;
            }
            out.add(toOut(conversation, messages.size()));
        }
        return new ConversationListResult(latest.getCapturedAt(), out);
    }

    @Transactional(readOnly = true)
    public ConversationDetail conversationDetail(long conversationId) {
        MessagingConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("找不到这个会话"));
        List<MessagingMessage> messages =
                messageRepository.findByConversationIdOrderBySortOrderAscIdAsc(conversationId);
        List<MessageOut> out = messages.stream()
                .map(m -> new MessageOut(
                        m.getId(), m.getDirection(), m.getSenderLabel(), m.getContent(), m.getSentAt()))
                .toList();
        return new ConversationDetail(toOut(conversation, messages.size()), out);
    }

    /** 手动刷新：抓一帧新快照落库，并顺带清理过期快照。 */
    @Transactional
    public RefreshResult refresh() {
        MessagingSnapshot snapshot = captureAndSave();
        int pruned = pruneExpired();
        return new RefreshResult(
                snapshot.getId(),
                snapshot.getCapturedAt(),
                snapshot.getConversationCount(),
                snapshot.getMessageCount(),
                pruned);
    }

    /** 清理超过留存期的快照（连同其会话与消息）。 */
    @Transactional
    public CleanupResult cleanup() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retentionDays);
        int deleted = pruneExpiredBefore(cutoff);
        return new CleanupResult(deleted, retentionDays, cutoff);
    }

    /** 仅空表时抓一帧演示快照，幂等。 */
    @Transactional
    public SeedResult seedIfEmpty() {
        if (snapshotRepository.count() > 0) {
            return new SeedResult(0, snapshotRepository.count());
        }
        captureAndSave();
        return new SeedResult(1, snapshotRepository.count());
    }

    private MessagingSnapshot captureAndSave() {
        SnapshotData data = source.capture();
        MessagingSnapshot snapshot = new MessagingSnapshot();
        snapshot.setSourceName(source.name());
        snapshot.setCapturedAt(data.capturedAt() == null ? LocalDateTime.now() : data.capturedAt());
        int messageTotal = 0;
        snapshot.setConversationCount(data.conversations().size());
        snapshot = snapshotRepository.save(snapshot);

        int conversationOrder = 0;
        for (ConversationData conversationData : data.conversations()) {
            MessagingConversation conversation = new MessagingConversation();
            conversation.setSnapshotId(snapshot.getId());
            conversation.setExternalKey(truncate(conversationData.externalKey(), 64));
            conversation.setTitle(truncate(conversationData.title(), 100));
            conversation.setUnreadCount(Math.max(0, conversationData.unreadCount()));
            conversation.setSortOrder(conversationOrder++);
            List<MessageData> messages = conversationData.messages() == null
                    ? List.of()
                    : conversationData.messages();
            if (!messages.isEmpty()) {
                MessageData last = messages.get(messages.size() - 1);
                conversation.setLastMessagePreview(truncate(last.content(), 500));
                conversation.setLastMessageAt(last.sentAt());
            }
            conversation = conversationRepository.save(conversation);

            int messageOrder = 0;
            for (MessageData messageData : messages) {
                MessagingMessage message = new MessagingMessage();
                message.setConversationId(conversation.getId());
                message.setDirection(DIRECTIONS.contains(messageData.direction())
                        ? messageData.direction()
                        : "system");
                message.setSenderLabel(truncate(messageData.senderLabel(), 50));
                message.setContent(truncate(messageData.content(), 1000));
                message.setSentAt(messageData.sentAt() == null
                        ? snapshot.getCapturedAt()
                        : messageData.sentAt());
                message.setSortOrder(messageOrder++);
                messageRepository.save(message);
                messageTotal++;
            }
        }
        snapshot.setMessageCount(messageTotal);
        return snapshotRepository.save(snapshot);
    }

    private int pruneExpired() {
        return pruneExpiredBefore(LocalDateTime.now().minusDays(retentionDays));
    }

    private int pruneExpiredBefore(LocalDateTime cutoff) {
        List<MessagingSnapshot> expired = snapshotRepository.findByCapturedAtBefore(cutoff);
        if (expired.isEmpty()) {
            return 0;
        }
        List<Long> snapshotIds = expired.stream().map(MessagingSnapshot::getId).toList();
        List<MessagingConversation> conversations =
                conversationRepository.findBySnapshotIdIn(snapshotIds);
        List<Long> conversationIds =
                conversations.stream().map(MessagingConversation::getId).toList();
        if (!conversationIds.isEmpty()) {
            messageRepository.deleteAll(
                    messageRepository.findByConversationIdInOrderBySortOrderAscIdAsc(conversationIds));
        }
        conversationRepository.deleteAll(conversations);
        snapshotRepository.deleteAll(expired);
        log.info("[module-messaging-monitor] pruned {} expired snapshots (retention {}d)",
                expired.size(), retentionDays);
        return expired.size();
    }

    private MessagingSnapshot latestOrNull() {
        return snapshotRepository.findTopByOrderByCapturedAtDescIdDesc().orElse(null);
    }

    private Map<Long, List<MessagingMessage>> messagesOf(List<MessagingConversation> conversations) {
        Map<Long, List<MessagingMessage>> byConversation = new HashMap<>();
        if (conversations.isEmpty()) {
            return byConversation;
        }
        List<Long> ids = conversations.stream().map(MessagingConversation::getId).toList();
        for (MessagingMessage message
                : messageRepository.findByConversationIdInOrderBySortOrderAscIdAsc(ids)) {
            byConversation.computeIfAbsent(message.getConversationId(), k -> new ArrayList<>())
                    .add(message);
        }
        return byConversation;
    }

    private boolean matches(
            MessagingConversation conversation, List<MessagingMessage> messages, String keyword) {
        if (conversation.getTitle().toLowerCase().contains(keyword)
                || conversation.getLastMessagePreview().toLowerCase().contains(keyword)) {
            return true;
        }
        return messages.stream().anyMatch(m -> m.getContent().toLowerCase().contains(keyword)
                || m.getSenderLabel().toLowerCase().contains(keyword));
    }

    private ConversationOut toOut(MessagingConversation conversation, int messageCount) {
        return new ConversationOut(
                conversation.getId(),
                conversation.getExternalKey(),
                conversation.getTitle(),
                conversation.getUnreadCount(),
                conversation.getLastMessagePreview(),
                conversation.getLastMessageAt(),
                messageCount);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
