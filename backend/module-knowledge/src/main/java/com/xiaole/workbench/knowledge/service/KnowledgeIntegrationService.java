package com.xiaole.workbench.knowledge.service;

import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import com.xiaole.workbench.knowledge.repository.KnowledgeDocumentRepository;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.DecisionSummary;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.StartInstanceRequest;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.RuleflowIntegrationService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 知识库 ↔ 规则流程引擎联动：
 * 文档解析完成（INDEXED）后，规则门控判定 → 发起发布审批流 → 终态回调更新文档状态（PUBLISHED/REJECTED）。
 * 同进程 Service 调用；生产环境改为发送 IntegrationEvent 到消息队列即可解耦。
 */
@Service
public class KnowledgeIntegrationService {

    private final KnowledgeDocumentRepository documentRepository;
    private final RuleEngineService ruleEngineService;
    private final WorkflowService workflowService;
    private final RuleflowIntegrationService integrationService;

    public KnowledgeIntegrationService(
            KnowledgeDocumentRepository documentRepository,
            RuleEngineService ruleEngineService,
            WorkflowService workflowService,
            RuleflowIntegrationService integrationService) {
        this.documentRepository = documentRepository;
        this.ruleEngineService = ruleEngineService;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
    }

    @Transactional
    public Map<String, Object> submitForReview(long documentId) {
        KnowledgeDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("文档不存在: " + documentId));
        if (!"INDEXED".equals(doc.getStatus())) {
            throw new IllegalArgumentException("仅 INDEXED 文档可发起发布审批，当前状态: " + doc.getStatus());
        }
        // 规则门控：例如 restricted 文档不得直接发布至 public
        DecisionSummary decision = ruleEngineService.evaluateForIntegration(
                "knowledge_publish_gate", "knowledge_document", String.valueOf(documentId),
                Map.of("accessScope", doc.getAccessScope(), "targetScope", "public"));
        if (decision.intercepted()) {
            throw new IllegalArgumentException("规则拦截发布：" + decision.interceptReason());
        }
        IntegrationEvent event = integrationService.record(
                "knowledge_publish", "module-knowledge", "knowledge_document",
                String.valueOf(documentId),
                Map.of("documentId", documentId, "title", doc.getTitle(),
                        "accessScope", doc.getAccessScope(), "sourceModule", doc.getSourceModule()),
                "PENDING", "已发起发布审批");
        var instance = workflowService.start(new StartInstanceRequest(
                "knowledge_publish", "knowledge_document", String.valueOf(documentId),
                "文档发布审批：" + doc.getTitle(), "demo-employee-01",
                Map.of("documentId", documentId, "title", doc.getTitle(),
                        "accessScope", doc.getAccessScope())));
        doc.setStatus("PENDING_REVIEW");
        doc.setReviewNote("发布审批中（流程实例 #" + instance.id() + "）");
        documentRepository.save(doc);
        return Map.of("documentId", documentId, "instanceId", instance.id(),
                "eventId", event.getId(), "status", doc.getStatus());
    }

    @Transactional
    public void onApproved(IntegrationEvent event) {
        long documentId = Long.parseLong(event.getBusinessId());
        documentRepository.findById(documentId).ifPresent(doc -> {
            doc.setStatus("PUBLISHED");
            doc.setReviewNote("发布审批通过（流程回调，事件 #" + event.getId() + "）");
            documentRepository.save(doc);
        });
    }

    @Transactional
    public void onRejected(IntegrationEvent event, String reason) {
        long documentId = Long.parseLong(event.getBusinessId());
        documentRepository.findById(documentId).ifPresent(doc -> {
            doc.setStatus("REJECTED");
            doc.setReviewNote("发布审批驳回：" + reason);
            documentRepository.save(doc);
        });
    }

}
