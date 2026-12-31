package com.xiaole.workbench.outsourcing.service;

import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.DeleteResult;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.ListResult;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.ModelStat;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.Overview;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.RecordInput;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.RecordOut;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.SeedResult;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.TypeStat;
import com.xiaole.workbench.outsourcing.entity.OutsourcingRecord;
import com.xiaole.workbench.outsourcing.repository.OutsourcingRepository;
import jakarta.annotation.PostConstruct;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 外包看板业务逻辑：登记把活外包给各模型的记录。
 * 校验与移植源 server/src/actions.ts 一致（model 枚举另含 xiaoyang）；
 * 空表时自动灌入全虚构演示数据（日期相对启动时间偏移），不覆盖已有数据。
 */
@Service
public class OutsourcingService {

    static final List<String> MODELS =
            List.of("workbuddy", "yuanbao", "chatgpt", "gemini", "grok", "xiaoyang");
    static final List<String> TASK_TYPES =
            List.of("文案", "脚本分镜", "截图识别", "资料初筛", "本地整理", "代码", "视频生成", "分析", "其他");
    static final List<String> STATUSES = List.of("进行中", "已完成", "失败", "已弃用");

    private static final Set<String> MODEL_SET = Set.copyOf(MODELS);
    private static final Set<String> TASK_TYPE_SET = Set.copyOf(TASK_TYPES);
    private static final Set<String> STATUS_SET = Set.copyOf(STATUSES);
    private static final Pattern DATE_PATTERN = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Pattern TIME_PATTERN = Pattern.compile("^\\d{2}:\\d{2}$");
    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final OutsourcingRepository repository;

    public OutsourcingService(OutsourcingRepository repository) {
        this.repository = repository;
    }

    /** schema.sql 已由 Spring SQL init 在 JPA 之前执行；此处仅在空表时灌入演示数据。 */
    @PostConstruct
    public void initialize() {
        long total = repository.count();
        if (total == 0) {
            int seeded = seedDemoRows();
            System.out.println("[module-outsourcing] initialized demo records: " + seeded);
        } else {
            System.out.println("[module-outsourcing] records already present: " + total);
        }
    }

    public ListResult list(int limit) {
        if (limit < 1 || limit > 1000) {
            throw new IllegalArgumentException("limit 范围 1..1000");
        }
        List<RecordOut> records =
                repository
                        .findAllByOrderByOccurredDateDescOccurredTimeDescIdDesc(PageRequest.of(0, limit))
                        .stream()
                        .map(RecordOut::from)
                        .toList();
        return new ListResult(records);
    }

    public Overview overview() {
        List<OutsourcingRecord> all =
                repository.findAllByOrderByOccurredDateDescOccurredTimeDescIdDesc();
        LocalDate today = LocalDate.now(ZONE);
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        String todayStr = today.toString();
        String mondayStr = monday.toString();

        List<ModelStat> models = new ArrayList<>();
        for (String model : MODELS) {
            List<OutsourcingRecord> mine = all.stream().filter(r -> model.equals(r.getModel())).toList();
            long done = mine.stream().filter(r -> "已完成".equals(r.getStatus())).count();
            long settled = mine.stream().filter(r -> !"进行中".equals(r.getStatus())).count();
            models.add(new ModelStat(
                    model,
                    mine.stream().filter(r -> todayStr.equals(r.getOccurredDate())).count(),
                    mine.stream()
                            .filter(r -> r.getOccurredDate().compareTo(mondayStr) >= 0
                                    && r.getOccurredDate().compareTo(todayStr) <= 0)
                            .count(),
                    mine.size(),
                    mine.stream().filter(r -> "进行中".equals(r.getStatus())).count(),
                    done,
                    settled,
                    rate(done, settled)));
        }
        List<TypeStat> types = TASK_TYPES.stream()
                .map(t -> new TypeStat(t, all.stream().filter(r -> t.equals(r.getTaskType())).count()))
                .filter(t -> t.count() > 0)
                .sorted((a, b) -> Long.compare(b.count(), a.count()))
                .toList();
        long done = all.stream().filter(r -> "已完成".equals(r.getStatus())).count();
        long settled = all.stream().filter(r -> !"进行中".equals(r.getStatus())).count();
        return new Overview(
                todayStr,
                mondayStr,
                all.stream().filter(r -> todayStr.equals(r.getOccurredDate())).count(),
                all.stream()
                        .filter(r -> r.getOccurredDate().compareTo(mondayStr) >= 0
                                && r.getOccurredDate().compareTo(todayStr) <= 0)
                        .count(),
                all.size(),
                all.stream().filter(r -> "进行中".equals(r.getStatus())).count(),
                rate(done, settled),
                models,
                types,
                all.stream().limit(8).map(RecordOut::from).toList());
    }

    private static Integer rate(long done, long settled) {
        return settled == 0 ? null : (int) Math.round(done * 100.0 / settled);
    }

    @Transactional
    public RecordOut add(RecordInput req) {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        OutsourcingRecord r = new OutsourcingRecord();
        r.setOccurredDate(validDate(req.getOccurredDate()));
        r.setOccurredTime(validTime(req.getOccurredTime()));
        r.setModel(validEnum(req.getModel(), MODEL_SET, "model"));
        r.setTaskType(validEnum(req.getTaskType(), TASK_TYPE_SET, "taskType"));
        r.setSummary(validSummary(req.getSummary()));
        r.setSource(validText(req.getSource(), 200, "source"));
        r.setStatus(req.getStatus() == null ? "进行中" : validEnum(req.getStatus(), STATUS_SET, "status"));
        r.setResult(validText(req.getResult(), 1000, "result"));
        r.setNewSession(req.getNewSession());
        return RecordOut.from(repository.saveAndFlush(r));
    }

    /** 部分更新：只改请求里出现的字段，occurredTime / newSession 可显式置 null。 */
    @Transactional
    public RecordOut update(long id, RecordInput req) {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        OutsourcingRecord r = repository
                .findById(id)
                .orElseThrow(() -> new IllegalArgumentException("找不到这条记录"));
        if (req.isOccurredDatePresent()) {
            r.setOccurredDate(validDate(req.getOccurredDate()));
        }
        if (req.isOccurredTimePresent()) {
            r.setOccurredTime(validTime(req.getOccurredTime()));
        }
        if (req.isModelPresent()) {
            r.setModel(validEnum(req.getModel(), MODEL_SET, "model"));
        }
        if (req.isTaskTypePresent()) {
            r.setTaskType(validEnum(req.getTaskType(), TASK_TYPE_SET, "taskType"));
        }
        if (req.isSummaryPresent()) {
            r.setSummary(validSummary(req.getSummary()));
        }
        if (req.isSourcePresent()) {
            r.setSource(validText(req.getSource(), 200, "source"));
        }
        if (req.isStatusPresent()) {
            r.setStatus(validEnum(req.getStatus(), STATUS_SET, "status"));
        }
        if (req.isResultPresent()) {
            r.setResult(validText(req.getResult(), 1000, "result"));
        }
        if (req.isNewSessionPresent()) {
            r.setNewSession(req.getNewSession());
        }
        return RecordOut.from(repository.saveAndFlush(r));
    }

    @Transactional
    public DeleteResult delete(long id) {
        boolean existed = repository.existsById(id);
        if (existed) {
            repository.deleteById(id);
        }
        return new DeleteResult(existed, id);
    }

    /** 仅空表时才灌入演示数据；已有数据不覆盖，幂等。 */
    @Transactional
    public synchronized SeedResult seedIfEmpty() {
        long total = repository.count();
        if (total > 0) {
            return new SeedResult(0, total);
        }
        int seeded = seedDemoRows();
        return new SeedResult(seeded, repository.count());
    }

    private static String validDate(String v) {
        if (v == null || !DATE_PATTERN.matcher(v).matches()) {
            throw new IllegalArgumentException("日期格式应为 YYYY-MM-DD");
        }
        try {
            LocalDate.parse(v, DATE_FMT);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("日期格式应为 YYYY-MM-DD");
        }
        return v;
    }

    private static String validTime(String v) {
        if (v == null || v.isBlank()) {
            return null;
        }
        String t = v.trim();
        if (!TIME_PATTERN.matcher(t).matches()) {
            throw new IllegalArgumentException("时间格式应为 HH:MM");
        }
        return t;
    }

    private static String validEnum(String v, Set<String> allowed, String field) {
        if (v == null || !allowed.contains(v)) {
            throw new IllegalArgumentException(field + " 取值不合法");
        }
        return v;
    }

    private static String validSummary(String v) {
        String s = v == null ? "" : v.trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException("任务简述不能为空");
        }
        if (s.length() > 500) {
            throw new IllegalArgumentException("summary 长度不能超过 500");
        }
        return s;
    }

    private static String validText(String v, int max, String field) {
        String s = v == null ? "" : v.trim();
        if (s.length() > max) {
            throw new IllegalArgumentException(field + " 长度不能超过 " + max);
        }
        return s;
    }

    /**
     * 18 条全虚构演示记录：覆盖 6 个模型、多种任务类型与 4 种状态，
     * 日期相对启动时间偏移，保证今日 / 本周有数据。
     */
    private int seedDemoRows() {
        LocalDate today = LocalDate.now(ZONE);
        List<OutsourcingRecord> rows = new ArrayList<>();
        // 今日：进行中 + 已完成混合
        rows.add(demo(today, 0, "09:12", "workbuddy", "代码", "演示：给示例工程补一个列表接口并本地构建验证", "已完成", "演示结果：构建通过，接口返回与页面一致", true));
        rows.add(demo(today, 0, "09:40", "chatgpt", "分析", "演示：对示例改动做第二意见审查", "进行中", "", true));
        rows.add(demo(today, 0, "10:05", "gemini", "资料初筛", "演示：批量初筛示例资料并按主题分类", "已完成", "演示结果：分类清单已带回验收", true));
        rows.add(demo(today, 0, null, "xiaoyang", "文案", "演示：起草一篇示例主题短文", "进行中", "", null));
        // 本周内
        rows.add(demo(today, -1, "14:20", "workbuddy", "截图识别", "演示：批量识别截图提取文字", "已完成", "演示结果：文字结论已带回，验收通过", true));
        rows.add(demo(today, -1, "16:03", "yuanbao", "视频生成", "演示：生成一段示例主题短视频", "已完成", "演示结果：成片已交验收预览", false));
        rows.add(demo(today, -2, "11:30", "grok", "文案", "演示：围绕示例热点写三条创意文案", "已完成", "演示结果：三条文案已带回挑选", true));
        rows.add(demo(today, -2, "15:45", "gemini", "截图识别", "演示：识别一批公开页面截图并结构化回字段", "失败", "演示结果：识别结果不完整，已改派其他模型", true));
        rows.add(demo(today, -3, "10:18", "chatgpt", "文案", "演示：批量改写示例长文本并统一口径", "已完成", "演示结果：改写稿已带回验收", false));
        rows.add(demo(today, -3, "13:52", "xiaoyang", "脚本分镜", "演示：写示例短剧一集脚本与分镜", "已完成", "演示结果：脚本分镜已交验收", true));
        rows.add(demo(today, -4, "09:26", "workbuddy", "本地整理", "演示：整理示例目录文件并生成清单", "已完成", "演示结果：清单已生成，未动原文件", true));
        rows.add(demo(today, -4, "17:10", "yuanbao", "分析", "演示：对示例问题做简单分析", "已弃用", "演示结果：方案已弃用，改用其他模型结论", null));
        // 更早：累计大于本周
        rows.add(demo(today, -6, "10:00", "grok", "视频生成", "演示：生成示例短剧画面素材", "已完成", "演示结果：素材已带回挑选", true));
        rows.add(demo(today, -7, "15:15", "gemini", "分析", "演示：长文档分析并提炼要点", "已完成", "演示结果：要点清单已带回", false));
        rows.add(demo(today, -8, "11:11", "chatgpt", "代码", "演示：审查示例代码改动的边界情况", "已完成", "演示结果：审查意见已带回并逐项核对", true));
        rows.add(demo(today, -9, "14:44", "xiaoyang", "其他", "演示：核对示例看板计数与记录是否一致", "已完成", "演示结果：计数对账一致", true));
        rows.add(demo(today, -11, "09:58", "yuanbao", "文案", "演示：润色一篇示例中文稿件", "已完成", "演示结果：润色稿已带回验收", true));
        rows.add(demo(today, -12, "16:36", "grok", "分析", "演示：给示例选题提供另类第二意见", "已完成", "演示结果：第二意见已带回对比", null));
        repository.saveAllAndFlush(rows);
        return rows.size();
    }

    private static OutsourcingRecord demo(
            LocalDate today,
            int dayOffset,
            String time,
            String model,
            String taskType,
            String summary,
            String status,
            String result,
            Boolean newSession) {
        OutsourcingRecord r = new OutsourcingRecord();
        r.setOccurredDate(today.plusDays(dayOffset).toString());
        r.setOccurredTime(time);
        r.setModel(model);
        r.setTaskType(taskType);
        r.setSummary(summary);
        r.setSource("演示会话");
        r.setStatus(status);
        r.setResult(result);
        r.setNewSession(newSession);
        return r;
    }
}
