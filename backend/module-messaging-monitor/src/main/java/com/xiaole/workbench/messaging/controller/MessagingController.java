package com.xiaole.workbench.messaging.controller;

import com.xiaole.workbench.common.ApiResponse;
import com.xiaole.workbench.messaging.dto.MessagingDtos.CleanupResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.ConversationDetail;
import com.xiaole.workbench.messaging.dto.MessagingDtos.ConversationListResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.RefreshResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.SeedResult;
import com.xiaole.workbench.messaging.dto.MessagingDtos.StatusOut;
import com.xiaole.workbench.messaging.service.MessagingAccessException;
import com.xiaole.workbench.messaging.service.MessagingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 微信看板 REST 接口（开源脱敏版），统一 common.ApiResponse 包装 {ok,message,data}。
 *
 * <p>鉴权为演示口径：请求头 {@code X-Workbench-Role: VIEWER|ADMIN}，
 * 缺失/无效或 VIEWER 调用写接口返回 403。数据源为虚构演示实现，不接真实微信。</p>
 */
@RestController
@RequestMapping("/api/messaging")
public class MessagingController {

    private final MessagingService service;

    public MessagingController(MessagingService service) {
        this.service = service;
    }

    /** 数据源在线状态 / 最近快照 / 留存与刷新策略。 */
    @GetMapping("/status")
    public ApiResponse<StatusOut> status(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role) {
        return ApiResponse.ok(service.status(service.requireRole(role)));
    }

    /** 最新快照会话列表，可选 query 搜索标题/预览/消息正文。 */
    @GetMapping("/conversations")
    public ApiResponse<ConversationListResult> conversations(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role,
            @RequestParam(required = false) String query) {
        service.requireRole(role);
        return ApiResponse.ok(service.listConversations(query));
    }

    /** 会话详情（消息气泡）。 */
    @GetMapping("/conversations/{id}")
    public ApiResponse<ConversationDetail> conversation(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role,
            @PathVariable long id) {
        service.requireRole(role);
        return ApiResponse.ok(service.conversationDetail(id));
    }

    /** 手动刷新演示快照（ADMIN）。 */
    @PostMapping("/refresh")
    public ApiResponse<RefreshResult> refresh(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role) {
        service.requireAdmin(role);
        return ApiResponse.ok(service.refresh());
    }

    /** 清理超过留存期的快照（ADMIN）。 */
    @PostMapping("/cleanup")
    public ApiResponse<CleanupResult> cleanup(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role) {
        service.requireAdmin(role);
        return ApiResponse.ok(service.cleanup());
    }

    /** 仅空表时抓一帧演示快照，幂等（ADMIN）。 */
    @PostMapping("/seed")
    public ApiResponse<SeedResult> seed(
            @RequestHeader(value = "X-Workbench-Role", required = false) String role) {
        service.requireAdmin(role);
        return ApiResponse.ok(service.seedIfEmpty());
    }

    @ExceptionHandler(MessagingAccessException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccess(MessagingAccessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.fail(ex.getMessage()));
    }
}
