package com.xiaole.workbench.vector.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 向量库元信息（rebuilt_at / last_ingest_at 等），对应表 vector_meta。 */
@Entity
@Table(name = "vector_meta")
public class VectorMeta {

    @Id
    @Column(name = "k", nullable = false, length = 80)
    private String k;

    @Column(name = "v", nullable = false, length = 500)
    private String v;

    public VectorMeta() {}

    public VectorMeta(String k, String v) {
        this.k = k;
        this.v = v;
    }

    public String getK() { return k; }
    public void setK(String k) { this.k = k; }

    public String getV() { return v; }
    public void setV(String v) { this.v = v; }
}
