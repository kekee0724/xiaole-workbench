package com.xiaole.workbench.ruleflow.repository;

import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationEventRepository extends JpaRepository<IntegrationEvent, Long> {
    List<IntegrationEvent> findAllByOrderByIdDesc();
    List<IntegrationEvent> findByEventTypeOrderByIdDesc(String eventType);
    List<IntegrationEvent> findByBusinessTypeAndBusinessIdOrderByIdDesc(String businessType, String businessId);
}
