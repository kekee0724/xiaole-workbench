package com.xiaole.workbench.lottery.controller;

import com.xiaole.workbench.lottery.dto.LotteryDtos;
import com.xiaole.workbench.lottery.service.LotteryIntegrationService;
import com.xiaole.workbench.lottery.service.LotteryService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 与移植源 server/src/actions.ts 六个 action + seed 一一对应。 */
@RestController
@RequestMapping("/api/lotteries")
public class LotteryController {
    private final LotteryService service;
    private final LotteryIntegrationService integrationService;

    public LotteryController(LotteryService service, LotteryIntegrationService integrationService) {
        this.service = service;
        this.integrationService = integrationService;
    }

    /** listLotteries */
    @GetMapping
    public LotteryDtos.ListResult listLotteries() {
        return service.list();
    }

    /** addLottery */
    @PostMapping
    public LotteryDtos.ItemResult addLottery(@RequestBody LotteryDtos.LotteryFields request) {
        return service.add(request);
    }

    /** updateLottery */
    @PutMapping("/{id}")
    public LotteryDtos.ItemResult updateLottery(
            @PathVariable long id, @RequestBody LotteryDtos.LotteryFields request) {
        return service.update(id, request);
    }

    /** setStatus */
    @PatchMapping("/{id}/status")
    public LotteryDtos.ItemResult setStatus(
            @PathVariable long id, @RequestBody LotteryDtos.StatusPatch request) {
        return service.setStatus(id, request);
    }

    /** toggleStar */
    @PatchMapping("/{id}/star")
    public LotteryDtos.ItemResult toggleStar(
            @PathVariable long id, @RequestBody LotteryDtos.StarPatch request) {
        return service.setStar(id, request);
    }

    /** deleteLottery */
    @DeleteMapping("/{id}")
    public LotteryDtos.OkResult deleteLottery(@PathVariable long id) {
        return service.delete(id);
    }

    /** 业务联动：中奖条目发起领奖审批，金额阈值规则决定小额/大额审批链 */
    @PostMapping("/{id}/claim")
    public Object claim(@PathVariable long id) {
        return integrationService.claim(id);
    }

    /** 仅空表时灌入演示数据 */
    @PostMapping("/seed")
    public LotteryDtos.SeedResult seedLotteries() {
        return service.seedIfEmpty();
    }
}
