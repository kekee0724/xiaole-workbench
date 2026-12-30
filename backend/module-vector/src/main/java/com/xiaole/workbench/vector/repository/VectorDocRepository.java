package com.xiaole.workbench.vector.repository;

import com.xiaole.workbench.vector.entity.VectorDoc;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VectorDocRepository extends JpaRepository<VectorDoc, Long> {
    Optional<VectorDoc> findByHash(String hash);

    List<VectorDoc> findAllByOrderByTsDescIdDesc();
}
