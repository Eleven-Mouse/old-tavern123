package co.yixiang.yshop.module.store.api.setting;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;

/** 门店本地时间的营业日边界，起始时刻归新营业日。 */
public record BusinessDayRule(String startTime) {
    public static final String DEFAULT_START_TIME = "06:00";

    public BusinessDayRule {
        if (startTime == null || !startTime.matches("([01]\\d|2[0-3]):[0-5]\\d")) {
            throw new IllegalArgumentException("营业日分界时间格式应为 HH:mm");
        }
    }

    public LocalDate dateOf(LocalDateTime time) {
        Objects.requireNonNull(time, "出品时间不能为空");
        return time.toLocalTime().isBefore(LocalTime.parse(startTime)) ? time.toLocalDate().minusDays(1) : time.toLocalDate();
    }

    public LocalDateTime startsAt(LocalDate date) {
        return date.atTime(LocalTime.parse(startTime));
    }
}
