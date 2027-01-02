package com.xiaole.workbench.messaging.source;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 消息快照数据源抽象：微信看板只依赖这个接口，不绑定任何真实聊天客户端。
 *
 * <p>开源版只内置 {@link DemoSnapshotSource}（全虚构演示数据）。若要接自己的真实数据源，
 * 请自行实现本接口并替换 Spring Bean，同时自行负责数据来源的合法授权、平台条款与隐私合规；
 * 本工程不提供、也不包含任何真实微信控制、截屏、自动化点击打字或会话抓取能力。</p>
 */
public interface SnapshotSource {

    /** 数据源展示名，如「演示数据源」。 */
    String name();

    /** 数据源当前是否可用（演示数据源恒为 true）。 */
    boolean online();

    /** 抓取一帧完整快照：全部会话及其消息。实现方应返回不可变数据。 */
    SnapshotData capture();

    /** 一帧快照。 */
    record SnapshotData(LocalDateTime capturedAt, List<ConversationData> conversations) {
    }

    /** 快照中的一个会话。externalKey 为数据源侧稳定标识，title 为展示名。 */
    record ConversationData(
            String externalKey,
            String title,
            int unreadCount,
            List<MessageData> messages) {
    }

    /** 会话中的一条消息。direction 取值 me / them / system。 */
    record MessageData(
            String direction,
            String senderLabel,
            String content,
            LocalDateTime sentAt) {
    }
}
