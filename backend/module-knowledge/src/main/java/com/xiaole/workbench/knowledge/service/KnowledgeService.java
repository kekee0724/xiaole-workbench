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
import jakarta.annotation.PostConstruct;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/** 知识库查询聚合层：文档/任务/chunk 列表与详情、总览、流水线参数。 */
@Service
public class KnowledgeService {

    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeChunkRepository chunkRepository;
    private final IngestionJobRepository jobRepository;
    private final KnowledgeSeedService seedService;
    private final KnowledgeRetrievalService retrievalService;
    private final KnowledgeMapper mapper;
    private volatile Double cachedRecallAt5;

    public KnowledgeService(
            KnowledgeDocumentRepository documentRepository,
            KnowledgeChunkRepository chunkRepository,
            IngestionJobRepository jobRepository,
            KnowledgeSeedService seedService,
            KnowledgeRetrievalService retrievalService,
            KnowledgeMapper mapper) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.jobRepository = jobRepository;
        this.seedService = seedService;
        this.retrievalService = retrievalService;
        this.mapper = mapper;
    }

    @PostConstruct
    public void warmCache() {
        VectorMathWarmup.warm(chunkRepository);
    }

    private Map<Long, String> titleMap() {
        Map<Long, String> map = new HashMap<>();
        for (KnowledgeDocument d : documentRepository.findAll()) {
            map.put(d.getId(), d.getTitle());
        }
        return map;
    }

    public KnowledgeDtos.DocumentListResult listDocuments(String status, String scope) {
        Specification<KnowledgeDocument> spec = (root, q, cb) -> cb.conjunction();
        if (status != null && !status.isBlank()) spec = spec.and((root, q, cb) -> cb.equal(root.get("status"), status.trim()));
        if (scope != null && !scope.isBlank()) spec = spec.and((root, q, cb) -> cb.equal(root.get("accessScope"), scope.trim()));
        List<KnowledgeDtos.DocumentDto> items = documentRepository.findAll(spec).stream()
                .sorted(Comparator.comparingLong(KnowledgeDocument::getId))
                .map(mapper::toDto).toList();
        return new KnowledgeDtos.DocumentListResult(items, items.size());
    }

    public KnowledgeDtos.DocumentDetailResult documentDetail(long id) {
        KnowledgeDocument doc = documentRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("文档不存在"));
        List<IngestionJob> jobs = jobRepository.findByDocumentIdOrderByIdDesc(id);
        List<KnowledgeDtos.JobDto> jobDtos = jobs.stream()
                .map(j -> mapper.toDto(j, doc.getTitle())).toList();
        List<KnowledgeDtos.JobDto> rejections = jobDtos.stream()
                .filter(j -> j.errorMessage() != null && j.errorMessage().contains("DUPLICATE_FILE_REJECTED"))
                .toList();
        List<KnowledgeDtos.ChunkDto> sampleChunks = chunkRepository
                .findByDocumentIdOrderByPageStartAscChunkIndexAsc(id).stream()
                .limit(12).map(c -> mapper.toDto(c, doc.getTitle())).toList();
        return new KnowledgeDtos.DocumentDetailResult(
                mapper.toDto(doc), jobDtos, rejections, sampleChunks);
    }

    public KnowledgeDtos.JobListResult listJobs(Long documentId, String stage) {
        Specification<IngestionJob> spec = (root, q, cb) -> cb.conjunction();
        if (documentId != null) spec = spec.and((root, q, cb) -> cb.equal(root.get("documentId"), documentId));
        if (stage != null && !stage.isBlank()) spec = spec.and((root, q, cb) -> cb.equal(root.get("stage"), stage.trim()));
        Map<Long, String> titles = titleMap();
        List<KnowledgeDtos.JobDto> items = jobRepository.findAll(spec).stream()
                .sorted(Comparator.comparingLong(IngestionJob::getId).reversed())
                .map(j -> mapper.toDto(j, titles.getOrDefault(j.getDocumentId(), "")))
                .toList();
        return new KnowledgeDtos.JobListResult(items, items.size());
    }

    public KnowledgeDtos.ChunkListResult listChunks(Long documentId, String level, Integer page, int limit) {
        Specification<KnowledgeChunk> spec = (root, q, cb) -> cb.conjunction();
        if (documentId != null) spec = spec.and((root, q, cb) -> cb.equal(root.get("documentId"), documentId));
        if (level != null && !level.isBlank()) spec = spec.and((root, q, cb) -> cb.equal(root.get("chunkLevel"), level.trim()));
        if (page != null) spec = spec.and((root, q, cb) ->
                cb.and(cb.lessThanOrEqualTo(root.get("pageStart"), page),
                        cb.greaterThanOrEqualTo(root.get("pageEnd"), page)));
        List<KnowledgeChunk> all = chunkRepository.findAll(spec).stream()
                .sorted(Comparator.comparingLong(KnowledgeChunk::getId))
                .toList();
        Map<Long, String> titles = titleMap();
        int max = Math.max(1, Math.min(100, limit));
        List<KnowledgeDtos.ChunkDto> items = all.stream().limit(max)
                .map(c -> mapper.toDto(c, titles.getOrDefault(c.getDocumentId(), "")))
                .toList();
        long parents = all.stream().filter(c -> "parent".equals(c.getChunkLevel())).count();
        long children = all.stream().filter(c -> "child".equals(c.getChunkLevel())).count();
        return new KnowledgeDtos.ChunkListResult(items, all.size(), parents, children);
    }

    public KnowledgeDtos.OverviewResult overview() {
        List<KnowledgeDocument> docs = documentRepository.findAll();
        KnowledgeDocument flagship = docs.stream()
                .filter(d -> d.getFileSizeBytes() >= 100L * 1024 * 1024)
                .findFirst().orElse(docs.isEmpty() ? null : docs.get(0));
        List<KnowledgeDtos.JobDto> jobs = listJobs(null, null).items();
        long duplicateRejections = jobs.stream()
                .filter(j -> j.errorMessage() != null && j.errorMessage().contains("DUPLICATE_FILE_REJECTED"))
                .count();
        if (cachedRecallAt5 == null) {
            cachedRecallAt5 = retrievalService.evaluation().recallAt5();
        }
        return new KnowledgeDtos.OverviewResult(
                docs.size(),
                docs.stream().filter(d -> "INDEXED".equals(d.getStatus())).count(),
                chunkRepository.count(),
                chunkRepository.countByChunkLevel("parent"),
                chunkRepository.countByChunkLevel("child"),
                jobRepository.count(),
                jobs.stream().filter(j -> "FAILED".equals(j.stage())).count(),
                duplicateRejections,
                cachedRecallAt5,
                flagship == null ? null : mapper.toDto(flagship),
                jobs,
                retrievalService.permissionFilter("public"));
    }

    public KnowledgeDtos.PipelineConfigDto pipelineConfig() {
        return new KnowledgeDtos.PipelineConfigDto(
                LargePdfPipeline.MAX_PAGE_BUFFER_BYTES,
                LargePdfPipeline.TEXT_LAYER_COVERAGE_THRESHOLD,
                LargePdfPipeline.GARBLED_RATE_THRESHOLD,
                LargePdfPipeline.CHILD_TOKEN_MIN,
                LargePdfPipeline.CHILD_TOKEN_MAX,
                LargePdfPipeline.OVERLAP_RATIO,
                LargePdfPipeline.PARENT_TOKEN_TARGET,
                LargePdfPipeline.EMBEDDING_BATCH_SIZE,
                LargePdfPipeline.EMBEDDING_RATE_LIMIT_PER_MIN,
                LargePdfPipeline.CHUNK_STRATEGY,
                "MySQL 8 JSON 列 + 24 维确定性向量 + 应用层余弦（演示上限约 1 万 chunk / 100ms 级延迟）",
                "pgvector（与业务库同库、事务一致、HNSW 索引，生产优先）",
                "Milvus（千万级以上 chunk 的独立向量集群备选）",
                "检索前按 access_scope 在数据库层 pre-filter");
    }

    /** 供外部显式刷新评测缓存。 */
    public void clearEvaluationCache() {
        cachedRecallAt5 = null;
    }

    private static final class VectorMathWarmup {
        static void warm(KnowledgeChunkRepository repo) {
            // 启动时预热向量缓存，避免首次检索解析 3500 条 JSON
            com.xiaole.workbench.knowledge.support.VectorMath.clearCache();
            repo.findAll().forEach(c ->
                    com.xiaole.workbench.knowledge.support.VectorMath.cacheEmbedding(c.getId(), c.getEmbeddingJson()));
        }
    }
}
