package com.xiaole.workbench.lottery.service;

import com.xiaole.workbench.lottery.dto.LotteryDtos;
import com.xiaole.workbench.lottery.dto.LotteryDtos.ItemResult;
import com.xiaole.workbench.lottery.dto.LotteryDtos.ListResult;
import com.xiaole.workbench.lottery.dto.LotteryDtos.LotteryFields;
import com.xiaole.workbench.lottery.dto.LotteryDtos.LotteryItem;
import com.xiaole.workbench.lottery.dto.LotteryDtos.OkResult;
import com.xiaole.workbench.lottery.dto.LotteryDtos.SeedResult;
import com.xiaole.workbench.lottery.dto.LotteryDtos.StarPatch;
import com.xiaole.workbench.lottery.dto.LotteryDtos.StatusPatch;
import com.xiaole.workbench.lottery.entity.LotteryEntry;
import com.xiaole.workbench.lottery.repository.LotteryRepository;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * 抽奖看板业务逻辑，字段规则与移植源 server/src/actions.ts 一一对应。
 * 空表时自动灌入 9 条虚构演示数据（相对启动时间生成日期），不覆盖已有数据。
 */
@Service
public class LotteryService {
    private final LotteryRepository repository;
    private final LotteryIntegrationService integrationService;

    public LotteryService(LotteryRepository repository, LotteryIntegrationService integrationService) {
        this.repository = repository;
        this.integrationService = integrationService;
    }

    /** schema.sql 已由 Spring SQL init 在 JPA 之前执行；此处仅在空表时灌入演示数据。 */
    @PostConstruct
    public void initialize() {
        long total = repository.count();
        if (total == 0) {
            int seeded = seedDemoRows();
            System.out.println("[module-lottery] initialized demo lotteries: " + seeded);
        } else {
            System.out.println("[module-lottery] lotteries already present: " + total);
        }
    }

    public ListResult list() {
        List<LotteryItem> items = repository.findAllByOrderByUpdatedAtDescIdDesc().stream()
                .map(LotteryItem::from)
                .toList();
        return new ListResult(items);
    }

    @Transactional
    public ItemResult add(LotteryFields req) {
        LotteryEntry entry = new LotteryEntry();
        applyFields(entry, req);
        // 业务联动：重复参与/重复登记由规则引擎拦截并落可解释命中日志
        long existing = repository.countByPlatformAndOrganizerAndTitle(
                entry.getPlatform(), entry.getOrganizer(), entry.getTitle());
        String intercept = integrationService.checkDuplicate(
                entry.getPlatform(), entry.getOrganizer(), entry.getTitle(), existing);
        if (!intercept.isEmpty()) {
            throw new IllegalArgumentException("规则拦截：" + intercept);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        entry.setEnteredAt(
                "todo".equals(entry.getStatus()) || "skipped".equals(entry.getStatus()) ? null : now);
        entry.setCreatedAt(now);
        LotteryEntry saved = repository.save(entry);
        return new ItemResult(LotteryItem.from(saved));
    }

    @Transactional
    public ItemResult update(long id, LotteryFields req) {
        LotteryEntry existing = getExisting(id);
        applyFields(existing, req);
        existing.setEnteredAt(
                "todo".equals(existing.getStatus()) || "skipped".equals(existing.getStatus())
                        ? null
                        : (existing.getEnteredAt() != null
                                ? existing.getEnteredAt()
                                : LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)));
        LotteryEntry saved = repository.save(existing);
        return new ItemResult(LotteryItem.from(saved));
    }

    @Transactional
    public ItemResult setStatus(long id, StatusPatch req) {
        LotteryEntry existing = getExisting(id);
        String status = validateStatus(req.status());
        existing.setStatus(status);
        existing.setEnteredAt(
                "todo".equals(status) || "skipped".equals(status)
                        ? null
                        : (existing.getEnteredAt() != null
                                ? existing.getEnteredAt()
                                : LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS)));
        if (req.resultNote() != null) {
            validateMax("结果备注", req.resultNote(), 500);
            existing.setResultNote(req.resultNote().trim());
        }
        LotteryEntry saved = repository.save(existing);
        return new ItemResult(LotteryItem.from(saved));
    }

    @Transactional
    public ItemResult setStar(long id, StarPatch req) {
        LotteryEntry existing = getExisting(id);
        if (req.starred() == null) {
            throw new IllegalArgumentException("starred 不能为空");
        }
        existing.setStarred(req.starred());
        LotteryEntry saved = repository.save(existing);
        return new ItemResult(LotteryItem.from(saved));
    }

    @Transactional
    public OkResult delete(long id) {
        LotteryEntry existing = getExisting(id);
        repository.delete(existing);
        return new OkResult(true);
    }

    /** 仅空表时才灌入演示数据；已有数据不覆盖，风格与总裁模块 seed 一致。 */
    @Transactional
    public synchronized SeedResult seedIfEmpty() {
        long total = repository.count();
        if (total > 0) {
            return new SeedResult(0, total);
        }
        int seeded = seedDemoRows();
        long after = repository.count();
        return new SeedResult(seeded, after);
    }

    private LotteryEntry getExisting(long id) {
        return repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("这条记录不存在，可能已被删除"));
    }

    private void applyFields(LotteryEntry entry, LotteryFields req) {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        String platform = req.platform() == null ? "weibo" : req.platform().trim();
        if (!LotteryDtos.PLATFORMS.contains(platform)) {
            throw new IllegalArgumentException("platform 必须是 x / weibo / other 之一");
        }
        entry.setPlatform(platform);

        String status = validateStatus(req.status() == null ? "todo" : req.status());
        entry.setStatus(status);

        if (!StringUtils.hasText(req.title())) {
            throw new IllegalArgumentException("请填写活动标题");
        }
        validateMax("活动标题", req.title(), 200);
        entry.setTitle(req.title().trim());

        String organizer = orEmpty(req.organizer());
        validateMax("主办方", organizer, 120);
        entry.setOrganizer(organizer.trim());

        String prize = orEmpty(req.prize());
        validateMax("奖品", prize, 200);
        entry.setPrize(prize.trim());

        if (req.prizeValue() != null) {
            if (req.prizeValue() < 0 || req.prizeValue() > 100000000) {
                throw new IllegalArgumentException("prizeValue 必须在 0 到 100000000 之间");
            }
            entry.setPrizeValue(req.prizeValue());
        } else {
            entry.setPrizeValue(null);
        }

        String url = orEmpty(req.url());
        validateMax("官方入口链接", url, 1000);
        entry.setUrl(url.trim());

        String requirements = orEmpty(req.requirements());
        validateMax("参与条件", requirements, 300);
        entry.setRequirements(requirements.trim());

        String resultNote = orEmpty(req.resultNote());
        validateMax("结果备注", resultNote, 500);
        entry.setResultNote(resultNote.trim());

        String notes = orEmpty(req.notes());
        validateMax("备注", notes, 1000);
        entry.setNotes(notes.trim());

        entry.setStarred(Boolean.TRUE.equals(req.starred()));
        entry.setDrawAt(LotteryDtos.parseDate(req.drawAt()));
        entry.setDeadlineAt(LotteryDtos.parseDate(req.deadlineAt()));
    }

    private static String validateStatus(String status) {
        if (!LotteryDtos.STATUSES.contains(status)) {
            throw new IllegalArgumentException("status 必须是 todo / entered / won / lost / skipped 之一");
        }
        return status;
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private static void validateMax(String label, String value, int maxLength) {
        if (value.trim().length() > maxLength) {
            throw new IllegalArgumentException(label + "长度不能超过 " + maxLength);
        }
    }

    /** 9 条虚构演示抽奖，主办方/链接/奖品全部通用虚构，日期相对启动时间生成。 */
    private int seedDemoRows() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        List<LotteryEntry> demo = List.of(
                demo(now, "other", "示例社区", "创作者打卡抽奖", "文具礼盒", 65.0,
                        "https://example.com/lottery/community-stationery", "评论", "todo", false,
                        at(now, 6, 20, 0), at(now, 3, 18, 0), null, "", "演示数据：社区月度打卡"),
                demo(now, "weibo", "示例品牌B", "会员日福利抽奖", "保温杯", 89.0,
                        "https://example.com/lottery/brandb-cup", "关注、@好友", "skipped", false,
                        at(now, 7, 20, 0), at(now, 4, 12, 0), null, "", "演示数据：规则不符合，已跳过"),
                demo(now, "x", "示例数码", "桌面好物分享抽奖", "机械键盘", 299.0,
                        "https://example.com/lottery/digital-keyboard", "转发、带话题", "lost", false,
                        at(now, -2, 19, 30), null, at(now, -6, 0, 0), "演示结果：未中奖", "演示数据：已核对开奖"),
                demo(now, "other", "示例读书会", "月度书单抽奖", "精选图书 2 册", 76.0,
                        "https://example.com/lottery/book-club", "关注", "won", true,
                        at(now, -1, 20, 0), null, at(now, -4, 0, 0), "演示结果：已收到领奖通知", "演示数据：中奖归档"),
                demo(now, "weibo", "示例生活", "早鸟体验抽奖", "咖啡豆一包", 58.0,
                        "https://example.com/lottery/life-beans", "关注、点赞", "todo", false,
                        at(now, 8, 20, 0), at(now, 5, 12, 0), null, "", "演示数据：待参与"),
                demo(now, "x", "示例户外", "轻徒步装备抽奖", "运动水壶", 120.0,
                        "https://example.com/lottery/outdoor-bottle", "关注、转发", "entered", true,
                        at(now, 4, 21, 0), null, now.minusHours(6), "", "演示数据：重点盯开奖"),
                demo(now, "weibo", "示例生活", "周末咖啡券抽奖", "咖啡券 3 张", 90.0,
                        "https://example.com/lottery/life-coffee", "关注、点赞", "entered", false,
                        at(now, 2, 20, 0), null, now.minusHours(2), "", "演示数据：今日已参与"),
                demo(now, "x", "示例科技", "新品体验官招募", "图书礼包", 128.0,
                        "https://example.com/lottery/tech-books", "关注、评论", "todo", true,
                        at(now, 5, 18, 0), at(now, 2, 12, 0), null, "", "演示数据：重点待参与"),
                demo(now, "weibo", "示例品牌A", "春季好物转发抽奖", "无线降噪耳机", 399.0,
                        "https://example.com/lottery/spring-audio", "关注、转发", "entered", true,
                        at(now, 3, 20, 0), at(now, 1, 18, 0), now.minusHours(1), "", "演示数据：重点待开奖"));
        return repository.saveAll(demo).size();
    }

    /** 以北京时间设定演示开奖/截止时刻，再换算为 UTC 存储，前端按本地时区显示自然小时。 */
    private static LocalDateTime at(LocalDateTime nowUtc, long days, int hour, int minute) {
        return nowUtc.atZone(ZoneOffset.UTC)
                .withZoneSameInstant(ZoneId.of("Asia/Shanghai"))
                .plusDays(days)
                .withHour(hour)
                .withMinute(minute)
                .withSecond(0)
                .withNano(0)
                .withZoneSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
    }

    private static LotteryEntry demo(
            LocalDateTime now,
            String platform,
            String organizer,
            String title,
            String prize,
            Double prizeValue,
            String url,
            String requirements,
            String status,
            boolean starred,
            LocalDateTime drawAt,
            LocalDateTime deadlineAt,
            LocalDateTime enteredAt,
            String resultNote,
            String notes) {
        LotteryEntry e = new LotteryEntry();
        e.setPlatform(platform);
        e.setOrganizer(organizer);
        e.setTitle(title);
        e.setPrize(prize);
        e.setPrizeValue(prizeValue);
        e.setUrl(url);
        e.setRequirements(requirements);
        e.setStatus(status);
        e.setStarred(starred);
        e.setDrawAt(drawAt);
        e.setDeadlineAt(deadlineAt);
        e.setEnteredAt(enteredAt);
        e.setResultNote(resultNote);
        e.setNotes(notes);
        e.setCreatedAt(now);
        return e;
    }
}
