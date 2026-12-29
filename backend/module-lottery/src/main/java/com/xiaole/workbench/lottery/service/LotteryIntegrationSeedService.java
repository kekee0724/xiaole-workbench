package com.xiaole.workbench.lottery.service;

import com.xiaole.workbench.lottery.entity.LotteryEntry;
import com.xiaole.workbench.lottery.repository.LotteryRepository;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos.TaskActionRequest;
import com.xiaole.workbench.ruleflow.repository.IntegrationEventRepository;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.RuleflowIntegrationService;
import com.xiaole.workbench.ruleflow.service.RuleflowSeedService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 抽奖领奖审批 + 重复参与拦截演示数据（幂等）：
 * 小额（<200）主管一签走完、大额（>=200）会签走完，各一条；另有一条重复参与被规则拦截的事件与命中日志。
 */
@Service
public class LotteryIntegrationSeedService {

    private final LotteryService lotteryService;
    private final RuleflowSeedService ruleflowSeedService;
    private final LotteryRepository repository;
    private final LotteryIntegrationService integrationService;
    private final WorkflowService workflowService;
    private final RuleEngineService ruleEngineService;
    private final RuleflowIntegrationService integrationEventService;
    private final IntegrationEventRepository eventRepository;

    public LotteryIntegrationSeedService(
            LotteryService lotteryService,
            RuleflowSeedService ruleflowSeedService,
            LotteryRepository repository,
            LotteryIntegrationService integrationService,
            WorkflowService workflowService,
            RuleEngineService ruleEngineService,
            RuleflowIntegrationService integrationEventService,
            IntegrationEventRepository eventRepository) {
        this.lotteryService = lotteryService;
        this.ruleflowSeedService = ruleflowSeedService;
        this.repository = repository;
        this.integrationService = integrationService;
        this.workflowService = workflowService;
        this.ruleEngineService = ruleEngineService;
        this.integrationEventService = integrationEventService;
        this.eventRepository = eventRepository;
    }

    @PostConstruct
    public void initialize() {
        if (claimEventCount() >= 2) return;
        seedDemo();
    }

    public synchronized Map<String, Object> seedDemo() {
        if (claimEventCount() >= 2) return Map.of("seeded", false, "idempotent", true);

        LotteryEntry small = repository.findAll().stream()
                .filter(e -> "won".equals(e.getStatus())
                        && e.getPrizeValue() != null && e.getPrizeValue() < 200)
                .findFirst().orElseThrow();
        var smallClaim = integrationService.claim(small.getId());
        approvePending((Long) smallClaim.get("instanceId"), "demo-lead-01",
                "小额领奖主管一签通过", "seed-lottery-small");

        LotteryEntry large = repository.findAll().stream()
                .filter(e -> "won".equals(e.getStatus())
                        && e.getPrizeValue() != null && e.getPrizeValue() >= 200)
                .findFirst().orElseGet(this::createLargeDemoEntry);
        var largeClaim = integrationService.claim(large.getId());
        // 会签：两个处理人全部通过才流转
        for (int i = 0; i < 2; i++) {
            var pending = workflowService.listTasks("PENDING", null).stream()
                    .filter(t -> t.instanceId().equals(largeClaim.get("instanceId")))
                    .findFirst().orElseThrow();
            workflowService.approve(pending.id(),
                    new TaskActionRequest(pending.assignee(), "会签通过",
                            "seed-lottery-large-" + i, null, null));
        }

        // 重复参与拦截演示记录（规则命中日志 + 集成事件）
        Map<String, Object> fields = Map.of("platform", "weibo", "organizer", "示例生活",
                "title", "周末咖啡券抽奖", "duplicateCount", 1);
        var decision = ruleEngineService.evaluate("lottery_duplicate_entry", "lottery_entry",
                "weibo:示例生活:周末咖啡券抽奖", fields);
        integrationEventService.record("lottery_duplicate_intercept", "module-lottery",
                "lottery_entry", "weibo:示例生活:周末咖啡券抽奖", fields, "INTERCEPTED",
                decision.decision().interceptReason());

        return Map.of("seeded", true, "smallEntryId", small.getId(), "largeEntryId", large.getId(),
                "smallInstanceId", smallClaim.get("instanceId"),
                "largeInstanceId", largeClaim.get("instanceId"));
    }

    private LotteryEntry createLargeDemoEntry() {
        LotteryEntry e = new LotteryEntry();
        e.setPlatform("x");
        e.setOrganizer("示例数码");
        e.setTitle("大额领奖演示抽奖");
        e.setPrize("演示礼品卡");
        e.setPrizeValue(1200.0);
        e.setUrl("https://example.com/lottery/large-claim-demo");
        e.setRequirements("关注、转发");
        e.setStatus("won");
        e.setStarred(true);
        e.setResultNote("演示结果：已中奖，待领奖审批");
        e.setNotes("演示数据：大额领奖会签链路");
        e.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC).minusDays(1));
        return repository.save(e);
    }

    private void approvePending(Long instanceId, String actor, String comment, String key) {
        var pending = workflowService.listTasks("PENDING", null).stream()
                .filter(t -> t.instanceId().equals(instanceId)).findFirst().orElseThrow();
        workflowService.approve(pending.id(),
                new TaskActionRequest(actor, comment, key, null, null));
    }

    private long claimEventCount() {
        return eventRepository.findByEventTypeOrderByIdDesc("lottery_claim_small").size()
                + eventRepository.findByEventTypeOrderByIdDesc("lottery_claim_large").size();
    }
}
