package com.xiaole.workbench.knowledge.repository;

import com.xiaole.workbench.knowledge.entity.KnowledgeChunk;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface KnowledgeChunkRepository
        extends JpaRepository<KnowledgeChunk, Long>, JpaSpecificationExecutor<KnowledgeChunk> {

    long countByDocumentId(Long documentId);

    long countByChunkLevel(String chunkLevel);

    long countByDocumentIdAndChunkLevel(Long documentId, String chunkLevel);

    List<KnowledgeChunk> findByDocumentIdOrderByPageStartAscChunkIndexAsc(Long documentId);

    void deleteByDocumentId(Long documentId);

    /**
     * 权限前置过滤（pre-filter）：在打分/向量计算之前，先按文档 access_scope 与可检索状态（INDEXED/PUBLISHED）筛候选。
     * 被排除的文档不会进入检索排序，避免「先检索后过滤」造成的越权泄漏与召回污染。
     */
    @Query("""
            SELECT c FROM KnowledgeChunk c
            JOIN KnowledgeDocument d ON c.documentId = d.id
            WHERE d.accessScope IN :scopes AND d.status IN ('INDEXED', 'PUBLISHED')
            """)
    List<KnowledgeChunk> findPermissionFilteredChunks(@Param("scopes") Collection<String> scopes);

    /** 仅检索子块做打分（父块保上下文，通过 parentChunkId 回溯引用）。 */
    @Query("""
            SELECT c FROM KnowledgeChunk c
            JOIN KnowledgeDocument d ON c.documentId = d.id
            WHERE d.accessScope IN :scopes AND d.status IN ('INDEXED', 'PUBLISHED') AND c.chunkLevel = 'child'
            """)
    List<KnowledgeChunk> findPermissionFilteredChildChunks(@Param("scopes") Collection<String> scopes);
}
