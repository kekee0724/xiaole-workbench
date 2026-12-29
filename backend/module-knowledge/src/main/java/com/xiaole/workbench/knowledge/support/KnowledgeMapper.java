package com.xiaole.workbench.knowledge.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaole.workbench.knowledge.dto.KnowledgeDtos;
import com.xiaole.workbench.knowledge.entity.IngestionJob;
import com.xiaole.workbench.knowledge.entity.KnowledgeChunk;
import com.xiaole.workbench.knowledge.entity.KnowledgeDocument;
import java.util.List;
import org.springframework.stereotype.Component;

/** 实体 ↔ DTO 转换与 stage_trace JSON 序列化。 */
@Component
public class KnowledgeMapper {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public KnowledgeDtos.DocumentDto toDto(KnowledgeDocument d) {
        return new KnowledgeDtos.DocumentDto(
                d.getId(), d.getTitle(), d.getDocType(), d.getFileName(), d.getFileSizeBytes(),
                d.getPageCount(), d.getFileHash(), d.getStatus(), d.getChunkCount(),
                d.getParentChunkCount(), d.getChildChunkCount(), d.getIngestionDurationMs(),
                d.getAccessScope(), d.getTextLayerCoverage(), d.getGarbledRate(),
                d.isOcrTriggered(), d.getOcrPages(), d.getDuplicateOfId(),
                d.getDuplicateRejectionNote(), d.getSourceModule(), d.getBusinessRefType(),
                d.getBusinessRefId(), d.getReviewNote(), d.getCreatedAt(), d.getUpdatedAt());
    }

    public KnowledgeDtos.JobDto toDto(IngestionJob j, String documentTitle) {
        return new KnowledgeDtos.JobDto(
                j.getId(), j.getDocumentId(), documentTitle, j.getStage(),
                j.getProgressPercent(), j.getAttemptNo(), j.getTotalPages(),
                j.getProcessedPages(), j.getOcrPages(), j.getBatchSize(),
                j.getRateLimitPerMin(), j.getErrorMessage(), parseTrace(j.getStageTrace()),
                j.getStartedAt(), j.getFinishedAt(), j.getDurationMs(), j.getCreatedAt());
    }

    public KnowledgeDtos.ChunkDto toDto(KnowledgeChunk c, String documentTitle) {
        return new KnowledgeDtos.ChunkDto(
                c.getId(), c.getDocumentId(), documentTitle, c.getParentChunkId(),
                c.getChunkLevel(), c.getChunkIndex(), c.getPageStart(), c.getPageEnd(),
                c.getTokenCount(), c.getChunkStrategy(), c.getContentType(),
                c.getContent(), c.getContentHash(), VectorMath.DIM, c.getCreatedAt());
    }

    public static List<KnowledgeDtos.StageTraceEntry> parseTrace(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return MAPPER.readValue(json, new TypeReference<List<KnowledgeDtos.StageTraceEntry>>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    public static String writeTrace(List<KnowledgeDtos.StageTraceEntry> entries) {
        try {
            return MAPPER.writeValueAsString(entries);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }
}
