package com.xiaole.workbench.knowledge.service;

import com.xiaole.workbench.knowledge.dto.KnowledgeDtos;
import com.xiaole.workbench.knowledge.entity.IngestionJob;
import com.xiaole.workbench.knowledge.entity.KnowledgeChunk;
import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import com.xiaole.workbench.knowledge.repository.IngestionJobRepository;
import com.xiaole.workbench.knowledge.repository.KnowledgeChunkRepository;
import com.xiaole.workbench.knowledge.repository.KnowledgeDocumentRepository;
import com.xiaole.workbench.knowledge.support.KnowledgeMapper;
import com.xiaole.workbench.knowledge.support.LargePdfPipeline;
import com.xiaole.workbench.knowledge.support.VectorMath;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 虚构演示数据 seed（幂等）：
 * - 100MB / 1180 页产品手册，3200 条父子 chunk（320 父 + 2880 子），完整 6 阶段入库 trace；
 * - 另有 5 份不同状态/权限域文档：已索引/处理中/失败可重试/受限权限；
 * - 1 条重复文件拦截任务记录（文件级双 hash 幂等证据）。
 * 所有内容均为虚构示例，不含真实姓名、联系方式、公司或凭证。
 */
@Service
public class KnowledgeSeedService {

    private static final DateTimeFormatter TRACE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String MANUAL_HASH =
            VectorMath.sha256("demo-fictional-product-manual-x200-100mb-v1");

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final IngestionJobRepository jobRepository;
    private final LargePdfPipeline pipeline;

    public KnowledgeSeedService(
            KnowledgeDocumentRepository documentRepository,
            KnowledgeChunkRepository chunkRepository,
            IngestionJobRepository jobRepository,
            LargePdfPipeline pipeline) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.jobRepository = jobRepository;
        this.pipeline = pipeline;
    }

    @PostConstruct
    public void initialize() {
        KnowledgeDtos.SeedResult result = seedIfEmpty();
        System.out.println("[module-knowledge] seed on startup: " + result);
    }

    @Transactional
    public synchronized KnowledgeDtos.SeedResult seedIfEmpty() {
        long existingDocs = documentRepository.count();
        long existingChunks = chunkRepository.count();
        long existingJobs = jobRepository.count();
        if (existingDocs > 0) {
            return new KnowledgeDtos.SeedResult(false, true, 0, 0, 0,
                    existingDocs, existingChunks, existingJobs);
        }

        LocalDateTime now = LocalDateTime.now();
        int insertedChunks = 0;

        // 1) 100MB 产品手册（大 PDF 流水线基准文档；原口径与评测集保持不变）
        KnowledgeDocument manual = saveDocument(
                "星桥智控 X200 工业网关产品手册（100MB）", "pdf", "100MB 产品手册.pdf",
                104857600L, 1180, MANUAL_HASH, "INDEXED", 3200, 320, 2880, 462000L,
                "public", 0.912, 0.021, true, 47, null, "", now.minusSeconds(900),
                "demo-archive", "", null, "");
        insertManualChunks(manual.getId());
        insertedChunks += 3200;
        saveJob(manual.getId(), "INDEXED", 100, 1, 1180, 1180, 47, 32, 60, "",
                manualTrace(now.minusSeconds(900), 462000L),
                now.minusSeconds(900), now.minusSeconds(900).plusSeconds(462), 462000L);
        // 重复文件拦截记录：文件 hash 命中已有文档，拒绝再次解析与入库
        saveJob(manual.getId(), "FAILED", 0, 1, 1180, 0, 0, 32, 60,
                "DUPLICATE_FILE_REJECTED: file_hash=" + MANUAL_HASH.substring(0, 16)
                        + "... 已存在于 document #" + manual.getId()
                        + "，文件级幂等拦截，跳过解析/分块/向量化",
                KnowledgeMapper.writeTrace(List.of(
                        new KnowledgeDtos.StageTraceEntry("PENDING", 0, 0, "登记重复文件", TRACE_TIME.format(now.minusSeconds(120))),
                        new KnowledgeDtos.StageTraceEntry("FAILED", 0, 0, "DUPLICATE_FILE_REJECTED", TRACE_TIME.format(now.minusSeconds(119))))),
                now.minusSeconds(120), now.minusSeconds(119), 1200L);

        // 2) 抽奖规则说明（业务化：来源 module-lottery，引用指向中奖演示条目）
        KnowledgeDocument quick = saveDocument(
                "抽奖规则说明与领奖流程", "pdf", "lottery-rule-guide.pdf",
                3355443L, 24, sha("demo-lottery-rule-guide"), "INDEXED", 68, 8, 60,
                18600L, "public", 0.978, 0.004, false, 0, null, "", now.minusSeconds(800),
                "module-lottery", "lottery_entry", 4L, "");
        insertedChunks += insertSimpleChunks(quick.getId(), 8, 60, 24,
                "抽奖规则说明", List.of(
                        "领奖金额阈值 200 元：小额由主管一签，大额需主管与财务会签",
                        "同一平台+同一活动重复登记或重复参与由规则引擎拦截并落命中日志",
                        "中奖状态 won 的条目可发起领奖审批，流程终态回调更新结果备注",
                        "演示链接与主办方均为虚构示例，详见 example.com 演示入口"));
        saveJob(quick.getId(), "INDEXED", 100, 1, 24, 24, 0, 32, 60, "",
                simpleTrace(now.minusSeconds(800), 18600L, 24, "文本层覆盖率 0.978，未触发 OCR"),
                now.minusSeconds(800), now.minusSeconds(800).plusSeconds(19), 18600L);

        // 3) 员工手册与任务规范（业务化：来源 module-executive）
        KnowledgeDocument firmware = saveDocument(
                "员工手册与任务规范", "md", "employee-task-handbook.md",
                1468006L, 18, sha("demo-employee-task-handbook"), "INDEXED", 54, 6, 48,
                12400L, "internal", 0.995, 0.001, false, 0, null, "", now.minusSeconds(700),
                "module-executive", "employee", 1L, "");
        insertedChunks += insertSimpleChunks(firmware.getId(), 6, 48, 18,
                "员工手册与任务规范", List.of(
                        "员工任务状态包含 working / pending / blocked / done 四类",
                        "任务超时 60 分钟未完成由规则判定触发催办并更新催办标记",
                        "超时催办记录写入流程任务与集成事件，支持按员工追溯"));
        saveJob(firmware.getId(), "INDEXED", 100, 1, 18, 18, 0, 32, 60, "",
                simpleTrace(now.minusSeconds(700), 12400L, 18, "Markdown 文本层直接解析"),
                now.minusSeconds(700), now.minusSeconds(700).plusSeconds(12), 12400L);

        // 4) 面试准备资料与项目复盘（业务化：来源 module-executive，处理中 EMBEDDING 86%）
        KnowledgeDocument review = saveDocument(
                "面试准备资料与项目复盘", "pdf", "interview-prep-review.pdf",
                18874368L, 64, sha("demo-interview-prep-review"), "EMBEDDING", 190, 20, 170,
                0L, "internal", 0.884, 0.032, true, 4, null, "", now.minusSeconds(60),
                "module-executive", "employee_task", 2L, "");
        insertedChunks += insertSimpleChunks(review.getId(), 20, 170, 55,
                "面试准备资料", List.of(
                        "项目复盘重点：规则与代码解耦、流程状态机幂等与乐观锁设计",
                        "业务联动覆盖知识库发布审批、抽奖金额阈值链与员工任务超时催办"));
        saveJob(review.getId(), "EMBEDDING", 86, 1, 64, 55, 4, 32, 60, "",
                simpleTrace(now.minusSeconds(60), 54000L, 55, "批量向量化进行中，限流 60 批/分钟"),
                now.minusSeconds(60), null, 54000L);

        // 5) 归档表单清单（失败可重试，质量门未通过 + OCR 超时）
        KnowledgeDocument legacy = saveDocument(
                "归档表单清单（历史版本）", "pdf", "legacy-form-checklist.pdf",
                7340032L, 36, sha("demo-legacy-form-checklist"), "FAILED", 0, 0, 0,
                0L, "public", 0.610, 0.184, true, 3, null,
                "第 17 页文本层质量门未通过（覆盖率 0.31 / 乱码率 0.44），OCR 服务超时，支持单页断点重试",
                now.minusSeconds(300), "module-executive", "", null, "");
        saveJob(legacy.getId(), "FAILED", 42, 1, 36, 15, 3, 32, 60,
                "OCR_TIMEOUT_AT_PAGE_17: coverage=0.31 < 0.85, garbledRate=0.44 > 0.05, "
                        + "可调用 POST /api/knowledge/jobs/{id}/retry 从第 15 页断点续跑",
                KnowledgeMapper.writeTrace(List.of(
                        new KnowledgeDtos.StageTraceEntry("PENDING", 0, 0, "任务入队", TRACE_TIME.format(now.minusSeconds(300))),
                        new KnowledgeDtos.StageTraceEntry("PARSING", 22, 8, "流式逐页解析", TRACE_TIME.format(now.minusSeconds(298))),
                        new KnowledgeDtos.StageTraceEntry("CHUNKING", 42, 15, "第 17 页触发 OCR 兜底", TRACE_TIME.format(now.minusSeconds(295))),
                        new KnowledgeDtos.StageTraceEntry("FAILED", 42, 15, "OCR 超时，保留断点 processedPages=15", TRACE_TIME.format(now.minusSeconds(293))))),
                now.minusSeconds(300), now.minusSeconds(293), 7000L);

        // 6) 受限薪酬测算表（restricted，用于验证权限前置过滤与敏感文档规则拦截）
        KnowledgeDocument restricted = saveDocument(
                "受限薪酬测算表（敏感文档）", "pdf", "restricted-compensation-model.pdf",
                2202009L, 12, sha("demo-restricted-compensation-model"), "INDEXED", 30, 4, 26,
                8200L, "restricted", 0.991, 0.002, false, 0, null, "", now.minusSeconds(500),
                "module-executive", "employee", 3L, "");
        insertedChunks += insertSimpleChunks(restricted.getId(), 4, 26, 12,
                "受限薪酬测算表", List.of(
                        "敏感文档：仅 restricted 作用域可检索，public 检索被规则引擎拦截并落命中日志",
                        "本表用于演示权限前置过滤 pre-filter 与敏感文档规则拦截联动"));
        saveJob(restricted.getId(), "INDEXED", 100, 1, 12, 12, 0, 32, 60, "",
                simpleTrace(now.minusSeconds(500), 8200L, 12, "受限权限文档完成索引"),
                now.minusSeconds(500), now.minusSeconds(500).plusSeconds(8), 8200L);

        long docs = documentRepository.count();
        long chunks = chunkRepository.count();
        long jobs = jobRepository.count();
        return new KnowledgeDtos.SeedResult(true, false, 6, insertedChunks, 7, docs, chunks, jobs);
    }

    private KnowledgeDocument saveDocument(
            String title, String docType, String fileName, long fileSizeBytes, int pageCount,
            String fileHash, String status, int chunkCount, int parentCount, int childCount,
            long durationMs, String scope, double coverage, double garbledRate,
            boolean ocrTriggered, int ocrPages, Long duplicateOfId, String note, LocalDateTime createdAt,
            String sourceModule, String businessRefType, Long businessRefId, String reviewNote) {
        KnowledgeDocument doc = new KnowledgeDocument();
        doc.setTitle(title);
        doc.setDocType(docType);
        doc.setFileName(fileName);
        doc.setFileSizeBytes(fileSizeBytes);
        doc.setPageCount(pageCount);
        doc.setFileHash(fileHash);
        doc.setStatus(status);
        doc.setChunkCount(chunkCount);
        doc.setParentChunkCount(parentCount);
        doc.setChildChunkCount(childCount);
        doc.setIngestionDurationMs(durationMs);
        doc.setAccessScope(scope);
        doc.setTextLayerCoverage(coverage);
        doc.setGarbledRate(garbledRate);
        doc.setOcrTriggered(ocrTriggered);
        doc.setOcrPages(ocrPages);
        doc.setDuplicateOfId(duplicateOfId);
        doc.setDuplicateRejectionNote(note);
        doc.setSourceModule(sourceModule == null ? "" : sourceModule);
        doc.setBusinessRefType(businessRefType == null ? "" : businessRefType);
        doc.setBusinessRefId(businessRefId);
        doc.setReviewNote(reviewNote == null ? "" : reviewNote);
        doc.setCreatedAt(createdAt);
        return documentRepository.save(doc);
    }

    private void saveJob(
            Long documentId, String stage, int progress, int attempt, int totalPages,
            int processedPages, int ocrPages, int batchSize, int rateLimit,
            String error, String trace, LocalDateTime startedAt, LocalDateTime finishedAt, long durationMs) {
        IngestionJob job = new IngestionJob();
        job.setDocumentId(documentId);
        job.setStage(stage);
        job.setProgressPercent(progress);
        job.setAttemptNo(attempt);
        job.setTotalPages(totalPages);
        job.setProcessedPages(processedPages);
        job.setOcrPages(ocrPages);
        job.setBatchSize(batchSize);
        job.setRateLimitPerMin(rateLimit);
        job.setErrorMessage(error);
        job.setStageTrace(trace);
        job.setStartedAt(startedAt);
        job.setFinishedAt(finishedAt);
        job.setDurationMs(durationMs);
        jobRepository.save(job);
    }

    /** 100MB 手册 3200 条父子 chunk：320 父块 + 2880 子块，真实计算 hash 与向量。 */
    private void insertManualChunks(long documentId) {
        List<KnowledgeChunk> batch = new ArrayList<>(200);
        int index = 0;
        for (int p = 0; p < 320; p++) {
            int pageStart = Math.min(1180, p * 4 + 1);
            int pageEnd = Math.min(1180, pageStart + 3);
            String heading = manualHeading(pageStart);
            String parentContent = buildParentContext(heading, pageStart, pageEnd, p);
            KnowledgeChunk parent = pipeline.buildChunk(documentId, null, "parent", index++,
                    pageStart, pageEnd, parentContent, "text");
            batch.add(parent);
            flushIfNeeded(batch);

            for (int c = 0; c < 9; c++) {
                int childPage = Math.min(1180, pageStart + (c % 4));
                String body = buildChildContent(heading, childPage, p, c, index);
                KnowledgeChunk child = pipeline.buildChunk(documentId, null, "child", index++,
                        childPage, Math.min(1180, childPage + 1), body,
                        LargePdfPipeline.detectContentType(body));
                // parent id 由数据库生成，先暂存序号，保存父块后回填
                child.setParentChunkId((long) -(p + 1));
                batch.add(child);
                flushIfNeeded(batch);
            }
        }
        flushIfNeeded(batch);
        linkParentChunkIds(documentId);
    }

    private void linkParentChunkIds(long documentId) {
        List<KnowledgeChunk> parents = chunkRepository.findByDocumentIdOrderByPageStartAscChunkIndexAsc(documentId)
                .stream().filter(c -> "parent".equals(c.getChunkLevel())).toList();
        List<KnowledgeChunk> children = chunkRepository.findByDocumentIdOrderByPageStartAscChunkIndexAsc(documentId)
                .stream().filter(c -> "child".equals(c.getChunkLevel())).toList();
        // 父块按 chunk_index 升序，对应保存顺序 0,10,20...
        java.util.Map<Long, Long> bySlot = new java.util.HashMap<>();
        for (int i = 0; i < parents.size(); i++) {
            bySlot.put((long) (i + 1), parents.get(i).getId());
        }
        List<KnowledgeChunk> toUpdate = new ArrayList<>();
        for (KnowledgeChunk child : children) {
            Long slot = child.getParentChunkId();
            if (slot != null && slot < 0) {
                Long realParent = bySlot.get(-slot);
                if (realParent != null) {
                    child.setParentChunkId(realParent);
                    toUpdate.add(child);
                }
            }
        }
        for (int i = 0; i < toUpdate.size(); i += 200) {
            chunkRepository.saveAll(toUpdate.subList(i, Math.min(i + 200, toUpdate.size())));
        }
    }

    private int insertSimpleChunks(
            long documentId, int parentCount, int childCount, int pageCount,
            String docLabel, List<String> facts) {
        List<KnowledgeChunk> batch = new ArrayList<>(200);
        int index = 0;
        for (int p = 0; p < parentCount; p++) {
            int pageStart = Math.max(1, p * Math.max(1, pageCount / parentCount) + 1);
            int pageEnd = Math.min(pageCount, pageStart + 1);
            String parentText = "【" + docLabel + " · 父块上下文 P." + pageStart + "-P." + pageEnd + "】"
                    + "本父块汇总章节上下文，覆盖安装、配置、维护与故障排查要点，供子块引用溯源时回溯完整语义。"
                    + facts.get(p % facts.size()) + "（父块序号 " + p + "）";
            KnowledgeChunk parent = pipeline.buildChunk(documentId, null, "parent", index++,
                    pageStart, pageEnd, parentText, "text");
            batch.add(parent);
            long expectedParentSlot = -(p + 1);
            int childrenForParent = childCount / parentCount + (p < childCount % parentCount ? 1 : 0);
            for (int c = 0; c < childrenForParent; c++) {
                int page = Math.min(pageCount, pageStart + (c % 2));
                String fact = facts.get((p + c) % facts.size());
                String childText = buildSimpleChild(docLabel, fact, page, index, facts);
                KnowledgeChunk child = pipeline.buildChunk(documentId, null, "child", index++,
                        page, page, childText, LargePdfPipeline.detectContentType(childText));
                child.setParentChunkId(expectedParentSlot);
                batch.add(child);
                flushIfNeeded(batch);
            }
        }
        if (!batch.isEmpty()) {
            chunkRepository.saveAll(batch);
            batch.clear();
        }
        linkParentChunkIds(documentId);
        return parentCount + childCount;
    }

    private String buildSimpleChild(String docLabel, String fact, int page, int index, List<String> facts) {
        StringBuilder sb = new StringBuilder();
        sb.append("【").append(docLabel).append(" · P.").append(page).append("】")
                .append(fact).append("。");
        for (int i = 0; i < facts.size(); i++) {
            sb.append("关联说明 ").append(i + 1).append("：").append(facts.get((i + index) % facts.size()))
                    .append("；现场执行时须先断电并核对端子标识，记录检查结果以便后续追溯。");
        }
        padContext(sb, 980 + (index % 120), docLabel, page, index);
        sb.append("（页码 P.").append(page).append("，片段 ").append(index).append("）");
        return sb.toString();
    }

    private void flushIfNeeded(List<KnowledgeChunk> batch) {
        if (batch.size() >= 200) {
            chunkRepository.saveAll(batch);
            batch.clear();
        }
    }

    /** 关键语义块：4 类问答样例（事实查询/步骤操作/表格数值/跨页综合）的真实检索语料。 */
    private String buildChildContent(String heading, int page, int parentIdx, int childIdx, int globalIndex) {
        String body = switch (page) {
            case 18 -> "【第3章 首次安装步骤】星桥智控 X200 工业网关首次安装包含四个步骤："
                    + "步骤一，断电状态下将设备固定于标准 35mm DIN 导轨，确认卡扣完全锁止；"
                    + "步骤二，接入 24V DC 直流电源，端子 L+ 与 M 不得反接，接地端子须连接独立保护地；"
                    + "步骤三，使用超五类及以上网线连接 ETH0/ETH1 千兆以太网口，RS-485 端子按 A/B 极性接入现场总线；"
                    + "步骤四，上电后等待约 30 秒自检，RUN 绿灯常亮、SYS 黄灯熄灭表示安装完成。"
                    + "若 RUN 灯红灯闪烁且现场无法联网，请按第 9 章故障排查流程复核供电与网线。";
            case 40 -> "【第4章 供电与接地】X200 额定输入为 24V DC，允许范围 21.6V~26.4V，"
                    + "电源端子支持反接保护与浪涌抑制；保护地须使用不小于 1.5mm² 铜线接入机柜接地排。";
            case 80 -> "【第5章 参数配置】通过本地维护串口或 Web 配置页设置串口波特率"
                    + "（9600 / 19200 / 38400 / 115200 bps）、数据位 8、停止位 1、校验位无，"
                    + "并为每个 RS-485 端口设定唯一 Modbus 从站地址（范围 1~247）。"
                    + "修改后点击保存并重启通信服务，使用轮询工具读取寄存器 40001 验证连通性。";
            case 210 -> "【第7章 定期维护】建议每 6 个月执行一次例行维护："
                    + "检查 DIN 导轨卡扣与端子紧固力矩（0.5~0.8 N·m），清理外壳散热槽积尘，"
                    + "核对固件版本与配置备份，记录 RUN/ALM 指示灯状态。"
                    + "清洁时须断电，使用干燥无尘布擦拭，禁止使用腐蚀性溶剂或高压水枪。";
            case 312 -> "【第9章 故障排查】现象：现场无法联网且 ALM 指示灯红灯闪烁。"
                    + "排查顺序：1) 用万用表测量 24V DC 端子电压是否在 21.6V~26.4V 范围内；"
                    + "2) 检查 ETH0 网线水晶头与交换机端口链路灯，必要时更换网线；"
                    + "3) 确认 IP 地址、子网掩码与网关配置与现场网段一致；"
                    + "4) 若使用 RS-485 总线，核对 A/B 接线极性与终端电阻 120Ω；"
                    + "5) 导出诊断日志并对照第 3 章安装步骤复核 24V 供电与接地接线。";
            case 503 -> "【附录A 规格参数表】| 参数项 | X200 标准型 | 备注 | "
                    + "| 额定功耗 | 12W | 24V DC 满载常态 | | 峰值功耗 | 18W | 上电瞬间 | "
                    + "| 以太网口 | 2×10/100/1000Mbps | 支持链路聚合 | "
                    + "| 串口 | 2×RS-485 | 隔离 2.5kV | "
                    + "| 工作温度 | -20℃ ~ 70℃ | 无凝露 | | 防护等级 | IP30 | 导轨安装 |";
            case 512 -> "【附录A 环境规格】X200 的工作温度范围为 -20℃ 至 70℃，"
                    + "存储温度范围为 -40℃ 至 85℃，相对湿度 5%~95%（无凝露），海拔适用上限 3000 米。"
                    + "高温环境下部署时须保证机柜通风间距不小于 50mm，并避免阳光直射；"
                    + "若环境温度长期高于 60℃，建议降额使用并校验外壳温升与安装散热要求。";
            case 1120 -> "【第12章 安全须知】设备仅由具备资质的电气人员安装与维护；"
                    + "带电端子可能造成触电，操作前须切断上级电源并等待 3 分钟放电；禁止在易燃易爆环境开盖。";
            default -> buildTemplateChild(heading, page, parentIdx, childIdx);
        };
        StringBuilder out = new StringBuilder(body);
        padContext(out, 980 + (globalIndex % 140), heading, page, globalIndex);
        return out.append("（页码 P.").append(page).append("，片段 ").append(globalIndex).append("）").toString();
    }

    /** 将片段补齐到 500-800 token 区间（中文约 1.5 字符/token），同时保证内容唯一。 */
    private void padContext(StringBuilder sb, int targetChars, String heading, int page, int seed) {
        String[] clauses = {
                "现场执行提示：操作前切断上级电源并等待 3 分钟放电，确认 24V DC 端子电压处于 21.6V~26.4V 范围内。",
                "章节上下文：" + heading + " 对应页码 P." + page + "，子块与其父块通过 parentChunkId 关联，引用时同时给出文档名与页码。",
                "质量与幂等：本页文本层经覆盖率与乱码率质量门校验，分块内容以 SHA-256 content_hash 去重，避免重复入库。",
                "运维记录要求：建议保存配置备份、端子紧固力矩记录与诊断日志编号，便于后续故障追溯与跨页综合排查。"
        };
        int round = 0;
        while (sb.length() < targetChars) {
            sb.append(clauses[(seed + round) % clauses.length])
              .append("〔").append(seed).append('-').append(round).append('〕');
            round++;
        }
    }

    private String buildTemplateChild(String heading, int page, int parentIdx, int childIdx) {
        String[] aspects = {
                "安装与接线检查：确认 DIN 导轨卡扣锁止、24V DC 电源极性正确，接地端子连接可靠，"
                        + "ETH0 千兆网口链路灯常亮，RS-485 A/B 极性无误。",
                "运行与参数配置：核对波特率、Modbus 从站地址与 IP 网段配置，"
                        + "保存配置后重启通信服务，并通过寄存器 40001 验证数据轮询。",
                "定期维护与清洁：每 6 个月检查端子紧固力矩 0.5~0.8 N·m，清理散热槽积尘，"
                        + "导出诊断日志并备份配置，禁止带电擦拭或使用腐蚀性溶剂。",
                "故障排查与规格复核：红灯闪烁时依次检查供电 21.6V~26.4V、网线链路、IP 配置与 120Ω 终端电阻；"
                        + "规格表额定功耗 12W、峰值 18W、工作温度 -20℃~70℃。"
        };
        StringBuilder sb = new StringBuilder("【").append(heading).append(" · P.").append(page).append("】");
        sb.append(aspects[(parentIdx + childIdx) % aspects.length]);
        for (int i = 0; i < 3; i++) {
            sb.append(" 补充说明 ").append(i + 1).append("：")
                    .append(aspects[(parentIdx + childIdx + i + 1) % aspects.length])
                    .append("本节适用于 X200 标准型工业网关的现场部署与运维场景，")
                    .append("所有参数以附录 A 规格参数表为准，执行前请确认已断电并完成配置备份。");
        }
        return sb.toString();
    }

    private String buildParentContext(String heading, int start, int end, int parentIdx) {
        StringBuilder sb = new StringBuilder("【父块上下文 · ")
                .append(heading).append(" · P.").append(start).append("-P.").append(end).append("】")
                .append("父块保留章节级上下文，不被送入检索打分；其下 9 个子块按标题层级与页码切分，")
                .append("子块 500-800 token，重叠比例 12%。本章节涵盖安装步骤、供电接地、参数配置、")
                .append("定期维护、故障排查与规格参数等主题，引用时通过 parentChunkId 回溯本父块。")
                .append(" 章节要点：");
        for (int i = 0; i < 8; i++) {
            sb.append("（").append(i + 1).append("）")
                    .append("第 ").append(parentIdx + 1).append(" 节要点 ")
                    .append("围绕 X200 工业网关的现场安装、24V 供电、串口与以太网配置、")
                    .append("每 6 个月例行维护、红灯闪烁故障排查及额定功耗 12W 等规格指标展开；")
                    .append("关联片段 ").append(parentIdx).append('-').append(i).append(' ');
        }
        padContext(sb, 2450 + (parentIdx % 160), heading, start, parentIdx * 17);
        return sb.toString();
    }

    private String manualHeading(int page) {
        if (page <= 38) return "第3章 首次安装步骤";
        if (page <= 75) return "第4章 供电与接地";
        if (page <= 140) return "第5章 参数配置";
        if (page <= 209) return "第6章 通信协议";
        if (page <= 260) return "第7章 定期维护";
        if (page <= 360) return "第9章 故障排查";
        if (page <= 520) return "附录A 规格参数表";
        if (page <= 1000) return "第10章 应用案例";
        return "第12章 安全须知";
    }

    private String manualTrace(LocalDateTime start, long durationMs) {
        LocalDateTime base = start;
        return KnowledgeMapper.writeTrace(List.of(
                new KnowledgeDtos.StageTraceEntry("PENDING", 0, 0,
                        "登记 100MB 产品手册.pdf，file_hash 去重通过", TRACE_TIME.format(base)),
                new KnowledgeDtos.StageTraceEntry("PARSING", 20, 236,
                        "流式逐页解析 1180 页；文本层质量门触发 47 页 OCR 兜底", TRACE_TIME.format(base.plusSeconds(78))),
                new KnowledgeDtos.StageTraceEntry("CHUNKING", 48, 590,
                        "标题层级+页码父子分块，子块 500-800 token / 12% 重叠", TRACE_TIME.format(base.plusSeconds(184))),
                new KnowledgeDtos.StageTraceEntry("EMBEDDING", 82, 1020,
                        "批量向量化 32/批，限流 60 批/分钟", TRACE_TIME.format(base.plusSeconds(355))),
                new KnowledgeDtos.StageTraceEntry("INDEXED", 100, 1180,
                        "3200 条父子 chunk 索引完成，耗时 " + (durationMs / 1000) + "s", TRACE_TIME.format(base.plusSeconds(462)))));
    }

    private String simpleTrace(LocalDateTime start, long durationMs, int pages, String note) {
        long sec = Math.max(1, durationMs / 1000);
        return KnowledgeMapper.writeTrace(List.of(
                new KnowledgeDtos.StageTraceEntry("PENDING", 0, 0, "任务入队", TRACE_TIME.format(start)),
                new KnowledgeDtos.StageTraceEntry("PARSING", 25, pages / 3, note, TRACE_TIME.format(start.plusSeconds(sec / 4))),
                new KnowledgeDtos.StageTraceEntry("CHUNKING", 55, pages * 2 / 3, "父子分块与双 hash 去重", TRACE_TIME.format(start.plusSeconds(sec / 2))),
                new KnowledgeDtos.StageTraceEntry("EMBEDDING", 85, pages, "批量向量化", TRACE_TIME.format(start.plusSeconds(sec * 3 / 4))),
                new KnowledgeDtos.StageTraceEntry("INDEXED", 100, pages, "索引完成", TRACE_TIME.format(start.plusSeconds(sec)))));
    }

    private static String sha(String s) {
        return VectorMath.sha256(s);
    }
}
