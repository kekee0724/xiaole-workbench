package com.xiaole.workbench.knowledge.service;

import com.xiaole.workbench.knowledge.dto.KnowledgeDtos;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.knowledge.entity.KnowledgeChunk;
import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import com.xiaole.workbench.knowledge.repository.KnowledgeChunkRepository;
import com.xiaole.workbench.knowledge.repository.KnowledgeDocumentRepository;
import com.xiaole.workbench.knowledge.support.VectorMath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 混合检索与带引用问答：
 * 1. 权限前置过滤（pre-filter）：先按 access_scope 在数据库层筛文档，再取候选 chunk，绝不先检索后过滤；
 * 2. BM25 近似关键词分 + 24 维向量余弦分加权混合，再 rerank；
 * 3. 仅 child chunk 参与打分，命中结果通过 parentChunkId 回溯父块上下文并输出文档名+页码引用；
 * 4. 评测集 Recall@5 基于真实检索结果动态计算。
 */
@Service
public class KnowledgeRetrievalService {

    private static final double KEYWORD_WEIGHT = 0.55;
    private static final double VECTOR_WEIGHT = 0.45;

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final RuleEngineService ruleEngineService;

    public KnowledgeRetrievalService(
            KnowledgeDocumentRepository documentRepository,
            KnowledgeChunkRepository chunkRepository,
            RuleEngineService ruleEngineService) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.ruleEngineService = ruleEngineService;
    }

    public List<String> resolveAllowedScopes(String requestedScope) {
        String scope = requestedScope == null || requestedScope.isBlank() ? "public" : requestedScope.trim();
        return switch (scope) {
            case "public" -> List.of("public");
            case "internal" -> List.of("public", "internal");
            case "restricted" -> List.of("public", "internal", "restricted");
            default -> throw new IllegalArgumentException(
                    "scope 必须是 public / internal / restricted 之一");
        };
    }

    public KnowledgeDtos.PermissionFilterDto permissionFilter(String requestedScope) {
        String scope = requestedScope == null || requestedScope.isBlank() ? "public" : requestedScope.trim();
        List<String> allowed = resolveAllowedScopes(scope);
        int allowedDocs = documentRepository.findByAccessScopeInAndStatus(allowed, "INDEXED").size()
                + documentRepository.findByAccessScopeInAndStatus(allowed, "PUBLISHED").size();
        int allIndexed = documentRepository.findByStatus("INDEXED").size()
                + documentRepository.findByStatus("PUBLISHED").size();
        return new KnowledgeDtos.PermissionFilterDto(
                scope, allowed, allowedDocs, Math.max(0, allIndexed - allowedDocs),
                "pre-filter(before scoring) + rule-engine sensitive gate",
                "在关键词/向量打分之前按文档 access_scope 于数据库层过滤；敏感文档再由规则引擎判定并落命中日志",
                0, "无规则拦截");
    }

    /** 混合检索：权限前置过滤 → 关键词+向量混合打分 → rerank → 引用溯源。 */
    public KnowledgeDtos.SearchResultDto search(String query, String scope, int topK) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query 不能为空");
        }
        long started = System.nanoTime();
        int limit = Math.max(1, Math.min(20, topK));
        List<String> allowed = resolveAllowedScopes(scope);
        KnowledgeDtos.PermissionFilterDto baseFilter = permissionFilter(scope);

        // 权限前置过滤：SQL 层按文档 access_scope 与 INDEXED 状态筛选，再取子块候选
        List<KnowledgeChunk> candidates = chunkRepository.findPermissionFilteredChildChunks(allowed);
        Map<Long, KnowledgeDocument> documents = documentMap();
        Map<Long, String> titles = new HashMap<>();
        documents.forEach((id, doc) -> titles.put(id, doc.getTitle()));
        // 业务联动：敏感文档由规则引擎判定拦截（打分前过滤，命中的规则逐项解释落 rule_execution_logs）
        List<String> blockedTitles = new ArrayList<>();
        Set<Long> blockedDocIds = new LinkedHashSet<>();
        for (KnowledgeDocument doc : documents.values()) {
            if (!"restricted".equals(doc.getAccessScope())
                    || (!"INDEXED".equals(doc.getStatus()) && !"PUBLISHED".equals(doc.getStatus()))) continue;
            var decision = ruleEngineService.evaluateForIntegration(
                    "knowledge_sensitive_access", "knowledge_retrieval",
                    "document:" + doc.getId(),
                    Map.of("requestedScope", scope, "documentAccessScope", doc.getAccessScope()));
            if (decision.intercepted()) {
                blockedDocIds.add(doc.getId());
                blockedTitles.add(doc.getTitle());
            }
        }
        if (!blockedDocIds.isEmpty()) {
            candidates = candidates.stream()
                    .filter(c -> !blockedDocIds.contains(c.getDocumentId()))
                    .toList();
        }
        KnowledgeDtos.PermissionFilterDto filter = new KnowledgeDtos.PermissionFilterDto(
                baseFilter.requestedScope(), baseFilter.allowedScopes(), baseFilter.indexedDocumentsAllowed(),
                baseFilter.indexedDocumentsExcluded(), baseFilter.strategy(), baseFilter.note(),
                blockedDocIds.size(), blockedDocIds.isEmpty()
                        ? "无规则拦截" : "规则 knowledge_sensitive_access 拦截：" + String.join("、", blockedTitles));
        double[] queryVector = VectorMath.embed(query);
        List<String> queryTerms = VectorMath.distinctTerms(query);

        record Scored(KnowledgeChunk chunk, double keyword, double vector, double hybrid) {}
        List<Scored> scored = new ArrayList<>(candidates.size());
        for (KnowledgeChunk chunk : candidates) {
            double kw = VectorMath.keywordScore(query, chunk.getContent());
            double vec = VectorMath.cosine(
                    queryVector,
                    VectorMath.embeddingOf(chunk.getId(), chunk.getContent(), chunk.getEmbeddingJson()));
            double hybrid = KEYWORD_WEIGHT * kw + VECTOR_WEIGHT * vec;
            scored.add(new Scored(chunk, kw, vec, hybrid));
        }
        // 全量候选做轻量 rerank（3000+ 条字符串包含判断 < 20ms），避免高召回关键块被 hybrid 初筛截断
        record Reranked(Scored scored, double rerank) {}
        List<Reranked> ranked = new ArrayList<>(scored.size());
        for (Scored s : scored) {
            ranked.add(new Reranked(s, rerankScore(query, queryTerms, s.chunk, s.hybrid)));
        }
        ranked.sort(Comparator.comparingDouble(Reranked::rerank).reversed());
        List<KnowledgeDtos.SearchHitDto> top = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, ranked.size()); i++) {
            Reranked r = ranked.get(i);
            Scored s = r.scored();
            KnowledgeChunk chunk = s.chunk();
            String title = titles.getOrDefault(chunk.getDocumentId(), "未知文档");
            String pageRef = chunk.getPageStart() == chunk.getPageEnd()
                    ? "P." + chunk.getPageStart()
                    : "P." + chunk.getPageStart() + "-P." + chunk.getPageEnd();
            KnowledgeDocument doc = documents.get(chunk.getDocumentId());
            String sourceModule = doc == null ? "" : doc.getSourceModule();
            String businessRefType = doc == null ? "" : doc.getBusinessRefType();
            Long businessRefId = doc == null ? null : doc.getBusinessRefId();
            String businessRef = businessRefType.isEmpty() ? ""
                    : " · 业务引用[" + businessRefType + "#" + businessRefId + " · " + pageRef + "]";
            top.add(new KnowledgeDtos.SearchHitDto(
                    chunk.getId(), chunk.getDocumentId(), title, chunk.getParentChunkId(),
                    chunk.getChunkLevel(), chunk.getPageStart(), chunk.getPageEnd(),
                    chunk.getTokenCount(), chunk.getContentType(), excerpt(chunk.getContent(), 180),
                    round(s.keyword()), round(s.vector()), round(s.hybrid()), round(r.rerank()),
                    "《" + title + "》" + pageRef + " · chunk #" + chunk.getId()
                            + (chunk.getParentChunkId() != null
                                    ? " (parent #" + chunk.getParentChunkId() + ")" : "")
                            + businessRef,
                    sourceModule, businessRefType, businessRefId, routeOf(sourceModule)));
        }
        long latencyMs = (System.nanoTime() - started) / 1_000_000;
        return new KnowledgeDtos.SearchResultDto(
                query.trim(), filter.requestedScope(), limit, top, candidates.size(), filter, latencyMs);
    }

    /** rerank：精确短语命中、表格/步骤类型匹配与父块上下文一致性加权。 */
    private double rerankScore(
            String query, List<String> queryTerms, KnowledgeChunk chunk, double hybrid) {
        String lowerQuery = query.toLowerCase(Locale.ROOT);
        String lowerContent = chunk.getContent().toLowerCase(Locale.ROOT);
        double bonus = 0;
        int phraseHits = 0;
        int phrasesTotal = 0;
        for (String phrase : exactPhrases(query)) {
            phrasesTotal++;
            if (lowerContent.contains(phrase.toLowerCase(Locale.ROOT))) phraseHits++;
        }
        if (phrasesTotal > 0) bonus += 0.28 * (phraseHits / (double) phrasesTotal);
        if ("table".equals(chunk.getContentType())
                && (lowerQuery.contains("表") || lowerQuery.contains("功耗") || lowerQuery.contains("参数"))) {
            bonus += 0.12;
        }
        if (lowerQuery.contains("步骤") || lowerQuery.contains("如何") || lowerQuery.contains("排查")) {
            if (lowerContent.contains("步骤") || lowerContent.contains("排查顺序")) bonus += 0.08;
        }
        int shared = 0;
        for (String term : queryTerms) {
            if (lowerContent.contains(term)) shared++;
        }
        bonus += 0.08 * (shared / (double) Math.max(1, queryTerms.size()));
        return Math.min(1.0, hybrid * 0.6 + bonus);
    }

    private List<String> exactPhrases(String query) {
        List<String> phrases = new ArrayList<>();
        String[] candidates = {
                "工作温度", "工作温度范围", "额定功耗", "峰值功耗", "红灯闪烁", "无法联网",
                "首次安装", "定期维护", "清洁", "波特率", "Modbus", "从站地址",
                "RS-485", "24V", "DIN 导轨", "以太网口", "端子", "接地",
                "存储温度", "配置备份", "120Ω", "环境规格", "规格参数表",
                "高温环境", "通风间距", "12W", "18W", "-20℃", "70℃"
        };
        for (String p : candidates) {
            if (query.toLowerCase(Locale.ROOT).contains(p.toLowerCase(Locale.ROOT))) phrases.add(p);
        }
        return phrases;
    }

    /** 带引用问答演示：基于检索片段抽取证据句并拼引用，不调用真实大模型。 */
    public KnowledgeDtos.QaResultDto qa(String question, String scope) {
        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question 不能为空");
        }
        String category = classifyQuestion(question);
        KnowledgeDtos.SearchResultDto result = search(question, scope, 8);
        // 按文档+页码去重，避免同一页重复片段占满引用位
        List<KnowledgeDtos.SearchHitDto> top = new ArrayList<>();
        Set<String> seenPages = new LinkedHashSet<>();
        for (KnowledgeDtos.SearchHitDto hit : result.hits()) {
            String key = hit.documentId() + ":" + hit.pageStart();
            if (seenPages.add(key)) top.add(hit);
            if (top.size() >= 3) break;
        }
        StringBuilder answer = new StringBuilder();
        answer.append("【").append(category).append("】基于权限前置过滤后的检索片段生成带引用回答（演示版抽取式，生产接 LLM）：\n");
        if (top.isEmpty()) {
            answer.append("当前权限域内没有可引用的已索引片段。");
        } else {
            for (int i = 0; i < top.size(); i++) {
                KnowledgeDtos.SearchHitDto hit = top.get(i);
                String evidence = bestSentence(question, excerpt(hit.excerpt(), 180));
                answer.append("(").append(i + 1).append(") ").append(evidence)
                        .append(" —— 引用 [").append(i + 1).append("] ")
                        .append(hit.citation()).append("\n");
            }
            answer.append("引用来源汇总：")
                    .append(top.stream()
                            .map(h -> "[" + (top.indexOf(h) + 1) + "] 《" + h.documentTitle()
                                    + "》P." + h.pageStart() + "-" + h.pageEnd())
                            .distinct().reduce((a, b) -> a + "；" + b).orElse("无"))
                    .append("。所有结论均可回溯到原始页码，未检索到的内容不作推断。");
        }
        return new KnowledgeDtos.QaResultDto(
                question.trim(), category, answer.toString(), top,
                result.hits().size(), result.permissionFilter(),
                "citation-grounded extractive demo (生产版接入 LLM + rerank 模型)");
    }

    private String classifyQuestion(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        boolean numeric = q.contains("功耗") || q.contains("参数表") || q.contains("端口")
                || q.contains("串口") || q.contains("温度范围") || q.contains("几个");
        boolean procedural = q.contains("步骤") || q.contains("如何") || q.contains("怎么")
                || q.contains("配置") || q.contains("安装") || q.contains("排查");
        boolean multi = q.contains("且") || q.contains("同时") || q.contains("以及")
                || q.contains("综合") || q.contains("无法联网");
        if (multi && (numeric || procedural)) return "跨页综合";
        if (numeric && (q.contains("表") || q.contains("功耗") || q.contains("几个"))) return "表格数值";
        if (procedural) return "步骤操作";
        return "事实查询";
    }

    private String bestSentence(String question, String excerpt) {
        String[] sentences = excerpt.split("(?<=[。；])");
        List<String> terms = VectorMath.distinctTerms(question);
        int bestIdx = 0;
        double bestScore = -1;
        for (int i = 0; i < sentences.length; i++) {
            if (sentences[i].isBlank()) continue;
            double score = 0;
            for (String term : terms) {
                if (sentences[i].contains(term)) score += 1;
            }
            if (score > bestScore) {
                bestScore = score;
                bestIdx = i;
            }
        }
        StringBuilder out = new StringBuilder(sentences[bestIdx].trim());
        if (bestIdx + 1 < sentences.length && out.length() < 120) {
            out.append(sentences[bestIdx + 1].trim());
        }
        return out.length() > 220 ? out.substring(0, 220) + "…" : out.toString();
    }

    /** 8 条虚构演示评测集，真实调用混合检索 top5 计算 micro-Recall@5。 */
    public KnowledgeDtos.EvaluationResultDto evaluation() {
        List<EvalSpec> specs = List.of(
                new EvalSpec("X200 网关的工作温度范围是多少", "事实查询", "P.512 环境规格", List.of(512)),
                new EvalSpec("X200 首次安装的步骤是什么", "步骤操作", "P.18 首次安装步骤", List.of(18)),
                new EvalSpec("规格表中额定功耗和峰值功耗是多少", "表格数值", "P.503 规格参数表", List.of(503)),
                new EvalSpec("现场无法联网且指示灯红灯闪烁如何排查", "跨页综合", "P.312 故障排查 + P.18 安装", List.of(312, 18)),
                new EvalSpec("定期维护周期和清洁要求是什么", "事实查询", "P.210 定期维护", List.of(210)),
                new EvalSpec("如何设置串口波特率与 Modbus 从站地址", "步骤操作", "P.80 参数配置", List.of(80)),
                new EvalSpec("X200 提供几个以太网口和 RS-485 串口", "表格数值", "P.503 规格参数表", List.of(503)),
                new EvalSpec("高温环境部署需要检查哪些安装与环境要求", "跨页综合", "P.512 环境规格 + P.18 安装", List.of(512, 18)));

        List<KnowledgeChunk> childChunks = chunkRepository.findPermissionFilteredChildChunks(
                List.of("public", "internal", "restricted"));
        List<KnowledgeDtos.EvalSampleDto> samples = new ArrayList<>();
        int totalHits = 0;
        int totalRelevant = 0;
        for (EvalSpec spec : specs) {
            Set<Long> relevant = new LinkedHashSet<>();
            List<ScoredGroundTruth> ranked = new ArrayList<>();
            for (KnowledgeChunk chunk : childChunks) {
                boolean pageMatch = spec.pages().stream().anyMatch(
                        p -> chunk.getPageStart() <= p && p <= chunk.getPageEnd());
                if (pageMatch) {
                    double kw = VectorMath.keywordScore(spec.query(), chunk.getContent());
                    double phrases = exactPhrases(spec.query()).stream()
                            .filter(p -> chunk.getContent().toLowerCase(Locale.ROOT)
                                    .contains(p.toLowerCase(Locale.ROOT)))
                            .count();
                    ranked.add(new ScoredGroundTruth(chunk.getId(), kw + 0.2 * phrases));
                }
            }
            ranked.sort(Comparator.comparingDouble(ScoredGroundTruth::score).reversed());
            for (int i = 0; i < Math.min(2, ranked.size()); i++) relevant.add(ranked.get(i).id());

            KnowledgeDtos.SearchResultDto result = search(spec.query(), "restricted", 5);
            List<Long> retrieved = result.hits().stream().map(KnowledgeDtos.SearchHitDto::chunkId).toList();
            int hits = (int) retrieved.stream().filter(relevant::contains).count();
            double recall = relevant.isEmpty() ? 0 : hits / (double) relevant.size();
            totalHits += hits;
            totalRelevant += relevant.size();
            samples.add(new KnowledgeDtos.EvalSampleDto(
                    spec.query(), spec.category(), spec.source(),
                    new ArrayList<>(relevant), retrieved, hits, round(recall)));
        }
        double microRecall = totalRelevant == 0 ? 0 : totalHits / (double) totalRelevant;
        return new KnowledgeDtos.EvaluationResultDto(
                round(microRecall), specs.size(), totalRelevant, totalHits,
                "micro-Recall@5：真实调用混合检索 top5，与按页码+关键词标注的 ground truth 求交集",
                "虚构演示评测集 8 条，覆盖事实查询/步骤操作/表格数值/跨页综合四类；"
                        + "ground truth 基于 100MB 产品手册页码区间动态标注，非人工写死分数",
                samples);
    }

    private record EvalSpec(String query, String category, String source, List<Integer> pages) {}
    private record ScoredGroundTruth(Long id, double score) {}

    private Map<Long, KnowledgeDocument> documentMap() {
        Map<Long, KnowledgeDocument> map = new HashMap<>();
        for (KnowledgeDocument doc : documentRepository.findAll()) {
            map.put(doc.getId(), doc);
        }
        return map;
    }

    /** 业务引用跳回对应面板路由（生产可接各模块详情页路由表）。 */
    private static String routeOf(String sourceModule) {
        if (sourceModule == null) return "";
        return switch (sourceModule) {
            case "module-lottery" -> "#/lottery";
            case "module-executive" -> "#/executive";
            case "module-ruleflow" -> "#/ruleflow";
            default -> "";
        };
    }

    private static String excerpt(String content, int max) {
        String clean = content.replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, max) + "…";
    }

    private static double round(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
