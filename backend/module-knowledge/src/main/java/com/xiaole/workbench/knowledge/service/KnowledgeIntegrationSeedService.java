package com.xiaole.workbench.knowledge.service;

import com.xiaole.workbench.knowledge.dto.KnowledgeDtos;
import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import com.xiaole.workbench.knowledge.repository.KnowledgeDocumentRepository;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskActionRequest;
import com.xiaole.workbench.ruleflow.repository.IntegrationEventRepository;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import jakarta.annotation.PostConstruct;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 知识库发布审批联动演示记录（幂等）：
 * 一条业务文档走完发布（PUBLISHED），一条被驳回（REJECTED，含原因），并预置一条敏感文档检索拦截日志。
 * 依赖 KnowledgeSeedService 与 RuleflowSeedService，保证规则/流程定义与业务文档已就绪。
 */
@Service
public class KnowledgeIntegrationSeedService {

    private final KnowledgeSeedService knowledgeSeedService;
    private final KnowledgeDocumentRepository documentRepository;
    private final KnowledgeIntegrationService integrationService;
    private final WorkflowService workflowService;
    private final RuleEngineService ruleEngineService;
    private final IntegrationEventRepository eventRepository;

    public KnowledgeIntegrationSeedService(
            KnowledgeSeedService knowledgeSeedService,
            KnowledgeDocumentRepository documentRepository,
            KnowledgeIntegrationService integrationService,
            WorkflowService workflowService,
            RuleEngineService ruleEngineService,
            IntegrationEventRepository eventRepository) {
        this.knowledgeSeedService = knowledgeSeedService;
        this.documentRepository = documentRepository;
        this.integrationService = integrationService;
        this.workflowService = workflowService;
        this.ruleEngineService = ruleEngineService;
        this.eventRepository = eventRepository;
    }

    @PostConstruct
    public void initialize() {
        if (eventRepository.findByEventTypeOrderByIdDesc("knowledge_publish").size() >= 2) {
            return;
        }
        seedDemo();
    }

    public synchronized Map<String, Object> seedDemo() {
        if (eventRepository.findByEventTypeOrderByIdDesc("knowledge_publish").size() >= 2) {
            return Map.of("seeded", false, "idempotent", true);
        }
        KnowledgeDocument lotteryGuide = requireByTitle("抽奖规则说明与领奖流程");
        KnowledgeDocument employeeHandbook = requireByTitle("员工手册与任务规范");

        // 样例 1：走完发布 → 回调置 PUBLISHED
        var published = integrationService.submitForReview(lotteryGuide.getId());
        approvePending((Long) published.get("instanceId"), "demo-reviewer-01",
                "规则来源清晰，同意发布", "seed-kb-publish-ok");

        // 样例 2：审核驳回 → 回调置 REJECTED 并记录原因
        var rejected = integrationService.submitForReview(employeeHandbook.getId());
        rejectPending((Long) rejected.get("instanceId"), "demo-reviewer-01",
                "内部手册需补充版本说明，退回修改", "seed-kb-publish-reject");

        // 预置一条 public 检索敏感文档的拦截日志（演示规则命中逐项解释）
        ruleEngineService.evaluate("knowledge_sensitive_access", "knowledge_retrieval",
                "document:" + requireByTitle("受限薪酬测算表（敏感文档）").getId(),
                Map.of("requestedScope", "public", "documentAccessScope", "restricted"));

        return Map.of("seeded", true, "publishedDocumentId", lotteryGuide.getId(),
                "rejectedDocumentId", employeeHandbook.getId());
    }

    private void approvePending(Long instanceId, String actor, String comment, String key) {
        var pending = workflowService.listTasks("PENDING", null).stream()
                .filter(t -> t.instanceId().equals(instanceId)).findFirst().orElseThrow();
        workflowService.approve(pending.id(), new TaskActionRequest(actor, comment, key, null, null));
    }

    private void rejectPending(Long instanceId, String actor, String comment, String key) {
        var pending = workflowService.listTasks("PENDING", null).stream()
                .filter(t -> t.instanceId().equals(instanceId)).findFirst().orElseThrow();
        workflowService.reject(pending.id(), new TaskActionRequest(actor, comment, key, null, null));
    }

    private KnowledgeDocument requireByTitle(String title) {
        return documentRepository.findAll().stream()
                .filter(d -> d.getTitle().equals(title)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("演示文档不存在: " + title));
    }
}
