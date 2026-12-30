package com.xiaole.workbench.vector.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.xiaole.workbench.vector.entity.VectorDoc;
import java.util.List;

/** 向量看板 REST DTO：响应字段 camelCase 与移植源 actions.ts 保持一致。 */
public final class VectorDtos {
    private VectorDtos() {}

    /** 入库输入，兼容移植源的 conversation_id / job_title 蛇形字段。 */
    public record DocInput(
            String source,
            @JsonAlias("conversation_id") String conversationId,
            String company,
            String contact,
            @JsonAlias("job_title") String jobTitle,
            String city,
            String salary,
            String jd,
            String sender,
            String ts,
            String text) {}

    public record DocOut(
            Long id,
            String source,
            String conversationId,
            String company,
            String contact,
            String jobTitle,
            String city,
            String salary,
            String jd,
            String sender,
            String ts,
            String text) {
        public static DocOut from(VectorDoc r) {
            return new DocOut(r.getId(), r.getSource(), r.getConversationId(), r.getCompany(),
                    r.getContact(), r.getJobTitle(), r.getCity(), r.getSalary(), r.getJd(),
                    r.getSender(), r.getTs(), r.getText());
        }
    }

    public record SourceCount(String source, int count) {}
    public record SenderCount(String sender, int count) {}
    public record CompanyCount(String company, int count) {}
    public record TopTerm(String term, int df) {}

    public record ConversationSummary(
            String conversationId,
            String company,
            String contact,
            String jobTitle,
            String city,
            String salary,
            String jd,
            int count,
            String lastTs) {}

    public record OverviewResult(
            int total,
            int conversations,
            int companies,
            int vocab,
            int chatCount,
            int logCount,
            String tsFrom,
            String tsTo,
            List<SourceCount> sources,
            List<SenderCount> senders,
            List<CompanyCount> companyList,
            List<ConversationSummary> conversationList,
            List<TopTerm> topTerms,
            List<DocOut> recent,
            String lastIngestAt,
            String syncRequestedAt) {}

    public record SearchHit(double score, DocOut doc) {}
    public record SearchResult(List<SearchHit> results, List<String> queryTerms, List<String> matchedTerms) {}

    public record DocsRequest(List<DocInput> docs, String sourceLabel) {}
    public record IngestTextRequest(String text, String sourceLabel) {}
    public record JdRequest(String jd) {}

    public record IngestResult(int added, int total, int vocab) {}
    public record ImportResult(int added, int total, int vocab, int parsed) {}
    public record UpdateResult(int updated) {}
    public record RebuildResult(int total, int vocab) {}
    public record SeedResult(int seeded, int total, int vocab) {}
}
