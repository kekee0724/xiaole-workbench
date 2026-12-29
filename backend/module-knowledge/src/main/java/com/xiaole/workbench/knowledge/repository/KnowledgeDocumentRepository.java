package com.xiaole.workbench.knowledge.repository;

import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface KnowledgeDocumentRepository
        extends JpaRepository<KnowledgeDocument, Long>, JpaSpecificationExecutor<KnowledgeDocument> {

    Optional<KnowledgeDocument> findByFileHash(String fileHash);

    List<KnowledgeDocument> findAllByOrderByIdAsc();

    List<KnowledgeDocument> findByStatus(String status);

    List<KnowledgeDocument> findByAccessScopeInAndStatus(Collection<String> scopes, String status);
}
