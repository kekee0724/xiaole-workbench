package com.xiaole.workbench.knowledge.controller;

import com.xiaole.workbench.common.ApiResponse;
import com.xiaole.workbench.knowledge.dto.KnowledgeDtos;
import com.xiaole.workbench.knowledge.service.KnowledgeIngestionService;
import com.xiaole.workbench.knowledge.service.KnowledgeIntegrationService;
import com.xiaole.workbench.knowledge.service.KnowledgeRetrievalService;
import com.xiaole.workbench.knowledge.service.KnowledgeSeedService;
import com.xiaole.workbench.knowledge.service.KnowledgeService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 知识库 RAG 模块 REST 接口，统一使用 common.ApiResponse。 */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final KnowledgeService service;
    private final KnowledgeSeedService seedService;
    private final KnowledgeIngestionService ingestionService;
    private final KnowledgeRetrievalService retrievalService;
    private final KnowledgeIntegrationService integrationService;

    public KnowledgeController(
            KnowledgeService service,
            KnowledgeSeedService seedService,
            KnowledgeIngestionService ingestionService,
            KnowledgeRetrievalService retrievalService,
            KnowledgeIntegrationService integrationService) {
        this.service = service;
        this.seedService = seedService;
        this.ingestionService = ingestionService;
        this.retrievalService = retrievalService;
        this.integrationService = integrationService;
    }

    @GetMapping("/documents")
    public ApiResponse<KnowledgeDtos.DocumentListResult> listDocuments(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope) {
        return ApiResponse.ok(service.listDocuments(status, scope));
    }

    @GetMapping("/documents/{id}")
    public ApiResponse<KnowledgeDtos.DocumentDetailResult> documentDetail(@PathVariable long id) {
        return ApiResponse.ok(service.documentDetail(id));
    }

    /** 文档登记 + 异步入库任务（文件 hash 去重）。 */
    @PostMapping("/documents")
    public ApiResponse<KnowledgeDtos.RegisterResult> registerDocument(
            @RequestBody KnowledgeDtos.RegisterRequest request) {
        return ApiResponse.ok(ingestionService.register(request));
    }

    @GetMapping("/jobs")
    public ApiResponse<KnowledgeDtos.JobListResult> listJobs(
            @RequestParam(required = false) Long documentId,
            @RequestParam(required = false) String stage) {
        return ApiResponse.ok(service.listJobs(documentId, stage));
    }

    @PostMapping("/jobs/{id}/retry")
    public ApiResponse<KnowledgeDtos.RetryResult> retryJob(@PathVariable long id) {
        return ApiResponse.ok(ingestionService.retryJob(id));
    }

    @GetMapping("/chunks")
    public ApiResponse<KnowledgeDtos.ChunkListResult> listChunks(
            @RequestParam(required = false) Long documentId,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) Integer page,
            @RequestParam(defaultValue = "30") int limit) {
        return ApiResponse.ok(service.listChunks(documentId, level, page, limit));
    }

    /** 关键词 + 向量混合检索（权限前置过滤，结果带引用页码）。 */
    @PostMapping("/search")
    public ApiResponse<KnowledgeDtos.SearchResultDto> search(
            @RequestBody SearchQuery request) {
        return ApiResponse.ok(retrievalService.search(
                request.query(), request.scope(), request.topK() == null ? 5 : request.topK()));
    }

    /** 基于检索片段拼带引用的回答（演示数据虚构，不调真实大模型）。 */
    @PostMapping("/qa")
    public ApiResponse<KnowledgeDtos.QaResultDto> qa(@RequestBody QaQuery request) {
        return ApiResponse.ok(retrievalService.qa(request.question(), request.scope()));
    }

    /** 业务联动：INDEXED 文档发起发布审批流（规则门控 → 流程审核 → 回调更新状态）。 */
    @PostMapping("/documents/{id}/submit-review")
    public ApiResponse<?> submitForReview(@PathVariable long id) {
        return ApiResponse.ok(integrationService.submitForReview(id));
    }

    /** 幂等 seed：重复调用不重复造数据。 */
    @PostMapping("/seed")
    public ApiResponse<KnowledgeDtos.SeedResult> seed() {
        return ApiResponse.ok(seedService.seedIfEmpty());
    }

    @GetMapping("/evaluation")
    public ApiResponse<KnowledgeDtos.EvaluationResultDto> evaluation() {
        return ApiResponse.ok(retrievalService.evaluation());
    }

    @GetMapping("/overview")
    public ApiResponse<KnowledgeDtos.OverviewResult> overview() {
        return ApiResponse.ok(service.overview());
    }

    @GetMapping("/pipeline")
    public ApiResponse<KnowledgeDtos.PipelineConfigDto> pipelineConfig() {
        return ApiResponse.ok(service.pipelineConfig());
    }

    public record SearchQuery(String query, String scope, Integer topK) {}
    public record QaQuery(String question, String scope) {}
}
