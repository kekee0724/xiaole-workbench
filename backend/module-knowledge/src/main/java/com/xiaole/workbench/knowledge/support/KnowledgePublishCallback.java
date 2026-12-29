package com.xiaole.workbench.knowledge.support;

import com.xiaole.workbench.knowledge.service.KnowledgeIntegrationService;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.support.BusinessCallback;
import org.springframework.stereotype.Component;

/** 知识库发布审批终态回调：通过置 PUBLISHED，驳回置 REJECTED 并写原因。 */
@Component
public class KnowledgePublishCallback implements BusinessCallback {

    private final KnowledgeIntegrationService integrationService;

    public KnowledgePublishCallback(KnowledgeIntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @Override
    public String eventType() {
        return "knowledge_publish";
    }

    @Override
    public void onApproved(IntegrationEvent event) {
        integrationService.onApproved(event);
    }

    @Override
    public void onRejected(IntegrationEvent event, String reason) {
        integrationService.onRejected(event, reason);
    }
}
