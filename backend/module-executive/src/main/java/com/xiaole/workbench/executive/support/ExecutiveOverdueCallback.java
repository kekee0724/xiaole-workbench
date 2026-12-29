package com.xiaole.workbench.executive.support;

import com.xiaole.workbench.executive.service.ExecutiveOverdueService;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.support.BusinessCallback;
import org.springframework.stereotype.Component;

/** 员工任务超时催办流程终态回调：更新员工催办次数与最近催办时间。 */
@Component
public class ExecutiveOverdueCallback implements BusinessCallback {

    private final ExecutiveOverdueService service;

    public ExecutiveOverdueCallback(ExecutiveOverdueService service) {
        this.service = service;
    }

    @Override
    public String eventType() {
        return "executive_overdue_remind";
    }

    @Override
    public void onApproved(IntegrationEvent event) {
        service.onApproved(event);
    }

    @Override
    public void onRejected(IntegrationEvent event, String reason) {
        service.onRejected(event, reason);
    }
}
