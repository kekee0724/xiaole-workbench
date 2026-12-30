package com.xiaole.workbench.vector.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 倒排索引：term 在 doc 上 L2 归一化后的 TF-IDF 权重，对应表 vector_postings。 */
@Entity
@Table(name = "vector_postings", uniqueConstraints = @UniqueConstraint(
        name = "uk_vector_postings_term_doc", columnNames = {"term", "doc_id"}))
public class VectorPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "term", nullable = false, length = 64)
    private String term;

    @Column(name = "doc_id", nullable = false)
    private Long docId;

    @Column(name = "w", nullable = false)
    private double w;

    public VectorPosting() {}

    public VectorPosting(String term, Long docId, double w) {
        this.term = term;
        this.docId = docId;
        this.w = w;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTerm() { return term; }
    public void setTerm(String term) { this.term = term; }

    public Long getDocId() { return docId; }
    public void setDocId(Long docId) { this.docId = docId; }

    public double getW() { return w; }
    public void setW(double w) { this.w = w; }
}
