package com.xiaole.workbench.lottery.dto;

import com.xiaole.workbench.lottery.entity.LotteryEntry;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.OffsetDateTime;
import java.util.List;

/** 抽奖看板 REST DTO；响应字段名与移植源 lotteryShape 一致（camelCase）。 */
public final class LotteryDtos {
    private static final DateTimeFormatter ISO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    public static final List<String> PLATFORMS = List.of("x", "weibo", "other");
    public static final List<String> STATUSES = List.of("todo", "entered", "won", "lost", "skipped");

    /** 与源 lotteryShape 完全对应的响应对象。 */
    public record LotteryItem(
            Long id,
            String platform,
            String organizer,
            String title,
            String prize,
            Double prizeValue,
            String url,
            String requirements,
            String status,
            boolean starred,
            String drawAt,
            String deadlineAt,
            String enteredAt,
            String resultNote,
            String notes,
            String createdAt,
            String updatedAt) {
        public static LotteryItem from(LotteryEntry e) {
            return new LotteryItem(
                    e.getId(),
                    e.getPlatform(),
                    e.getOrganizer(),
                    e.getTitle(),
                    e.getPrize(),
                    e.getPrizeValue(),
                    e.getUrl(),
                    e.getRequirements(),
                    e.getStatus(),
                    e.isStarred(),
                    iso(e.getDrawAt()),
                    iso(e.getDeadlineAt()),
                    iso(e.getEnteredAt()),
                    e.getResultNote(),
                    e.getNotes(),
                    iso(e.getCreatedAt()),
                    iso(e.getUpdatedAt()));
        }
    }

    public record ItemResult(LotteryItem item) {}

    public record ListResult(List<LotteryItem> items) {}

    public record OkResult(boolean ok) {}

    public record SeedResult(int seeded, long total) {}

    /** addLottery / updateLottery 共用字段（与源 fields 一致）；缺省值由 Service 补齐。 */
    public record LotteryFields(
            String platform,
            String organizer,
            String title,
            String prize,
            Double prizeValue,
            String url,
            String requirements,
            String status,
            Boolean starred,
            String drawAt,
            String deadlineAt,
            String resultNote,
            String notes) {}

    public record StatusPatch(String status, String resultNote) {}

    public record StarPatch(Boolean starred) {}

    private LotteryDtos() {}

    public static String iso(LocalDateTime value) {
        return value == null ? null : ISO.format(value.atZone(ZoneOffset.UTC));
    }

    /** 与源 parseDate 同语义：空串或无法解析的日期返回 null。 */
    public static LocalDateTime parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.trim()).atZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(value.trim());
            } catch (DateTimeParseException ignored2) {
                return null;
            }
        }
    }
}
