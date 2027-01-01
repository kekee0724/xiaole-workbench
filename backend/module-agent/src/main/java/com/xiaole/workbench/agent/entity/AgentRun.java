package com.xiaole.workbench.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

/**
 * 一次智能代理运行记录，对应表 agent_runs。
 * 每次 POST /api/agent/ask 落一条；trace_json 存步骤数组 JSON
 * （每步 {step, kind, title, detail}），供前端时间线与两种模式对照。
 * 运行记录只增不改，故不继承带 updated_at 的 BaseEntity。
 */
@Entity
@Table(name = "agent_runs")
public class AgentRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    /** graph（图式 Agent）或 plain（普通 ChatClient 工具调用环）。 */
    @Column(name = "mode", nullable = false, length = 16)
    private String mode;

    @Column(name = "question", nullable = false, length = 500)
    private String question;

    /** 命中的公司名；列表问题与不匹配时为空。 */
    @Column(name = "matched_company", length = 100)
    private String matchedCompany;

    @Column(name = "answer", nullable = false, length = 2000)
    private String answer;

    @Column(name = "tool_calls", nullable = false)
    private int toolCalls;

    @Column(name = "trace_json", nullable = false, columnDefinition = "TEXT")
    private String traceJson;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getMatchedCompany() {
        return matchedCompany;
    }

    public void setMatchedCompany(String matchedCompany) {
        this.matchedCompany = matchedCompany;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public int getToolCalls() {
        return toolCalls;
    }

    public void setToolCalls(int toolCalls) {
        this.toolCalls = toolCalls;
    }

    public String getTraceJson() {
        return traceJson;
    }

    public void setTraceJson(String traceJson) {
        this.traceJson = traceJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
