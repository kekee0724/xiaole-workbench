package com.xiaole.workbench.knowledge.dto;

import java.time.LocalDateTime;
import java.util.List;

/** 知识库 RAG 模块 REST DTO，统一由 common.ApiResponse 包裹。 */
public final class KnowledgeDtos {

    private KnowledgeDtos() {}

    public record DocumentDto(
            Long id, String title, String docType, String fileName, long fileSizeBytes,
            int pageCount, String fileHash, String status, int chunkCount,
            int parentChunkCount, int childChunkCount, long ingestionDurationMs,
            String accessScope, double textLayerCoverage, double garbledRate,
            boolean ocrTriggered, int ocrPages, Long duplicateOfId,
            String duplicateRejectionNote, String sourceModule, String businessRefType,
            Long businessRefId, String reviewNote, LocalDateTime createdAt, LocalDateTime updatedAt) {}

    public record StageTraceEntry(
            String stage, int progressPercent, int processedPages, String note, String at) {}

    public record JobDto(
            Long id, Long documentId, String documentTitle, String stage,
            int progressPercent, int attemptNo, int totalPages, int processedPages,
            int ocrPages, int batchSize, int rateLimitPerMin, String errorMessage,
            List<StageTraceEntry> stageTrace, LocalDateTime startedAt,
            LocalDateTime finishedAt, long durationMs, LocalDateTime createdAt) {}

    public record ChunkDto(
            Long id, Long documentId, String documentTitle, Long parentChunkId,
            String chunkLevel, int chunkIndex, int pageStart, int pageEnd,
            int tokenCount, String chunkStrategy, String contentType,
            String content, String contentHash, int embeddingDimensions,
            LocalDateTime createdAt) {}

    public record SearchHitDto(
            Long chunkId, Long documentId, String documentTitle, Long parentChunkId,
            String chunkLevel, int pageStart, int pageEnd, int tokenCount,
            String contentType, String excerpt, double keywordScore,
            double vectorScore, double hybridScore, double rerankScore,
            String citation, String sourceModule, String businessRefType,
            Long businessRefId, String targetModuleRoute) {}

    public record PermissionFilterDto(
            String requestedScope, List<String> allowedScopes,
            int indexedDocumentsAllowed, int indexedDocumentsExcluded,
            String strategy, String note, int ruleInterceptedDocuments,
            String ruleInterceptSummary) {}

    public record SearchResultDto(
            String query, String scope, int topK, List<SearchHitDto> hits,
            int totalCandidates, PermissionFilterDto permissionFilter, long latencyMs) {}

    public record QaResultDto(
            String question, String category, String answer,
            List<SearchHitDto> citations, int retrievalCount,
            PermissionFilterDto permissionFilter, String generationMode) {}

    public record EvalSampleDto(
            String query, String category, String expectedSource,
            List<Long> expectedChunkIds, List<Long> retrievedChunkIds,
            int hitsAt5, double recallAt5) {}

    public record EvaluationResultDto(
            double recallAt5, int evaluatedQueries, int totalRelevantChunks,
            int hitsAt5, String method, String datasetNote, List<EvalSampleDto> samples) {}

    public record DocumentListResult(List<DocumentDto> items, int total) {}

    public record JobListResult(List<JobDto> items, int total) {}

    public record ChunkListResult(
            List<ChunkDto> items, int total, long parentCount, long childCount) {}

    public record DocumentDetailResult(
            DocumentDto document, List<JobDto> jobs,
            List<JobDto> duplicateRejections, List<ChunkDto> sampleChunks) {}

    public record SeedResult(
            boolean seeded, boolean idempotent, int insertedDocuments,
            int insertedChunks, int insertedJobs, long totalDocuments,
            long totalChunks, long totalJobs) {}

    public record OverviewResult(
            long documentCount, long indexedDocumentCount, long chunkCount,
            long parentChunkCount, long childChunkCount, long jobCount,
            long failedJobCount, long duplicateRejectionCount,
            double recallAt5, DocumentDto flagshipDocument,
            List<JobDto> jobs, PermissionFilterDto defaultPermissionFilter) {}

    public record PipelineConfigDto(
            int maxPageBufferBytes, double textLayerCoverageThreshold,
            double garbledRateThreshold, int childTokenMin, int childTokenMax,
            double overlapRatio, int parentTokenTarget, int embeddingBatchSize,
            int embeddingRateLimitPerMin, String chunkStrategy,
            String vectorStoreDemo, String vectorStoreProduction,
            String vectorStoreScaleOut, String preFilterStrategy) {}

    /** 文档登记请求：file_hash 缺省时按 content 或文件名+大小计算 SHA-256。 */
    public record RegisterRequest(
            String title, String docType, String fileName, long fileSizeBytes,
            int pageCount, String fileHash, String content, String accessScope) {}

    public record RegisterResult(
            DocumentDto document, JobDto job, boolean deduplicated, String message) {}

    public record RetryResult(JobDto job, String message) {}
}
