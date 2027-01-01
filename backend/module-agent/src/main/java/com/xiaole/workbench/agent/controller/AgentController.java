package com.xiaole.workbench.agent.controller;

import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationInput;
import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationOut;
import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationsResult;
import com.xiaole.workbench.agent.dto.AgentDtos.AskInput;
import com.xiaole.workbench.agent.dto.AgentDtos.AskResult;
import com.xiaole.workbench.agent.dto.AgentDtos.DeleteResult;
import com.xiaole.workbench.agent.dto.AgentDtos.Overview;
import com.xiaole.workbench.agent.dto.AgentDtos.RunsResult;
import com.xiaole.workbench.agent.dto.AgentDtos.SeedResult;
import com.xiaole.workbench.agent.service.AgentService;
import com.xiaole.workbench.common.ApiResponse;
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
 * 智能代理 REST 接口：实验版 ModelGraphAgent/ToolCallLoop 与 ChatClient 对照 + ScriptedChatModel 离线脚本 + trace，
 * 统一 common.ApiResponse 包装 {ok,message,data}，参数错误返回 400。
 */
@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentService service;

    public AgentController(AgentService service) {
        this.service = service;
    }

    /** 总览：投递/运行/工具调用统计 + 工具清单 + 两种模式对照说明。 */
    @GetMapping("/overview")
    public ApiResponse<Overview> overview() {
        return ApiResponse.ok(service.overview());
    }

    /** 投递列表（id 升序）。 */
    @GetMapping("/applications")
    public ApiResponse<ApplicationsResult> listApplications() {
        return ApiResponse.ok(service.listApplications());
    }

    /** 新增投递（company 唯一，重复返回 400）。 */
    @PostMapping("/applications")
    public ApiResponse<ApplicationOut> addApplication(@RequestBody ApplicationInput request) {
        return ApiResponse.ok(service.addApplication(request));
    }

    /** 部分更新投递（不存在返回 400）。 */
    @PutMapping("/applications/{id}")
    public ApiResponse<ApplicationOut> updateApplication(
            @PathVariable long id, @RequestBody ApplicationInput request) {
        return ApiResponse.ok(service.updateApplication(id, request));
    }

    /** 删除投递（不存在时 deleted=false）。 */
    @DeleteMapping("/applications/{id}")
    public ApiResponse<DeleteResult> deleteApplication(@PathVariable long id) {
        return ApiResponse.ok(service.deleteApplication(id));
    }

    /** 提问：脚本编排 + Agent/ChatClient 执行 + 工具查库，落运行记录并返回 trace。 */
    @PostMapping("/ask")
    public ApiResponse<AskResult> ask(@RequestBody AskInput request) {
        return ApiResponse.ok(service.ask(request));
    }

    /** 运行历史（倒序，limit 1..200）。 */
    @GetMapping("/runs")
    public ApiResponse<RunsResult> listRuns(@RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(service.listRuns(limit));
    }

    /** 删除运行记录（不存在时 deleted=false）。 */
    @DeleteMapping("/runs/{id}")
    public ApiResponse<DeleteResult> deleteRun(@PathVariable long id) {
        return ApiResponse.ok(service.deleteRun(id));
    }

    /** 仅空表灌入演示数据，幂等。 */
    @PostMapping("/seed")
    public ApiResponse<SeedResult> seed() {
        return ApiResponse.ok(service.seedIfEmpty());
    }
}
