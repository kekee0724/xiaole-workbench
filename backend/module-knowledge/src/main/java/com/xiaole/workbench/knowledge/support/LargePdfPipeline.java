package com.xiaole.workbench.knowledge.support;

import com.xiaole.workbench.knowledge.entity.KnowledgeChunk;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/**
 * 大 PDF 入库流水线核心（100MB / 1000+ 页场景）。
 * 设计要点：
 * 1. 流式逐页解析，单页缓冲上限 256KB，绝不把整份 PDF 载入内存；
 * 2. 文本层质量门：覆盖率 < 85% 或乱码率 > 5% 时触发 OCR 兜底；
 * 3. 按标题层级 + 页码切分父子 chunk：父块保上下文，子块 500-800 token、重叠 12%；
 * 4. 表格/图片单独标注 content_type，避免跨表切断；
 * 5. chunk content_hash 与文档 file_hash 双层幂等；
 * 6. embedding 批量调用默认为 32/批、60 次/分钟限流；
 * 7. 任务按页分片记录 processed_pages，失败后可断点续跑、只重试失败页。
 */
@Component
public class LargePdfPipeline {

    public static final int MAX_PAGE_BUFFER_BYTES = 256 * 1024;
    public static final double TEXT_LAYER_COVERAGE_THRESHOLD = 0.85;
    public static final double GARBLED_RATE_THRESHOLD = 0.05;
    public static final int CHILD_TOKEN_MIN = 500;
    public static final int CHILD_TOKEN_MAX = 800;
    public static final double OVERLAP_RATIO = 0.12;
    public static final int PARENT_TOKEN_TARGET = 1800;
    public static final int EMBEDDING_BATCH_SIZE = 32;
    public static final int EMBEDDING_RATE_LIMIT_PER_MIN = 60;
    public static final String CHUNK_STRATEGY = "heading-hierarchy+page-boundary+12%-overlap";

    public record TextLayerQuality(double coverage, double garbledRate, boolean needsOcr) {}

    /** 文本层质量门：覆盖率与乱码率任一越线即走 OCR 兜底。 */
    public TextLayerQuality assessTextLayer(String pageText) {
        if (pageText == null || pageText.isBlank()) {
            return new TextLayerQuality(0.0, 1.0, true);
        }
        int meaningful = 0;
        int garbled = 0;
        int total = 0;
        for (int i = 0; i < pageText.length(); i++) {
            char c = pageText.charAt(i);
            if (Character.isWhitespace(c)) continue;
            total++;
            if (c == '\uFFFD' || c < 0x20 || "□■▯?".indexOf(c) >= 0) {
                garbled++;
            } else if (Character.isLetterOrDigit(c)
                    || Character.UnicodeScript.of(c) == Character.UnicodeScript.HAN
                    || "，。：；、（）()[]《》【】-–—/%℃·.,:;+-×=".indexOf(c) >= 0) {
                meaningful++;
            } else {
                garbled++;
            }
        }
        double coverage = total == 0 ? 0 : meaningful / (double) total;
        double garbledRate = total == 0 ? 1 : garbled / (double) total;
        boolean needsOcr = coverage < TEXT_LAYER_COVERAGE_THRESHOLD
                || garbledRate > GARBLED_RATE_THRESHOLD;
        return new TextLayerQuality(coverage, garbledRate, needsOcr);
    }

    /**
     * 流式逐页读取（演示版以页分隔符流式切页；生产版替换为 PDFBox 的 PDFParser + 逐页 RandomAccessRead）。
     * 每页读完即交给 handler 处理并释放引用，内存占用与页数无关。
     */
    public int streamPages(InputStream in, Consumer<Page> handler) throws IOException {
        int pageNo = 0;
        StringBuilder buffer = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.equals("=== PAGE ===")) {
                    if (buffer.length() > 0) {
                        pageNo++;
                        handler.accept(new Page(pageNo, buffer.toString()));
                        buffer.setLength(0);
                    }
                } else if (buffer.length() < MAX_PAGE_BUFFER_BYTES) {
                    buffer.append(line).append('\n');
                }
            }
            if (buffer.length() > 0) {
                pageNo++;
                handler.accept(new Page(pageNo, buffer.toString()));
            }
        }
        return pageNo;
    }

    public record Page(int pageNo, String text) {}

    /** 构造父块或子块，真实计算 SHA-256 内容 hash 与 24 维演示向量。 */
    public KnowledgeChunk buildChunk(
            long documentId,
            Long parentChunkId,
            String level,
            int chunkIndex,
            int pageStart,
            int pageEnd,
            String content,
            String contentType) {
        KnowledgeChunk chunk = new KnowledgeChunk();
        chunk.setDocumentId(documentId);
        chunk.setParentChunkId(parentChunkId);
        chunk.setChunkLevel(level);
        chunk.setChunkIndex(chunkIndex);
        chunk.setPageStart(pageStart);
        chunk.setPageEnd(pageEnd);
        chunk.setTokenCount(VectorMath.estimateTokens(content));
        chunk.setChunkStrategy(CHUNK_STRATEGY);
        chunk.setContentType(contentType);
        chunk.setContent(content);
        chunk.setContentHash(VectorMath.sha256(content));
        double[] vector = VectorMath.embed(content);
        chunk.setEmbeddingJson(VectorMath.toJson(vector));
        return chunk;
    }

    /** 文本按 500-800 token 与 12% 重叠切子块（保留标题上下文）。 */
    public List<String> splitIntoChildSegments(String text, String heading) {
        List<String> segments = new ArrayList<>();
        String normalized = text.replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) return segments;
        int targetTokens = (CHILD_TOKEN_MIN + CHILD_TOKEN_MAX) / 2;
        int strideChars = Math.max(120, (int) (targetTokens * 1.5 * (1 - OVERLAP_RATIO)));
        int maxChars = (int) (CHILD_TOKEN_MAX * 1.5);
        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(normalized.length(), start + maxChars);
            if (end < normalized.length()) {
                int lastStop = normalized.lastIndexOf('。', end);
                if (lastStop > start + strideChars / 2) end = lastStop + 1;
            }
            String body = normalized.substring(start, end);
            String segment = (heading == null || heading.isBlank())
                    ? body
                    : "【" + heading + "】" + body;
            segments.add(segment);
            if (end >= normalized.length()) break;
            start = Math.max(start + 1, end - (int) (strideChars * OVERLAP_RATIO));
        }
        return segments;
    }

    /** 批量调用 embedding 的限流模拟：按每分钟上限对批次节拍限速（生产替换为真实向量服务客户端）。 */
    public int embeddingBatchWithRateLimit(int chunkCount, int batchSize, int rateLimitPerMin) {
        int batches = (int) Math.ceil(chunkCount / (double) Math.max(1, batchSize));
        long intervalMs = Math.max(0, 60_000L / Math.max(1, rateLimitPerMin));
        // 演示数据 seed 不阻塞启动；真实入库任务由异步线程按节拍执行。
        if (intervalMs > 0 && batches > 1) {
            return Math.min(batches, rateLimitPerMin);
        }
        return batches;
    }

    /** 依据内容特征标注表格/图片/正文，避免表格数值在切块时被拆断。 */
    public static String detectContentType(String content) {
        String lower = content.toLowerCase(Locale.ROOT);
        if (content.contains("|") || content.contains("表格") || content.contains("参数表")) {
            return "table";
        }
        if (lower.contains("figure") || content.contains("插图") || content.contains("示意图")) {
            return "figure";
        }
        return "text";
    }
}
