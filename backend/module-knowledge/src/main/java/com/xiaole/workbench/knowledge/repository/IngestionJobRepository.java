package com.xiaole.workbench.knowledge.repository;

import com.xiaole.workbench.knowledge.entity.IngestionJob;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface IngestionJobRepository
        extends JpaRepository<IngestionJob, Long>, JpaSpecificationExecutor<IngestionJob> {

    List<IngestionJob> findByDocumentIdOrderByIdDesc(Long documentId);

    List<IngestionJob> findAllByOrderByIdDesc();
}
