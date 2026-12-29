package com.xiaole.workbench.knowledge.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

/**
 * 知识库文档登记记录，对应表 knowledge_documents。
 * file_hash 唯一约束实现文件级幂等；access_scope 用于检索前权限过滤（pre-filter）。
 */
@Entity
@Table(name = "knowledge_documents")
public class KnowledgeDocument extends BaseEntity {

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "doc_type", nullable = false, length = 20)
    private String docType = "pdf";

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "page_count", nullable = false)
    private int pageCount;

    @Column(name = "file_hash", nullable = false, length = 64, unique = true)
    private String fileHash;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    @Column(name = "parent_chunk_count", nullable = false)
    private int parentChunkCount;

    @Column(name = "child_chunk_count", nullable = false)
    private int childChunkCount;

    @Column(name = "ingestion_duration_ms", nullable = false)
    private long ingestionDurationMs;

    @Column(name = "access_scope", nullable = false, length = 32)
    private String accessScope = "public";

    @Column(name = "text_layer_coverage", nullable = false)
    private double textLayerCoverage;

    @Column(name = "garbled_rate", nullable = false)
    private double garbledRate;

    @Column(name = "ocr_triggered", nullable = false)
    private boolean ocrTriggered;

    @Column(name = "ocr_pages", nullable = false)
    private int ocrPages;

    @Column(name = "duplicate_of_id")
    private Long duplicateOfId;

    @Column(name = "duplicate_rejection_note", nullable = false, length = 300)
    private String duplicateRejectionNote = "";

    /** 业务化来源与引用关联（与规则流程/业务面板联动的最小字段改动）。 */
    @Column(name = "source_module", nullable = false, length = 40)
    private String sourceModule = "";

    @Column(name = "business_ref_type", nullable = false, length = 40)
    private String businessRefType = "";

    @Column(name = "business_ref_id")
    private Long businessRefId;

    @Column(name = "review_note", nullable = false, length = 500)
    private String reviewNote = "";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDocType() { return docType; }
    public void setDocType(String docType) { this.docType = docType; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public long getFileSizeBytes() { return fileSizeBytes; }
    public void setFileSizeBytes(long fileSizeBytes) { this.fileSizeBytes = fileSizeBytes; }

    public int getPageCount() { return pageCount; }
    public void setPageCount(int pageCount) { this.pageCount = pageCount; }

    public String getFileHash() { return fileHash; }
    public void setFileHash(String fileHash) { this.fileHash = fileHash; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getChunkCount() { return chunkCount; }
    public void setChunkCount(int chunkCount) { this.chunkCount = chunkCount; }

    public int getParentChunkCount() { return parentChunkCount; }
    public void setParentChunkCount(int parentChunkCount) { this.parentChunkCount = parentChunkCount; }

    public int getChildChunkCount() { return childChunkCount; }
    public void setChildChunkCount(int childChunkCount) { this.childChunkCount = childChunkCount; }

    public long getIngestionDurationMs() { return ingestionDurationMs; }
    public void setIngestionDurationMs(long ingestionDurationMs) { this.ingestionDurationMs = ingestionDurationMs; }

    public String getAccessScope() { return accessScope; }
    public void setAccessScope(String accessScope) { this.accessScope = accessScope; }

    public double getTextLayerCoverage() { return textLayerCoverage; }
    public void setTextLayerCoverage(double textLayerCoverage) { this.textLayerCoverage = textLayerCoverage; }

    public double getGarbledRate() { return garbledRate; }
    public void setGarbledRate(double garbledRate) { this.garbledRate = garbledRate; }

    public boolean isOcrTriggered() { return ocrTriggered; }
    public void setOcrTriggered(boolean ocrTriggered) { this.ocrTriggered = ocrTriggered; }

    public int getOcrPages() { return ocrPages; }
    public void setOcrPages(int ocrPages) { this.ocrPages = ocrPages; }

    public Long getDuplicateOfId() { return duplicateOfId; }
    public void setDuplicateOfId(Long duplicateOfId) { this.duplicateOfId = duplicateOfId; }

    public String getDuplicateRejectionNote() { return duplicateRejectionNote; }
    public void setDuplicateRejectionNote(String duplicateRejectionNote) { this.duplicateRejectionNote = duplicateRejectionNote; }

    public String getSourceModule() { return sourceModule; }
    public void setSourceModule(String sourceModule) { this.sourceModule = sourceModule; }
    public String getBusinessRefType() { return businessRefType; }
    public void setBusinessRefType(String businessRefType) { this.businessRefType = businessRefType; }
    public Long getBusinessRefId() { return businessRefId; }
    public void setBusinessRefId(Long businessRefId) { this.businessRefId = businessRefId; }
    public String getReviewNote() { return reviewNote; }
    public void setReviewNote(String reviewNote) { this.reviewNote = reviewNote; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
