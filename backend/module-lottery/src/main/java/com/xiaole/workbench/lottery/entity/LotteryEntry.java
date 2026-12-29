package com.xiaole.workbench.lottery.entity;

import com.xiaole.workbench.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;

/** 一条抽奖记录，对应表 lottery_entries；字段与移植源 server/src/schema.ts 一致。 */
@Entity
@Table(name = "lottery_entries")
public class LotteryEntry extends BaseEntity {

    @Column(name = "platform", nullable = false, length = 16)
    private String platform = "weibo";

    @Column(name = "organizer", nullable = false, length = 120)
    private String organizer = "";

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "prize", nullable = false, length = 200)
    private String prize = "";

    @Column(name = "prize_value")
    private Double prizeValue;

    @Column(name = "url", nullable = false, length = 1000)
    private String url = "";

    @Column(name = "requirements", nullable = false, length = 300)
    private String requirements = "";

    @Column(name = "status", nullable = false, length = 20)
    private String status = "todo";

    @Column(name = "starred", nullable = false)
    private boolean starred = false;

    @Column(name = "draw_at")
    private LocalDateTime drawAt;

    @Column(name = "deadline_at")
    private LocalDateTime deadlineAt;

    @Column(name = "entered_at")
    private LocalDateTime enteredAt;

    @Column(name = "result_note", nullable = false, length = 500)
    private String resultNote = "";

    @Column(name = "notes", nullable = false, length = 1000)
    private String notes = "";

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getOrganizer() {
        return organizer;
    }

    public void setOrganizer(String organizer) {
        this.organizer = organizer;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPrize() {
        return prize;
    }

    public void setPrize(String prize) {
        this.prize = prize;
    }

    public Double getPrizeValue() {
        return prizeValue;
    }

    public void setPrizeValue(Double prizeValue) {
        this.prizeValue = prizeValue;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getRequirements() {
        return requirements;
    }

    public void setRequirements(String requirements) {
        this.requirements = requirements;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isStarred() {
        return starred;
    }

    public void setStarred(boolean starred) {
        this.starred = starred;
    }

    public LocalDateTime getDrawAt() {
        return drawAt;
    }

    public void setDrawAt(LocalDateTime drawAt) {
        this.drawAt = drawAt;
    }

    public LocalDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(LocalDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public LocalDateTime getEnteredAt() {
        return enteredAt;
    }

    public void setEnteredAt(LocalDateTime enteredAt) {
        this.enteredAt = enteredAt;
    }

    public String getResultNote() {
        return resultNote;
    }

    public void setResultNote(String resultNote) {
        this.resultNote = resultNote;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
