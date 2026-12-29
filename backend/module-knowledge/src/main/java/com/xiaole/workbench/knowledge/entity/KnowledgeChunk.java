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
 * 父子分块记录，对应表 knowledge_chunks。
 * parent_chunk_id + chunk_level 表达父子关系：父块保上下文，子块做检索；
 * (document_id, content_hash) 唯一约束实现 chunk 级幂等，防止重复入库。
 */
@Entity
@Table(name = "knowledge_chunks")
public class KnowledgeChunk extends BaseEntity {

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "parent_chunk_id")
    private Long parentChunkId;

    @Column(name = "chunk_level", nullable = false, length = 16)
    private String chunkLevel = "child";

    @Column(name = "chunk_index", nullable = false)
    private int chunkIndex;

    @Column(name = "page_start", nullable = false)
    private int pageStart;

    @Column(name = "page_end", nullable = false)
    private int pageEnd;

    @Column(name = "token_count", nullable = false)
    private int tokenCount;

    @Column(name = "chunk_strategy", nullable = false, length = 80)
    private String chunkStrategy;

    @Column(name = "content_type", nullable = false, length = 16)
    private String contentType = "text";

    @Column(name = "content", nullable = false, length = 6000)
    private String content;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    /** 演示版以 JSON 数组存于 MySQL JSON 列；生产版换 pgvector vector 列。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "embedding_json", nullable = false, columnDefinition = "JSON")
    private String embeddingJson;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getDocumentId() { return documentId; }
    public void setDocumentId(Long documentId) { this.documentId = documentId; }

    public Long getParentChunkId() { return parentChunkId; }
    public void setParentChunkId(Long parentChunkId) { this.parentChunkId = parentChunkId; }

    public String getChunkLevel() { return chunkLevel; }
    public void setChunkLevel(String chunkLevel) { this.chunkLevel = chunkLevel; }

    public int getChunkIndex() { return chunkIndex; }
    public void setChunkIndex(int chunkIndex) { this.chunkIndex = chunkIndex; }

    public int getPageStart() { return pageStart; }
    public void setPageStart(int pageStart) { this.pageStart = pageStart; }

    public int getPageEnd() { return pageEnd; }
    public void setPageEnd(int pageEnd) { this.pageEnd = pageEnd; }

    public int getTokenCount() { return tokenCount; }
    public void setTokenCount(int tokenCount) { this.tokenCount = tokenCount; }

    public String getChunkStrategy() { return chunkStrategy; }
    public void setChunkStrategy(String chunkStrategy) { this.chunkStrategy = chunkStrategy; }

    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }

    public String getEmbeddingJson() { return embeddingJson; }
    public void setEmbeddingJson(String embeddingJson) { this.embeddingJson = embeddingJson; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
