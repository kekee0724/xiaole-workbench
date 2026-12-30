package com.xiaole.workbench.vector.repository;

import com.xiaole.workbench.vector.entity.VectorTerm;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VectorTermRepository extends JpaRepository<VectorTerm, String> {
    List<VectorTerm> findByTermIn(Collection<String> terms);

    List<VectorTerm> findTop300ByOrderByDfDescTermAsc();
}
