package com.xiaole.workbench.ruleflow.support;

import com.xiaole.workbench.ruleflow.entity.IntegrationEvent;

/**
 * 流程终态回调业务模块的同进程 SPI。
 * 各业务模块（knowledge / lottery / executive）实现此接口并按 eventType 认领事件；
 * 生产环境可将 IntegrationEvent 写入消息队列，由消费者执行同样回调，无需改动流程引擎状态机。
 */
public interface BusinessCallback {

    /** 对应 ruleflow_integration_events.event_type。 */
    String eventType();

    /** 审批通过：更新业务状态并记录原因。 */
    void onApproved(IntegrationEvent event);

    /** 审批驳回：更新业务状态并记录驳回原因。 */
    void onRejected(IntegrationEvent event, String reason);
}
