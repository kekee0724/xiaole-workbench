package com.xiaole.workbench.outsourcing.controller;

import com.xiaole.workbench.common.ApiResponse;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.DeleteResult;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.ListResult;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.Overview;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.RecordInput;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.RecordOut;
import com.xiaole.workbench.outsourcing.dto.OutsourcingDtos.SeedResult;
import com.xiaole.workbench.outsourcing.service.OutsourcingService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 外包看板 REST 接口，与移植源 actions（listRecords / addRecord / updateRecord /
 * deleteRecord / seed）对应，统一 common.ApiResponse 包装 {ok,message,data}。
 */
@RestController
@RequestMapping("/api/outsourcing")
public class OutsourcingController {

    private final OutsourcingService service;

    public OutsourcingController(OutsourcingService service) {
        this.service = service;
    }

    /** listRecords：按日期时间倒序，limit 默认 500。 */
    @GetMapping("/records")
    public ApiResponse<ListResult> listRecords(@RequestParam(defaultValue = "500") int limit) {
        return ApiResponse.ok(service.list(limit));
    }

    /** 总览统计：今日/本周/累计/进行中/各模型计数与完成率/按类型计数/最近记录。 */
    @GetMapping("/overview")
    public ApiResponse<Overview> overview() {
        return ApiResponse.ok(service.overview());
    }

    /** addRecord */
    @PostMapping("/records")
    public ApiResponse<RecordOut> addRecord(@RequestBody RecordInput request) {
        return ApiResponse.ok(service.add(request));
    }

    /** updateRecord：部分更新，只传要改的字段。 */
    @PutMapping("/records/{id}")
    public ApiResponse<RecordOut> updateRecord(
            @PathVariable long id, @RequestBody RecordInput request) {
        return ApiResponse.ok(service.update(id, request));
    }

    /** deleteRecord */
    @DeleteMapping("/records/{id}")
    public ApiResponse<DeleteResult> deleteRecord(@PathVariable long id) {
        return ApiResponse.ok(service.delete(id));
    }

    /** 仅空表时灌入演示数据，幂等。 */
    @PostMapping("/seed")
    public ApiResponse<SeedResult> seed() {
        return ApiResponse.ok(service.seedIfEmpty());
    }
}
