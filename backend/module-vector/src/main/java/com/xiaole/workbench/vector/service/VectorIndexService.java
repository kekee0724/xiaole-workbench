package com.xiaole.workbench.vector.service;

import com.xiaole.workbench.vector.dto.VectorDtos.DocInput;
import com.xiaole.workbench.vector.dto.VectorDtos.IngestResult;
import com.xiaole.workbench.vector.dto.VectorDtos.RebuildResult;
import com.xiaole.workbench.vector.dto.VectorDtos.UpdateResult;
import com.xiaole.workbench.vector.entity.VectorDoc;
import com.xiaole.workbench.vector.entity.VectorMeta;
import com.xiaole.workbench.vector.entity.VectorPosting;
import com.xiaole.workbench.vector.entity.VectorTerm;
import com.xiaole.workbench.vector.repository.VectorDocRepository;
import com.xiaole.workbench.vector.repository.VectorMetaRepository;
import com.xiaole.workbench.vector.repository.VectorPostingRepository;
import com.xiaole.workbench.vector.repository.VectorTermRepository;
import com.xiaole.workbench.vector.support.VectorText;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 入库脱敏、cyrb53 哈希去重、全量 TF-IDF 重建、JD 更新与删除。 */
@Service
public class VectorIndexService {
    private final VectorDocRepository docRepo;
    private final VectorTermRepository termRepo;
    private final VectorPostingRepository postingRepo;
    private final VectorMetaRepository metaRepo;
    private final EntityManager entityManager;

    public VectorIndexService(
            VectorDocRepository docRepo,
            VectorTermRepository termRepo,
            VectorPostingRepository postingRepo,
            VectorMetaRepository metaRepo,
            EntityManager entityManager) {
        this.docRepo = docRepo;
        this.termRepo = termRepo;
        this.postingRepo = postingRepo;
        this.metaRepo = metaRepo;
        this.entityManager = entityManager;
    }

    /** 字段长度校验，与移植源 docInputSchema 一致。 */
    public static void validate(DocInput d) {
        if (d == null) throw new IllegalArgumentException("docs 中不能包含空记录");
        checkLen("source", d.source(), 200);
        checkLen("conversation_id", d.conversationId(), 300);
        checkLen("company", d.company(), 200);
        checkLen("contact", d.contact(), 200);
        checkLen("job_title", d.jobTitle(), 300);
        checkLen("city", d.city(), 100);
        checkLen("salary", d.salary(), 100);
        checkLen("jd", d.jd(), 20000);
        checkLen("sender", d.sender(), 30);
        checkLen("ts", d.ts(), 40);
        if (d.text() == null || d.text().length() < 1 || d.text().length() > 20000) {
            throw new IllegalArgumentException("text 必填，长度 1..20000");
        }
    }

    public static void checkLen(String field, String value, int max) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(field + " 长度不能超过 " + max);
        }
    }

    /** 入库一批记录：脱敏 + 去重（重复只补 JD）+ 重建索引，返回 {added,total,vocab}。 */
    @Transactional
    public IngestResult ingest(List<DocInput> inputs, String defaultSource) {
        if (inputs == null || inputs.isEmpty()) {
            RebuildResult r = rebuild();
            return new IngestResult(0, r.total(), r.vocab());
        }
        if (inputs.size() > 500) {
            throw new IllegalArgumentException("docs 一次最多 500 条");
        }
        int added = 0;
        for (DocInput d : inputs) {
            validate(d);
            String text = VectorText.redact(d.text().trim());
            if (text.isEmpty()) continue;
            String head = String.join(" ",
                    nvl(d.company()), nvl(d.contact()), nvl(d.jobTitle()), nvl(d.city()), nvl(d.salary()));
            Map<String, Integer> tf = VectorText.termFreq(head + " " + text);
            String key = nvl(d.conversationId()) + "|" + nvl(d.ts()) + "|" + nvl(d.sender()) + "|" + text;
            String hash = VectorText.hashKey(key);
            String jd = d.jd() != null && !d.jd().trim().isEmpty()
                    ? nvl(VectorText.redact(d.jd().trim()))
                    : null;
            Optional<VectorDoc> existing = docRepo.findByHash(hash);
            if (existing.isPresent()) {
                VectorDoc row = existing.get();
                if (jd != null && !jd.equals(row.getJd())) {
                    row.setJd(jd);
                    docRepo.save(row);
                }
                continue;
            }
            VectorDoc doc = new VectorDoc();
            doc.setHash(hash);
            doc.setSource(d.source() != null ? d.source() : defaultSource);
            doc.setConversationId(d.conversationId());
            doc.setCompany(d.company());
            doc.setContact(d.contact());
            doc.setJobTitle(d.jobTitle());
            doc.setCity(d.city());
            doc.setSalary(d.salary());
            doc.setJd(jd);
            doc.setSender(d.sender());
            doc.setTs(d.ts());
            doc.setText(text);
            doc.setTf(VectorText.writeTf(tf));
            doc.setIngestedAt(LocalDateTime.now());
            docRepo.save(doc);
            added++;
        }
        RebuildResult r = rebuild();
        setMeta("last_ingest_at", Instant.now().toString());
        return new IngestResult(added, r.total(), r.vocab());
    }

    /** 全量重算 IDF 与 L2 归一化权重，写回 vector_terms / vector_postings。 */
    @Transactional
    public RebuildResult rebuild() {
        List<VectorDoc> docs = docRepo.findAll();
        Map<String, Integer> df = new LinkedHashMap<>();
        Map<Long, Map<String, Integer>> tfs = new LinkedHashMap<>();
        for (VectorDoc doc : docs) {
            Map<String, Integer> tf = VectorText.readTf(doc.getTf());
            tfs.put(doc.getId(), tf);
            for (String term : tf.keySet()) {
                df.merge(term, 1, Integer::sum);
            }
        }
        double n = Math.max(docs.size(), 1);
        Map<String, Double> idf = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : df.entrySet()) {
            idf.put(e.getKey(), Math.log((n + 1) / (e.getValue() + 0.5)) + 1);
        }
        termRepo.deleteAllInBatch();
        postingRepo.deleteAllInBatch();
        entityManager.flush();

        List<VectorTerm> termRows = new ArrayList<>(df.size());
        for (Map.Entry<String, Integer> e : df.entrySet()) {
            termRows.add(new VectorTerm(e.getKey(), e.getValue(), idf.get(e.getKey())));
        }
        for (int i = 0; i < termRows.size(); i += 400) {
            for (VectorTerm row : termRows.subList(i, Math.min(i + 400, termRows.size()))) {
                entityManager.persist(row);
            }
            entityManager.flush();
            entityManager.clear();
        }

        List<VectorPosting> postRows = new ArrayList<>();
        for (Map.Entry<Long, Map<String, Integer>> e : tfs.entrySet()) {
            Long docId = e.getKey();
            List<Map.Entry<String, Double>> vec = new ArrayList<>();
            for (Map.Entry<String, Integer> tf : e.getValue().entrySet()) {
                double weight = (1 + Math.log(tf.getValue())) * idf.getOrDefault(tf.getKey(), 1.0);
                vec.add(Map.entry(tf.getKey(), weight));
            }
            double norm = Math.sqrt(vec.stream().mapToDouble(x -> x.getValue() * x.getValue()).sum());
            if (norm == 0) norm = 1;
            for (Map.Entry<String, Double> p : vec) {
                postRows.add(new VectorPosting(p.getKey(), docId, p.getValue() / norm));
            }
        }
        for (int i = 0; i < postRows.size(); i += 400) {
            for (VectorPosting row : postRows.subList(i, Math.min(i + 400, postRows.size()))) {
                entityManager.persist(row);
            }
            entityManager.flush();
            entityManager.clear();
        }
        setMeta("rebuilt_at", Instant.now().toString());
        return new RebuildResult(docs.size(), df.size());
    }

    /** 给会话补录/修改/清除 JD（空串清除），写到该会话全部消息上。 */
    @Transactional
    public UpdateResult updateConversationJd(String conversationId, String jd) {
        if (conversationId == null || conversationId.trim().isEmpty() || conversationId.length() > 300) {
            throw new IllegalArgumentException("conversationId 必填，长度 1..300");
        }
        checkLen("jd", jd, 20000);
        String clean = jd != null && !jd.trim().isEmpty() ? VectorText.redact(jd.trim()) : null;
        List<VectorDoc> docs = docRepo.findAll().stream()
                .filter(d -> conversationId.equals(d.getConversationId()))
                .toList();
        for (VectorDoc doc : docs) {
            doc.setJd(clean);
        }
        docRepo.saveAll(docs);
        return new UpdateResult(docs.size());
    }

    /** 删除一条记录并重建索引。 */
    @Transactional
    public RebuildResult deleteDoc(long id) {
        docRepo.deleteById(id);
        docRepo.flush();
        return rebuild();
    }

    public String getMeta(String k) {
        return metaRepo.findById(k).map(VectorMeta::getV).orElse(null);
    }

    public void setMeta(String k, String v) {
        metaRepo.save(new VectorMeta(k, v));
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    /** import-text 解析出的 JSON 对象也走同一套校验键名映射。 */
    public static DocInput fromJsonMap(Map<String, Object> o) {
        Object text = o.get("text");
        String str = text == null ? "" : String.valueOf(text);
        return new DocInput(
                str(o, "source"),
                first(o, "conversation_id", "conversationId"),
                str(o, "company"),
                str(o, "contact"),
                first(o, "job_title", "jobTitle"),
                str(o, "city"),
                str(o, "salary"),
                first(o, "jd", "job_description", "description"),
                str(o, "sender"),
                first(o, "ts", "timestamp"),
                str);
    }

    private static String str(Map<String, Object> o, String key) {
        Object v = o.get(key);
        return v instanceof String s ? s : null;
    }

    private static String first(Map<String, Object> o, String... keys) {
        for (String key : keys) {
            String v = str(o, key);
            if (v != null) return v;
        }
        return null;
    }

    /** 供 seed 去重用：判断是否空表。 */
    public boolean isEmpty() {
        return docRepo.count() == 0;
    }

    /** 供 seed 计算已入库条数。 */
    public long count() {
        return docRepo.count();
    }

    /** 供 seed 读取词表规模。 */
    public int vocabSize() {
        return (int) termRepo.count();
    }
}
