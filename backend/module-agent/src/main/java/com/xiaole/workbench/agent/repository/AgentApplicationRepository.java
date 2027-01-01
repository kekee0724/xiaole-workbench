package com.xiaole.workbench.agent.repository;

import com.xiaole.workbench.agent.entity.AgentApplication;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentApplicationRepository extends JpaRepository<AgentApplication, Long> {

    List<AgentApplication> findAllByOrderByIdAsc();

    Optional<AgentApplication> findByCompany(String company);

    boolean existsByCompany(String company);
}
