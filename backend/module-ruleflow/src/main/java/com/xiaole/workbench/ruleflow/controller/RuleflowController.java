package com.xiaole.workbench.ruleflow.controller;

import com.xiaole.workbench.common.ApiResponse;
import com.xiaole.workbench.ruleflow.dto.RuleflowDtos;
import com.xiaole.workbench.ruleflow.service.RuleEngineService;
import com.xiaole.workbench.ruleflow.service.RuleflowIntegrationService;
import com.xiaole.workbench.ruleflow.service.RuleflowSeedService;
import com.xiaole.workbench.ruleflow.service.WorkflowService;
import com.xiaole.workbench.ruleflow.support.RuleflowConflictException;
import java.util.Map;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 规则引擎 + 流程引擎 REST 接口（统一 /api/ruleflow，返回 common.ApiResponse）。 */
@RestController
@RequestMapping("/api/ruleflow")
public class RuleflowController {

    private final RuleEngineService ruleEngine;
    private final WorkflowService workflowService;
    private final RuleflowIntegrationService integrationService;
    private final RuleflowSeedService seedService;

    public RuleflowController(
            RuleEngineService ruleEngine,
            WorkflowService workflowService,
            RuleflowIntegrationService integrationService,
            RuleflowSeedService seedService) {
        this.ruleEngine = ruleEngine;
        this.workflowService = workflowService;
        this.integrationService = integrationService;
        this.seedService = seedService;
    }

    /** 乐观锁并发冲突或非法状态流转返回 HTTP 409，避免与参数错误 400 混淆。 */
    @ExceptionHandler({RuleflowConflictException.class, OptimisticLockingFailureException.class})
    public ResponseEntity<ApiResponse<Void>> conflict(Exception ex) {
        String message = ex instanceof OptimisticLockingFailureException
                ? "乐观锁冲突：并发审批已被其他请求更新，请刷新后重试"
                : (ex.getMessage() == null ? "并发审批冲突" : ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(message));
    }

    // ---------- 规则引擎 ----------

    @GetMapping("/rules")
    public ApiResponse<?> listRules() {
        return ApiResponse.ok(ruleEngine.listRules());
    }

    @GetMapping("/rules/{code}")
    public ApiResponse<?> ruleDetail(@PathVariable String code) {
        return ApiResponse.ok(ruleEngine.getRule(code));
    }

    @PostMapping("/rules")
    public ApiResponse<?> createRule(@RequestBody RuleflowDtos.RuleUpsertRequest req) {
        return ApiResponse.ok(ruleEngine.createRule(req));
    }

    @PutMapping("/rules/{code}")
    public ApiResponse<?> updateRule(@PathVariable String code,
            @RequestBody RuleflowDtos.RuleUpsertRequest req) {
        return ApiResponse.ok(ruleEngine.updateRule(code, req));
    }

    @DeleteMapping("/rules/{code}")
    public ApiResponse<?> deleteRule(@PathVariable String code) {
        return ApiResponse.ok(Map.of("deleted", ruleEngine.deleteRule(code), "code", code));
    }

    @PostMapping("/rules/{code}/versions")
    public ApiResponse<?> createVersion(@PathVariable String code,
            @RequestBody RuleflowDtos.VersionCreateRequest req) {
        return ApiResponse.ok(ruleEngine.createVersion(code, req));
    }

    @PostMapping("/rules/{code}/publish")
    public ApiResponse<?> publish(@PathVariable String code,
            @RequestBody(required = false) RuleflowDtos.VersionTargetRequest req) {
        return ApiResponse.ok(ruleEngine.publish(code, req));
    }

    @PostMapping("/rules/{code}/rollback")
    public ApiResponse<?> rollback(@PathVariable String code,
            @RequestBody RuleflowDtos.VersionTargetRequest req) {
        return ApiResponse.ok(ruleEngine.rollback(code, req));
    }

    /** 试运行/执行全部启用规则（ruleCode 为空）或指定规则，逐项解释并落日志。 */
    @PostMapping("/rules/evaluate")
    public ApiResponse<?> evaluate(@RequestBody RuleflowDtos.EvaluateRequest req) {
        if (req == null) throw new IllegalArgumentException("请求体不能为空");
        return ApiResponse.ok(ruleEngine.evaluate(req.ruleCode(), req.businessType(),
                req.businessId(), req.fields()));
    }

    @PostMapping("/rules/{code}/evaluate")
    public ApiResponse<?> evaluateOne(@PathVariable String code,
            @RequestBody RuleflowDtos.EvaluateRequest req) {
        Map<String, Object> fields = req == null ? Map.of() : req.fields();
        return ApiResponse.ok(ruleEngine.evaluate(code,
                req == null ? "rule_demo" : req.businessType(),
                req == null ? "demo" : req.businessId(), fields));
    }

    @GetMapping("/logs")
    public ApiResponse<?> logs(
            @RequestParam(required = false) String ruleCode,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String businessId,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(ruleEngine.listLogs(ruleCode, businessType, businessId, limit));
    }

    // ---------- 流程引擎 ----------

    @GetMapping("/workflows")
    public ApiResponse<?> listDefinitions() {
        return ApiResponse.ok(workflowService.listDefinitions());
    }

    @PostMapping("/workflows")
    public ApiResponse<?> upsertDefinition(@RequestBody RuleflowDtos.WorkflowUpsertRequest req) {
        return ApiResponse.ok(workflowService.upsertDefinition(req));
    }

    @GetMapping("/instances")
    public ApiResponse<?> listInstances(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String businessId) {
        return ApiResponse.ok(workflowService.listInstances(status, businessType, businessId));
    }

    @PostMapping("/instances")
    public ApiResponse<?> startInstance(@RequestBody RuleflowDtos.StartInstanceRequest req) {
        return ApiResponse.ok(workflowService.start(req));
    }

    @GetMapping("/instances/{id}")
    public ApiResponse<?> instanceDetail(@PathVariable long id) {
        return ApiResponse.ok(workflowService.instanceDetail(id));
    }

    @GetMapping("/instances/{id}/history")
    public ApiResponse<?> instanceHistory(@PathVariable long id) {
        return ApiResponse.ok(workflowService.instanceHistory(id));
    }

    @PostMapping("/instances/scan-timeouts")
    public ApiResponse<?> scanTimeouts() {
        return ApiResponse.ok(workflowService.scanTimeouts());
    }

    @GetMapping("/tasks")
    public ApiResponse<?> listTasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String assignee) {
        return ApiResponse.ok(workflowService.listTasks(status, assignee));
    }

    @PostMapping("/tasks/{id}/approve")
    public ApiResponse<?> approve(@PathVariable long id,
            @RequestBody(required = false) RuleflowDtos.TaskActionRequest req) {
        return ApiResponse.ok(workflowService.approve(id, req));
    }

    @PostMapping("/tasks/{id}/reject")
    public ApiResponse<?> reject(@PathVariable long id,
            @RequestBody(required = false) RuleflowDtos.TaskActionRequest req) {
        return ApiResponse.ok(workflowService.reject(id, req));
    }

    @PostMapping("/tasks/{id}/transfer")
    public ApiResponse<?> transfer(@PathVariable long id,
            @RequestBody RuleflowDtos.TaskActionRequest req) {
        return ApiResponse.ok(workflowService.transfer(id, req));
    }

    @PostMapping("/tasks/{id}/remind")
    public ApiResponse<?> remind(@PathVariable long id,
            @RequestBody(required = false) RuleflowDtos.TaskActionRequest req) {
        String actor = req == null ? "manual" : req.actor();
        return ApiResponse.ok(workflowService.remind(id, actor));
    }

    // ---------- 联动事件与总览 ----------

    @GetMapping("/integrations/events")
    public ApiResponse<?> events(
            @RequestParam(required = false) String eventType,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String businessId,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(integrationService.listEvents(eventType, businessType, businessId, limit));
    }

    @PostMapping("/seed")
    public ApiResponse<?> seed() {
        return ApiResponse.ok(seedService.seedIfEmpty());
    }

    @GetMapping("/overview")
    public ApiResponse<?> overview() {
        var pendingTasks = workflowService.listTasks("PENDING", null);
        long overdue = pendingTasks.stream()
                .filter(t -> t.dueAt() != null && t.dueAt().isBefore(java.time.LocalDateTime.now()))
                .count();
        return ApiResponse.ok(new RuleflowDtos.OverviewDto(
                ruleEngine.listRules().size(),
                ruleEngine.listRules().stream().filter(r -> r.activeVersion() > 0).count(),
                ruleEngine.listLogs(null, null, null, 200).size(),
                workflowService.listDefinitions().size(),
                workflowService.listInstances(null, null, null).size(),
                pendingTasks.size(), overdue,
                integrationService.listEvents(null, null, null, 200).size(),
                ruleEngine.listRules(), workflowService.listDefinitions(),
                integrationService.listEvents(null, null, null, 8)));
    }
}
