package com.xiaole.workbench.outsourcing.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.xiaole.workbench.outsourcing.entity.OutsourcingRecord;
import java.time.LocalDateTime;
import java.util.List;

/** 外包看板 DTO：字段 camelCase，与移植源 recordShape 一致。 */
public final class OutsourcingDtos {

    private OutsourcingDtos() {}

    public record RecordOut(
            long id,
            String occurredDate,
            String occurredTime,
            String model,
            String taskType,
            String summary,
            String source,
            String status,
            String result,
            Boolean newSession,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {

        public static RecordOut from(OutsourcingRecord r) {
            return new RecordOut(
                    r.getId(),
                    r.getOccurredDate(),
                    r.getOccurredTime(),
                    r.getModel(),
                    r.getTaskType(),
                    r.getSummary(),
                    r.getSource(),
                    r.getStatus(),
                    r.getResult(),
                    r.getNewSession(),
                    r.getCreatedAt(),
                    r.getUpdatedAt());
        }
    }

    /**
     * 新增 / 部分更新共用入参。用 setter 记录字段是否出现，
     * 以便 PUT 区分「未传」与「显式传 null」（occurredTime / newSession 可空）。
     */
    public static class RecordInput {
        private String occurredDate;
        private String occurredTime;
        private String model;
        private String taskType;
        private String summary;
        private String source;
        private String status;
        private String result;
        private Boolean newSession;

        @JsonIgnore private boolean occurredDatePresent;
        @JsonIgnore private boolean occurredTimePresent;
        @JsonIgnore private boolean modelPresent;
        @JsonIgnore private boolean taskTypePresent;
        @JsonIgnore private boolean summaryPresent;
        @JsonIgnore private boolean sourcePresent;
        @JsonIgnore private boolean statusPresent;
        @JsonIgnore private boolean resultPresent;
        @JsonIgnore private boolean newSessionPresent;

        public String getOccurredDate() { return occurredDate; }
        public void setOccurredDate(String v) { this.occurredDate = v; this.occurredDatePresent = true; }
        public String getOccurredTime() { return occurredTime; }
        public void setOccurredTime(String v) { this.occurredTime = v; this.occurredTimePresent = true; }
        public String getModel() { return model; }
        public void setModel(String v) { this.model = v; this.modelPresent = true; }
        public String getTaskType() { return taskType; }
        public void setTaskType(String v) { this.taskType = v; this.taskTypePresent = true; }
        public String getSummary() { return summary; }
        public void setSummary(String v) { this.summary = v; this.summaryPresent = true; }
        public String getSource() { return source; }
        public void setSource(String v) { this.source = v; this.sourcePresent = true; }
        public String getStatus() { return status; }
        public void setStatus(String v) { this.status = v; this.statusPresent = true; }
        public String getResult() { return result; }
        public void setResult(String v) { this.result = v; this.resultPresent = true; }
        public Boolean getNewSession() { return newSession; }
        public void setNewSession(Boolean v) { this.newSession = v; this.newSessionPresent = true; }

        @JsonIgnore public boolean isOccurredDatePresent() { return occurredDatePresent; }
        @JsonIgnore public boolean isOccurredTimePresent() { return occurredTimePresent; }
        @JsonIgnore public boolean isModelPresent() { return modelPresent; }
        @JsonIgnore public boolean isTaskTypePresent() { return taskTypePresent; }
        @JsonIgnore public boolean isSummaryPresent() { return summaryPresent; }
        @JsonIgnore public boolean isSourcePresent() { return sourcePresent; }
        @JsonIgnore public boolean isStatusPresent() { return statusPresent; }
        @JsonIgnore public boolean isResultPresent() { return resultPresent; }
        @JsonIgnore public boolean isNewSessionPresent() { return newSessionPresent; }
    }

    public record ListResult(List<RecordOut> records) {}

    public record SeedResult(int seeded, long total) {}

    public record DeleteResult(boolean deleted, long id) {}

    /** 各模型计数与完成率；rate 为百分数整数，无已了结记录时为 null。 */
    public record ModelStat(
            String model, long today, long week, long total, long running, long done, long settled, Integer rate) {}

    public record TypeStat(String taskType, long count) {}

    /**
     * 总览：完成率 = 已完成 ÷ 已了结（已完成+失败+已弃用），进行中不进分母，
     * 与移植源前端 rate() 口径一致；本周以周一为一周开始（Asia/Shanghai）。
     */
    public record Overview(
            String todayDate,
            String weekStartDate,
            long today,
            long week,
            long total,
            long running,
            Integer overallRate,
            List<ModelStat> models,
            List<TypeStat> types,
            List<RecordOut> recent) {}
}
