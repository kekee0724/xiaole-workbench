package com.xiaole.workbench.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xiaole.workbench.agent.entity.AgentApplication;
import com.xiaole.workbench.agent.entity.AgentRun;
import java.time.LocalDateTime;
import java.util.List;

/** 智能代理 DTO：字段 camelCase，统一 common.ApiResponse 包装。 */
public final class AgentDtos {

    private AgentDtos() {}

    public record ApplicationOut(
            long id,
            String company,
            String role,
            String status,
            String nextStep,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        public static ApplicationOut from(AgentApplication a) {
            return new ApplicationOut(
                    a.getId(),
                    a.getCompany(),
                    a.getRole(),
                    a.getStatus(),
                    a.getNextStep(),
                    a.getCreatedAt(),
                    a.getUpdatedAt());
        }
    }

    /**
     * 新增 / 部分更新共用入参。用 setter 记录字段是否出现，
     * 以便 PUT 区分「未传」与「显式传空」。
     */
    public static class ApplicationInput {
        private String company;
        private String role;
        private String status;
        private String nextStep;

        @JsonIgnore private boolean companyPresent;
        @JsonIgnore private boolean rolePresent;
        @JsonIgnore private boolean statusPresent;
        @JsonIgnore private boolean nextStepPresent;

        public String getCompany() { return company; }
        public void setCompany(String v) { this.company = v; this.companyPresent = true; }
        public String getRole() { return role; }
        public void setRole(String v) { this.role = v; this.rolePresent = true; }
        public String getStatus() { return status; }
        public void setStatus(String v) { this.status = v; this.statusPresent = true; }
        public String getNextStep() { return nextStep; }
        public void setNextStep(String v) { this.nextStep = v; this.nextStepPresent = true; }

        @JsonIgnore public boolean isCompanyPresent() { return companyPresent; }
        @JsonIgnore public boolean isRolePresent() { return rolePresent; }
        @JsonIgnore public boolean isStatusPresent() { return statusPresent; }
        @JsonIgnore public boolean isNextStepPresent() { return nextStepPresent; }
    }

    /** trace 的一步：kind 为 model（脚本模型决策）/ tool（工具执行）/ final（生成答复）。 */
    public record TraceStep(int step, String kind, String title, String detail) {}

    public record RunOut(
            long id,
            String mode,
            String question,
            String matchedCompany,
            String answer,
            int toolCalls,
            List<TraceStep> trace,
            LocalDateTime createdAt) {

        public static RunOut from(AgentRun r, List<TraceStep> trace) {
            return new RunOut(
                    r.getId(),
                    r.getMode(),
                    r.getQuestion(),
                    r.getMatchedCompany(),
                    r.getAnswer(),
                    r.getToolCalls(),
                    trace,
                    r.getCreatedAt());
        }
    }

    /** 提问入参：mode 可空，默认 graph，只允许 graph / plain。 */
    public record AskInput(String question, String mode) {}

    public record AskResult(RunOut run, String answer, int toolCalls, String matchedCompany) {}

    public record ToolInfo(String name, String description, String parameters) {}

    public record ModeInfo(String mode, String title, String description) {}

    /**
     * 总览统计与工具 / 模式对照说明。
     * matchedRuns 为命中具体公司的运行数（matchedCompany 非空）。
     */
    public record Overview(
            long applicationCount,
            long runCount,
            long graphRuns,
            long plainRuns,
            long totalToolCalls,
            long matchedRuns,
            List<ToolInfo> tools,
            List<ModeInfo> modes) {}

    public record ApplicationsResult(List<ApplicationOut> applications) {}

    public record RunsResult(List<RunOut> runs) {}

    public record SeedResult(int seeded, long total) {}

    public record DeleteResult(boolean deleted, long id) {}
}
