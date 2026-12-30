package com.xiaole.workbench.vector.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 词表及文档频率 / 逆文档频率，对应表 vector_terms。 */
@Entity
@Table(name = "vector_terms")
public class VectorTerm {

    @Id
    @Column(name = "term", nullable = false, length = 64)
    private String term;

    @Column(name = "df", nullable = false)
    private int df;

    @Column(name = "idf", nullable = false)
    private double idf;

    public VectorTerm() {}

    public VectorTerm(String term, int df, double idf) {
        this.term = term;
        this.df = df;
        this.idf = idf;
    }

    public String getTerm() { return term; }
    public void setTerm(String term) { this.term = term; }

    public int getDf() { return df; }
    public void setDf(int df) { this.df = df; }

    public double getIdf() { return idf; }
    public void setIdf(double idf) { this.idf = idf; }
}
