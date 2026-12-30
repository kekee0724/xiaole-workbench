package com.xiaole.workbench.vector.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaole.workbench.common.ApiResponse;
import com.xiaole.workbench.vector.dto.VectorDtos.DocInput;
import com.xiaole.workbench.vector.dto.VectorDtos.DocsRequest;
import com.xiaole.workbench.vector.dto.VectorDtos.ImportResult;
import com.xiaole.workbench.vector.dto.VectorDtos.IngestResult;
import com.xiaole.workbench.vector.dto.VectorDtos.IngestTextRequest;
import com.xiaole.workbench.vector.dto.VectorDtos.JdRequest;
import com.xiaole.workbench.vector.dto.VectorDtos.OverviewResult;
import com.xiaole.workbench.vector.dto.VectorDtos.RebuildResult;
import com.xiaole.workbench.vector.dto.VectorDtos.SearchResult;
import com.xiaole.workbench.vector.dto.VectorDtos.UpdateResult;
import com.xiaole.workbench.vector.service.VectorIndexService;
import com.xiaole.workbench.vector.service.VectorQueryService;
import com.xiaole.workbench.vector.service.VectorSeedService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 向量看板 REST 接口，统一使用 common.ApiResponse 与全局异常处理。 */
@RestController
@RequestMapping("/api/vector")
public class VectorController {
    private static final Pattern LINE_TS = Pattern.compile("(20\\d\\d-\\d\\d-\\d\\d[ T]\\d\\d:\\d\\d)");

    private final VectorQueryService queryService;
    private final VectorIndexService indexService;
    private final VectorSeedService seedService;
    private final ObjectMapper mapper;

    public VectorController(
            VectorQueryService queryService,
            VectorIndexService indexService,
            VectorSeedService seedService,
            ObjectMapper mapper) {
        this.queryService = queryService;
        this.indexService = indexService;
        this.seedService = seedService;
        this.mapper = mapper;
    }

    @GetMapping("/overview")
    public ApiResponse<OverviewResult> overview() {
        return ApiResponse.ok(queryService.overview());
    }

    @GetMapping("/search")
    public ApiResponse<SearchResult> search(
            @RequestParam(defaultValue = "") String query,
            @RequestParam(defaultValue = "") String company,
            @RequestParam(defaultValue = "") String sender,
            @RequestParam(defaultValue = "") String since,
            @RequestParam(defaultValue = "") String conversationId,
            @RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.ok(queryService.search(query, company, sender, since, conversationId, limit));
    }

    @PostMapping("/docs")
    public ApiResponse<IngestResult> ingestDocs(@RequestBody DocsRequest req) {
        if (req == null || req.docs() == null || req.docs().size() > 500) {
            throw new IllegalArgumentException("docs 必填且一次最多 500 条");
        }
        VectorIndexService.checkLen("sourceLabel", req.sourceLabel(), 200);
        String label = req.sourceLabel() == null || req.sourceLabel().isBlank()
                ? "本地向量库同步" : req.sourceLabel();
        return ApiResponse.ok(indexService.ingest(req.docs(), label));
    }

    /** 粘贴导入：JSON / JSONL（带 text 字段）或纯文本逐行记录，自动识别格式。 */
    @PostMapping("/import-text")
    public ApiResponse<ImportResult> importText(@RequestBody IngestTextRequest req) {
        if (req == null || req.text() == null || req.text().trim().isEmpty()) {
            throw new IllegalArgumentException("先粘贴要导入的内容");
        }
        String raw = req.text().trim();
        if (raw.length() > 500000) throw new IllegalArgumentException("text 长度不能超过 500000");
        VectorIndexService.checkLen("sourceLabel", req.sourceLabel(), 200);
        String label = req.sourceLabel() == null || req.sourceLabel().isBlank()
                ? "手动导入" : req.sourceLabel();

        List<DocInput> docs = new ArrayList<>();
        if (raw.startsWith("[") || raw.startsWith("{")) {
            try {
                Object data = mapper.readValue(raw, new TypeReference<>() {});
                if (data instanceof List<?> list) {
                    for (Object item : list) pushJson(docs, item);
                } else if (data instanceof Map<?, ?> map) {
                    Object messages = map.get("messages");
                    if (messages instanceof List<?> list) {
                        for (Object item : list) pushJson(docs, item);
                    } else {
                        pushJson(docs, map);
                    }
                }
            } catch (Exception ignored) {
                // 落到逐行解析
            }
        }
        if (docs.isEmpty()) {
            for (String line : raw.split("\n")) {
                String s = line.trim().replaceFirst("^-\\s+", "");
                if (s.isEmpty()) continue;
                if (s.startsWith("{")) {
                    try {
                        Map<String, Object> o = mapper.readValue(s, new TypeReference<>() {});
                        if (o.containsKey("text")) {
                            pushJson(docs, o);
                            continue;
                        }
                    } catch (Exception ignored) {
                        // 当纯文本处理
                    }
                }
                if (s.length() < 8) continue;
                Matcher m = LINE_TS.matcher(s);
                String ts = m.find() ? m.group(1).replace('T', ' ') : null;
                docs.add(new DocInput(null, null, null, null, null, null, null, null,
                        "log", ts, s));
            }
        }
        if (docs.isEmpty()) {
            throw new IllegalArgumentException("没解析出可入库的记录，检查格式：JSONL 每行一条带 text 字段，或纯文本一行一条");
        }
        int parsed = docs.size();
        IngestResult r = indexService.ingest(docs.subList(0, Math.min(parsed, 2000)), label);
        return ApiResponse.ok(new ImportResult(r.added(), r.total(), r.vocab(), parsed));
    }

    @PutMapping("/conversations/{conversationId}/jd")
    public ApiResponse<UpdateResult> updateConversationJd(
            @PathVariable String conversationId, @RequestBody JdRequest req) {
        return ApiResponse.ok(indexService.updateConversationJd(
                conversationId, req == null ? "" : req.jd()));
    }

    @DeleteMapping("/docs/{id}")
    public ApiResponse<RebuildResult> deleteDoc(@PathVariable long id) {
        return ApiResponse.ok(indexService.deleteDoc(id));
    }

    /** 仅空表灌入全虚构演示数据；重复调用不覆盖。 */
    @PostMapping("/seed")
    public ApiResponse<com.xiaole.workbench.vector.dto.VectorDtos.SeedResult> seed() {
        return ApiResponse.ok(seedService.seedIfEmpty());
    }

    @SuppressWarnings("unchecked")
    private static void pushJson(List<DocInput> docs, Object value) {
        if (value instanceof Map<?, ?> map && map.containsKey("text")) {
            docs.add(VectorIndexService.fromJsonMap((Map<String, Object>) map));
        }
    }
}
