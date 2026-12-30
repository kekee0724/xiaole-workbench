package com.xiaole.workbench.vector.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 向量文档原文（入库前已脱敏），对应表 vector_docs；hash 唯一实现去重。 */
@Entity
@Table(name = "vector_docs")
public class VectorDoc {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hash", nullable = false, length = 64, unique = true)
    private String hash;

    @Column(name = "source", length = 200)
    private String source;

    @Column(name = "conversation_id", length = 300)
    private String conversationId;

    @Column(name = "company", length = 200)
    private String company;

    @Column(name = "contact", length = 200)
    private String contact;

    @Column(name = "job_title", length = 300)
    private String jobTitle;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "salary", length = 100)
    private String salary;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "jd", columnDefinition = "MEDIUMTEXT")
    private String jd;

    @Column(name = "sender", length = 30)
    private String sender;

    @Column(name = "ts", length = 40)
    private String ts;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "text", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String text;

    /** token -> 词频 的 JSON 字符串，rebuild 时重算 IDF 与归一化权重。 */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "tf", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String tf;

    @Column(name = "ingested_at", nullable = false)
    private LocalDateTime ingestedAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getHash() { return hash; }
    public void setHash(String hash) { this.hash = hash; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getConversationId() { return conversationId; }
    public void setConversationId(String conversationId) { this.conversationId = conversationId; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getContact() { return contact; }
    public void setContact(String contact) { this.contact = contact; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getSalary() { return salary; }
    public void setSalary(String salary) { this.salary = salary; }

    public String getJd() { return jd; }
    public void setJd(String jd) { this.jd = jd; }

    public String getSender() { return sender; }
    public void setSender(String sender) { this.sender = sender; }

    public String getTs() { return ts; }
    public void setTs(String ts) { this.ts = ts; }

    public String getText() { return text; }
    public void setText(String text) { this.text = text; }

    public String getTf() { return tf; }
    public void setTf(String tf) { this.tf = tf; }

    public LocalDateTime getIngestedAt() { return ingestedAt; }
    public void setIngestedAt(LocalDateTime ingestedAt) { this.ingestedAt = ingestedAt; }
}
