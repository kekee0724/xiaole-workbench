package com.xiaole.workbench.messaging.source;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 虚构演示数据源：5 个演示会话、全部消息为虚构演示文案，时间相对抓取时刻偏移。
 *
 * <p>不含任何真实姓名、公司、联系方式或真实聊天内容；会话名统一为「演示会话X」类标签。
 * 这是开源版唯一内置的数据源实现，不接真实微信。</p>
 */
@Component
public class DemoSnapshotSource implements SnapshotSource {

    @Override
    public String name() {
        return "演示数据源（虚构）";
    }

    @Override
    public boolean online() {
        return true;
    }

    @Override
    public SnapshotData capture() {
        LocalDateTime now = LocalDateTime.now();
        List<ConversationData> conversations = List.of(
                new ConversationData("demo-a", "演示会话A · 项目协作", 2, List.of(
                        msg("them", "演示联系人A", "演示：周会材料已经整理好了，麻烦确认一下目录。", now.minusMinutes(42)),
                        msg("me", "我", "收到，我晚点看完给你反馈。", now.minusMinutes(35)),
                        msg("them", "演示联系人A", "好的，重点看第三页的排期表就行。", now.minusMinutes(12)),
                        msg("system", "系统", "演示系统提示：以上均为虚构演示消息", now.minusMinutes(12)))),
                new ConversationData("demo-d", "演示群聊D · 运动打卡", 3, List.of(
                        msg("them", "演示成员D1", "演示：今天跑了五公里，打卡完成。", now.minusMinutes(70)),
                        msg("them", "演示成员D2", "演示：我晚上去游泳，明天补跑。", now.minusMinutes(55)),
                        msg("me", "我", "大家注意拉伸，别受伤。", now.minusMinutes(25)))),
                new ConversationData("demo-b", "演示会话B · 旅行计划", 1, List.of(
                        msg("them", "演示联系人B", "演示：周末去湖边骑行，路线我发群里了。", now.minusMinutes(150)),
                        msg("me", "我", "可以，记得带水和防晒。", now.minusMinutes(120)),
                        msg("them", "演示联系人B", "没问题，集合点还是演示公园南门。", now.minusMinutes(48)))),
                new ConversationData("demo-c", "演示会话C · 读书小组", 0, List.of(
                        msg("them", "演示联系人C", "演示：这周读第三章，周五晚上讨论。", now.minusMinutes(300)),
                        msg("me", "我", "我读完了，笔记整理在共享文档里。", now.minusMinutes(180)))),
                new ConversationData("demo-e", "演示会话E · 生活提醒", 0, List.of(
                        msg("system", "系统", "演示提醒：明天记得给绿植浇水。", now.minusMinutes(400)),
                        msg("me", "我", "记下了。", now.minusMinutes(390)))));
        return new SnapshotData(now, conversations);
    }

    private static MessageData msg(String direction, String sender, String content, LocalDateTime sentAt) {
        return new MessageData(direction, sender, content, sentAt);
    }
}
