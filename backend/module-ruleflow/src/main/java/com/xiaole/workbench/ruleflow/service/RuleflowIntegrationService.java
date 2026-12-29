package com.xiaole.workbench.ruleflow.service;

import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.EventDto;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.repository.IntegrationEventRepository;
import com.xiaole.workbench.ruleflow.support.JsonSupport;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 跨模块集成事件记录与查询：规则触发流程、流程回调业务状态的统一留痕入口。 */
@Service
public class RuleflowIntegrationService {

    private final IntegrationEventRepository eventRepository;

    public RuleflowIntegrationService(IntegrationEventRepository eventRepository) {
        this.eventRepository = eventRepository;
    }

    @Transactional
    public IntegrationEvent record(
            String eventType, String sourceModule, String businessType,
            String businessId, Map<String, Object> payload, String status, String resultNote) {
        IntegrationEvent event = new IntegrationEvent();
        event.setEventType(eventType);
        event.setSourceModule(sourceModule);
        event.setBusinessType(businessType);
        event.setBusinessId(businessId == null ? "" : businessId);
        event.setPayloadJson(JsonSupport.write(payload == null ? Map.of() : payload));
        event.setStatus(status == null ? "PENDING" : status);
        event.setResultNote(resultNote == null ? "" : resultNote);
        return eventRepository.save(event);
    }

    public List<EventDto> listEvents(String eventType, String businessType, String businessId, int limit) {
        int cap = Math.max(1, Math.min(200, limit));
        List<IntegrationEvent> events;
        if (eventType != null && !eventType.isBlank()) {
            events = eventRepository.findByEventTypeOrderByIdDesc(eventType.trim());
        } else if (businessType != null && !businessType.isBlank()
                && businessId != null && !businessId.isBlank()) {
            events = eventRepository.findByBusinessTypeAndBusinessIdOrderByIdDesc(
                    businessType.trim(), businessId.trim());
        } else {
            events = eventRepository.findAllByOrderByIdDesc();
        }
        return events.stream().limit(cap).map(this::toDto).toList();
    }

    public IntegrationEvent latestPending(String businessType, String businessId, String eventType) {
        return eventRepository.findByBusinessTypeAndBusinessIdOrderByIdDesc(businessType, businessId)
                .stream()
                .filter(e -> "PENDING".equals(e.getStatus()) && e.getEventType().equals(eventType))
                .findFirst().orElse(null);
    }

    @Transactional
    public void updateStatus(IntegrationEvent event, String status, String note) {
        event.setStatus(status);
        event.setResultNote(note == null ? "" : note);
        eventRepository.save(event);
    }

    public EventDto toDto(IntegrationEvent event) {
        return new EventDto(event.getId(), event.getEventType(), event.getSourceModule(),
                event.getBusinessType(), event.getBusinessId(), JsonSupport.map(event.getPayloadJson()),
                event.getStatus(), event.getResultNote(), event.getCreatedAt());
    }
}
