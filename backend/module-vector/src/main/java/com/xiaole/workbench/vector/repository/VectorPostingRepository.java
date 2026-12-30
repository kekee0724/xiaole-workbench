package com.xiaole.workbench.vector.repository;

import com.xiaole.workbench.vector.entity.VectorPosting;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VectorPostingRepository extends JpaRepository<VectorPosting, Long> {
    List<VectorPosting> findByTermIn(Collection<String> terms);
}
