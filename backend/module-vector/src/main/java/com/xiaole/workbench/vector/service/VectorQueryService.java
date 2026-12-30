package com.xiaole.workbench.vector.service;

import com.xiaole.workbench.vector.dto.VectorDtos.CompanyCount;
import com.xiaole.workbench.vector.dto.VectorDtos.ConversationSummary;
import com.xiaole.workbench.vector.dto.VectorDtos.DocOut;
import com.xiaole.workbench.vector.dto.VectorDtos.OverviewResult;
import com.xiaole.workbench.vector.dto.VectorDtos.SearchHit;
import com.xiaole.workbench.vector.dto.VectorDtos.SearchResult;
import com.xiaole.workbench.vector.dto.VectorDtos.SenderCount;
import com.xiaole.workbench.vector.dto.VectorDtos.SourceCount;
import com.xiaole.workbench.vector.dto.VectorDtos.TopTerm;
import com.xiaole.workbench.vector.entity.VectorDoc;
import com.xiaole.workbench.vector.entity.VectorPosting;
import com.xiaole.workbench.vector.entity.VectorTerm;
import com.xiaole.workbench.vector.repository.VectorDocRepository;
import com.xiaole.workbench.vector.repository.VectorPostingRepository;
import com.xiaole.workbench.vector.repository.VectorTermRepository;
import com.xiaole.workbench.vector.support.VectorText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/** 概览统计与 TF-IDF 余弦检索，逻辑与移植源 getOverview / searchDocs 一致。 */
@Service
public class VectorQueryService {
    private final VectorDocRepository docRepo;
    private final VectorTermRepository termRepo;
    private final VectorPostingRepository postingRepo;
    private final VectorIndexService indexService;
    private final VectorSeedService seedService;

    public VectorQueryService(
            VectorDocRepository docRepo,
            VectorTermRepository termRepo,
            VectorPostingRepository postingRepo,
            VectorIndexService indexService,
            VectorSeedService seedService) {
        this.docRepo = docRepo;
        this.termRepo = termRepo;
        this.postingRepo = postingRepo;
        this.indexService = indexService;
        this.seedService = seedService;
    }

    public OverviewResult overview() {
        // 空表时自动灌入演示数据（与既有模块风格一致）；POST /api/vector/seed 亦可手动调用。
        if (indexService.isEmpty()) seedService.seedIfEmpty();
        List<VectorDoc> all = docRepo.findAllByOrderByTsDescIdDesc();
        Map<String, Integer> bySource = new LinkedHashMap<>();
        Map<String, Integer> bySender = new LinkedHashMap<>();
        Map<String, Integer> byCompany = new LinkedHashMap<>();
        Map<String, List<VectorDoc>> convMap = new LinkedHashMap<>();
        for (VectorDoc r : all) {
            String src = r.getSource() == null ? "未知来源" : r.getSource();
            bySource.merge(src, 1, Integer::sum);
            bySender.merge(r.getSender() == null ? "未知" : r.getSender(), 1, Integer::sum);
            if (r.getCompany() != null) byCompany.merge(r.getCompany(), 1, Integer::sum);
            if (r.getConversationId() != null) {
                convMap.computeIfAbsent(r.getConversationId(), k -> new ArrayList<>()).add(r);
            }
        }
        List<String> tsList = all.stream().map(VectorDoc::getTs).filter(t -> t != null).sorted().toList();
        List<TopTerm> topTerms = termRepo.findTop300ByOrderByDfDescTermAsc().stream()
                .filter(t -> t.getTerm().length() >= 2 && !t.getTerm().matches("^[0-9:.\\-]+$"))
                .limit(36)
                .map(t -> new TopTerm(t.getTerm(), t.getDf()))
                .toList();

        List<ConversationSummary> conversations = convMap.entrySet().stream()
                .map(e -> {
                    List<VectorDoc> rows = e.getValue();
                    VectorDoc first = rows.get(0);
                    String jd = rows.stream().map(VectorDoc::getJd).filter(j -> j != null).findFirst().orElse(null);
                    String lastTs = rows.stream().map(VectorDoc::getTs).filter(t -> t != null)
                            .max(String::compareTo).orElse(null);
                    return new ConversationSummary(e.getKey(), first.getCompany(), first.getContact(),
                            first.getJobTitle(), first.getCity(), first.getSalary(), jd, rows.size(), lastTs);
                })
                .sorted(Comparator
                        .comparing((ConversationSummary c) -> c.lastTs() == null ? "" : c.lastTs()).reversed()
                        .thenComparing(Comparator.comparingInt(ConversationSummary::count).reversed()))
                .limit(60)
                .toList();

        List<SourceCount> sources = bySource.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(e -> new SourceCount(e.getKey(), e.getValue())).toList();
        List<SenderCount> senders = bySender.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(e -> new SenderCount(e.getKey(), e.getValue())).toList();
        List<CompanyCount> companyList = byCompany.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(60)
                .map(e -> new CompanyCount(e.getKey(), e.getValue())).toList();

        int chatCount = (int) all.stream().filter(r ->
                "them".equals(r.getSender()) || "me".equals(r.getSender()) || "system".equals(r.getSender())).count();
        int logCount = (int) all.stream().filter(r -> "log".equals(r.getSender())).count();
        List<DocOut> recent = all.stream().limit(30).map(DocOut::from).toList();

        return new OverviewResult(
                all.size(),
                convMap.size(),
                byCompany.size(),
                (int) termRepo.count(),
                chatCount,
                logCount,
                tsList.isEmpty() ? null : tsList.get(0),
                tsList.isEmpty() ? null : tsList.get(tsList.size() - 1),
                sources,
                senders,
                companyList,
                conversations,
                topTerms,
                recent,
                indexService.getMeta("last_ingest_at"),
                null // 开源版无 requestSync，syncRequestedAt 恒为 null
        );
    }

    public SearchResult search(String query, String company, String sender, String since,
                               String conversationId, int limit) {
        VectorIndexService.checkLen("query", query, 200);
        VectorIndexService.checkLen("company", company, 200);
        VectorIndexService.checkLen("sender", sender, 30);
        VectorIndexService.checkLen("since", since, 20);
        VectorIndexService.checkLen("conversationId", conversationId, 300);
        if (limit < 1 || limit > 200) throw new IllegalArgumentException("limit 范围 1..200");

        if (indexService.isEmpty()) seedService.seedIfEmpty();
        List<VectorDoc> all = docRepo.findAll();
        String q = query == null ? "" : query.trim();
        String co = company == null ? "" : company;
        String se = sender == null ? "" : sender;
        String si = since == null ? "" : since;
        String cid = conversationId == null ? "" : conversationId;

        List<VectorDoc> allowed = all.stream().filter(r ->
                (co.isEmpty() || (r.getCompany() != null && r.getCompany().contains(co)))
                        && (se.isEmpty() || se.equals(r.getSender()))
                        && (si.isEmpty() || (r.getTs() != null && r.getTs().compareTo(si) >= 0))
                        && (cid.isEmpty() || cid.equals(r.getConversationId()))).toList();

        if (q.isEmpty()) {
            List<SearchHit> recent = allowed.stream()
                    .sorted(Comparator
                            .comparing((VectorDoc r) -> r.getTs() == null ? "" : r.getTs()).reversed()
                            .thenComparing(Comparator.comparing(VectorDoc::getId).reversed()))
                    .limit(limit)
                    .map(r -> new SearchHit(0.0, DocOut.from(r)))
                    .toList();
            return new SearchResult(recent, List.of(), List.of());
        }

        Map<String, Integer> qtf = VectorText.termFreq(q);
        List<String> qTerms = new ArrayList<>(qtf.keySet());
        Map<String, Double> idf = new HashMap<>();
        if (!qTerms.isEmpty()) {
            for (VectorTerm t : termRepo.findByTermIn(qTerms)) {
                idf.put(t.getTerm(), t.getIdf());
            }
        }
        Map<String, Double> qvec = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : qtf.entrySet()) {
            if (idf.containsKey(e.getKey())) {
                qvec.put(e.getKey(), (1 + Math.log(e.getValue())) * idf.get(e.getKey()));
            }
        }
        if (qvec.isEmpty()) {
            return new SearchResult(List.of(), qTerms, List.of());
        }
        double norm = Math.sqrt(qvec.values().stream().mapToDouble(v -> v * v).sum());
        if (norm == 0) norm = 1;
        for (Map.Entry<String, Double> e : qvec.entrySet()) {
            e.setValue(e.getValue() / norm);
        }
        Map<Long, Double> scores = new HashMap<>();
        for (VectorPosting p : postingRepo.findByTermIn(qvec.keySet())) {
            double add = qvec.getOrDefault(p.getTerm(), 0.0) * p.getW();
            scores.merge(p.getDocId(), add, Double::sum);
        }
        Set<Long> allowedIds = allowed.stream().map(VectorDoc::getId).collect(java.util.stream.Collectors.toSet());
        Map<Long, VectorDoc> byId = new HashMap<>();
        for (VectorDoc r : all) byId.put(r.getId(), r);

        List<SearchHit> hits = scores.entrySet().stream()
                .filter(e -> allowedIds.contains(e.getKey()))
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                .limit(limit)
                .map(e -> {
                    VectorDoc doc = byId.get(e.getKey());
                    return doc == null ? null : new SearchHit(Math.round(e.getValue() * 1000) / 1000.0, DocOut.from(doc));
                })
                .filter(h -> h != null)
                .toList();
        return new SearchResult(hits, qTerms, new ArrayList<>(qvec.keySet()));
    }
}
