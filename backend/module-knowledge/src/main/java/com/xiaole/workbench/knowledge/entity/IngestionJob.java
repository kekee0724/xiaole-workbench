package com.xiaole.workbench.knowledge.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 异步入库任务，对应表 ingestion_jobs。
 * 状态机：PENDING → PARSING → CHUNKING → EMBEDDING → INDEXED，异常转 FAILED（支持断点续跑重试）。
 */
@Entity
@Table(name = "ingestion_jobs")
public class IngestionJob extends BaseEntity {

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "stage", nullable = false, length = 20)
    private String stage = "PENDING";

    @Column(name = "progress_percent", nullable = false)
    private int progressPercent;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo = 1;

    @Column(name = "total_pages", nullable = false)
    private int totalPages;

    @Column(name = "processed_pages", nullable = false)
    private int processedPages;

    @Column(name = "ocr_pages", nullable = false)
    private int ocrPages;

    @Column(name = "batch_size", nullable = false)
    private int batchSize = 32;

    @Column(name = "rate_limit_per_min", nullable = false)
    private int rateLimitPerMin = 60;

    @Column(name = "error_message", nullable = false, length = 500)
    private String errorMessage = "";

    /** JSON 数组，逐阶段记录 stage / progress / processedPages / note / at。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "stage_trace", nullable = false, columnDefinition = "JSON")
    private String stageTrace = "[]";

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getDocumentId() { return documentId; }
    public void setDocumentId(Long documentId) { this.documentId = documentId; }

    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }

    public int getProgressPercent() { return progressPercent; }
    public void setProgressPercent(int progressPercent) { this.progressPercent = progressPercent; }

    public int getAttemptNo() { return attemptNo; }
    public void setAttemptNo(int attemptNo) { this.attemptNo = attemptNo; }

    public int getTotalPages() { return totalPages; }
    public void setTotalPages(int totalPages) { this.totalPages = totalPages; }

    public int getProcessedPages() { return processedPages; }
    public void setProcessedPages(int processedPages) { this.processedPages = processedPages; }

    public int getOcrPages() { return ocrPages; }
    public void setOcrPages(int ocrPages) { this.ocrPages = ocrPages; }

    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int batchSize) { this.batchSize = batchSize; }

    public int getRateLimitPerMin() { return rateLimitPerMin; }
    public void setRateLimitPerMin(int rateLimitPerMin) { this.rateLimitPerMin = rateLimitPerMin; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public String getStageTrace() { return stageTrace; }
    public void setStageTrace(String stageTrace) { this.stageTrace = stageTrace; }

    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }

    public LocalDateTime getFinishedAt() { return finishedAt; }
    public void setFinishedAt(LocalDateTime finishedAt) { this.finishedAt = finishedAt; }

    public long getDurationMs() { return durationMs; }
    public void setDurationMs(long durationMs) { this.durationMs = durationMs; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
