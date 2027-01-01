package com.xiaole.workbench.agent.repository;

import com.xiaole.workbench.agent.entity.AgentRun;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentRunRepository extends JpaRepository<AgentRun, Long> {

    List<AgentRun> findAllByOrderByIdDesc(Pageable pageable);

    List<AgentRun> findAllByOrderByIdAsc();

    long countByMode(String mode);
}
