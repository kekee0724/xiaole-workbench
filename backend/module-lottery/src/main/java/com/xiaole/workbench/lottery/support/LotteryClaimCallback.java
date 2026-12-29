package com.xiaole.workbench.lottery.support;

import com.xiaole.workbench.lottery.service.LotteryIntegrationService;
import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;
import com.xiaole.workbench.ruleflow.support.BusinessCallback;
import org.springframework.stereotype.Component;

/** 抽奖领奖审批终态回调：更新中奖条目的结果备注（审批链与驳回原因）。 */
@Component
public class LotteryClaimCallback implements BusinessCallback {

    private final LotteryIntegrationService integrationService;

    public LotteryClaimCallback(LotteryIntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @Override
    public String eventType() {
        return "lottery_claim_small,lottery_claim_large";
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
