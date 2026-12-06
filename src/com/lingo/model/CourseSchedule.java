package com.lingo.model;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;

/**
 * Immutable value object representing a course schedule:
 * study days of week, start date (month/day/year), and start time.
 * Uses STRICT calendar resolution so invalid dates like 31/04/2026 or 29/02/2025 are rejected.
 */
public final class CourseSchedule {
    public static final DateTimeFormatter STRICT_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    public static final DateTimeFormatter DISPLAY_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/uuuu");
    public static final DateTimeFormatter STRICT_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("H:mm").withResolverStyle(ResolverStyle.STRICT);
    public static final DateTimeFormatter DISPLAY_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm");

    private final EnumSet<DayOfWeek> studyDays;
    private final LocalDate startDate;
    private final LocalTime startTime;

    public CourseSchedule(EnumSet<DayOfWeek> studyDays, LocalDate startDate, LocalTime startTime, CenterPolicy policy) {
        if (policy == null) {
            throw new ValidationException("CenterPolicy khong duoc rong.");
        }
        if (studyDays == null || studyDays.isEmpty()) {
            throw new ValidationException("Lich hoc phai co it nhat 1 thu trong tuan (VD: T2, T4, T6).");
        }
        if (startDate == null) {
            throw new ValidationException("Ngay khai giang khong duoc rong.");
        }
        int year = startDate.getYear();
        if (year < policy.getMinScheduleYear() || year > policy.getMaxScheduleYear()) {
            throw new ValidationException(
                    "Nam khai giang phai trong khoang " + policy.getMinScheduleYear()
                            + ".." + policy.getMaxScheduleYear() + "."
            );
        }
        if (startTime == null) {
            throw new ValidationException("Gio hoc khong duoc rong.");
        }
        this.studyDays = EnumSet.copyOf(studyDays);
        this.startDate = startDate;
        this.startTime = startTime;
    }

    public static CourseSchedule of(String daysText, String dateText, String timeText, CenterPolicy policy) {
        EnumSet<DayOfWeek> days = parseStudyDays(daysText);
        LocalDate date = parseStartDate(dateText, policy);
        LocalTime time = parseStartTime(timeText);
        return new CourseSchedule(days, date, time, policy);
    }

    public static EnumSet<DayOfWeek> parseStudyDays(String raw) {
        String trimmed = TextSupport.safeTrim(raw);
        if (trimmed.isEmpty()) {
            throw new ValidationException("Thu hoc khong duoc de trong (VD: T2, T4, T6 hoac CN).");
        }
        String[] parts = trimmed.split("[,;/\\-]+");
        EnumSet<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String part : parts) {
            String folded = TextSupport.fold(part);
            if (folded.isEmpty()) {
                throw new ValidationException("Dinh dang thu hoc khong hop le trong: '" + raw + "'.");
            }
            DayOfWeek single = tryMapDayToken(folded);
            if (single != null) {
                days.add(single);
                continue;
            }
            // Allow space-separated compact tokens such as "T2 T4 T6" when multi-word prefix isn't split mid-token.
            String[] subTokens = folded.split("\\s+");
            if (subTokens.length > 1) {
                for (String sub : subTokens) {
                    DayOfWeek mapped = tryMapDayToken(sub);
                    if (mapped == null) {
                        throw new ValidationException(
                                "Thu hoc khong hop le: '" + part.trim() + "'. Dung T2..T7 hoac CN."
                        );
                    }
                    days.add(mapped);
                }
            } else {
                throw new ValidationException(
                        "Thu hoc khong hop le: '" + part.trim() + "'. Dung T2..T7 hoac CN."
                );
            }
        }
        if (days.isEmpty()) {
            throw new ValidationException("Lich hoc phai co it nhat 1 thu trong tuan.");
        }
        return days;
    }

    private static DayOfWeek tryMapDayToken(String folded) {
        switch (folded) {
            case "t2":
            case "thu 2":
            case "thu hai":
            case "2":
            case "mon":
            case "monday":
                return DayOfWeek.MONDAY;
            case "t3":
            case "thu 3":
            case "thu ba":
            case "3":
            case "tue":
            case "tuesday":
                return DayOfWeek.TUESDAY;
            case "t4":
            case "thu 4":
            case "thu tu":
            case "4":
            case "wed":
            case "wednesday":
                return DayOfWeek.WEDNESDAY;
            case "t5":
            case "thu 5":
            case "thu nam":
            case "5":
            case "thu":
            case "thursday":
                return DayOfWeek.THURSDAY;
            case "t6":
            case "thu 6":
            case "thu sau":
            case "6":
            case "fri":
            case "friday":
                return DayOfWeek.FRIDAY;
            case "t7":
            case "thu 7":
            case "thu bay":
            case "7":
            case "sat":
            case "saturday":
                return DayOfWeek.SATURDAY;
            case "cn":
            case "chu nhat":
            case "sun":
            case "sunday":
                return DayOfWeek.SUNDAY;
            default:
                return null;
        }
    }

    public static LocalDate parseStartDate(String raw, CenterPolicy policy) {
        String trimmed = TextSupport.safeTrim(raw);
        if (trimmed.isEmpty()) {
            throw new ValidationException("Ngay khai giang khong duoc de trong (dinh dang dd/MM/yyyy).");
        }
        try {
            LocalDate date = LocalDate.parse(trimmed, STRICT_DATE_FORMATTER);
            if (policy != null) {
                int year = date.getYear();
                if (year < policy.getMinScheduleYear() || year > policy.getMaxScheduleYear()) {
                    throw new ValidationException(
                            "Nam khai giang phai trong khoang " + policy.getMinScheduleYear()
                                    + ".." + policy.getMaxScheduleYear() + "."
                    );
                }
            }
            return date;
        } catch (DateTimeParseException ex) {
            throw new ValidationException(
                    "Ngay thang khong hop le: '" + trimmed + "' (VD dung: 15/05/2026; ngay 31/04 hay 29/02 khong nhuan bi tu choi)."
            );
        }
    }

    public static LocalTime parseStartTime(String raw) {
        String trimmed = TextSupport.safeTrim(raw);
        if (trimmed.isEmpty()) {
            throw new ValidationException("Gio hoc khong duoc de trong (dinh dang HH:mm, VD 18:30).");
        }
        try {
            return LocalTime.parse(trimmed, STRICT_TIME_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new ValidationException(
                    "Gio hoc khong hop le: '" + trimmed + "' (dinh dang HH:mm tu 00:00 den 23:59)."
            );
        }
    }

    public EnumSet<DayOfWeek> getStudyDays() {
        return EnumSet.copyOf(studyDays);
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime(int minutesPerSession) {
        return startTime.plusMinutes(minutesPerSession);
    }

    public String formatStudyDays() {
        List<String> labels = new ArrayList<>();
        for (DayOfWeek day : studyDays) {
            labels.add(toVietnameseShortDay(day));
        }
        return String.join(", ", labels);
    }

    private static String toVietnameseShortDay(DayOfWeek day) {
        switch (day) {
            case MONDAY:
                return "T2";
            case TUESDAY:
                return "T3";
            case WEDNESDAY:
                return "T4";
            case THURSDAY:
                return "T5";
            case FRIDAY:
                return "T6";
            case SATURDAY:
                return "T7";
            case SUNDAY:
                return "CN";
            default:
                throw new IllegalStateException("Unexpected day: " + day);
        }
    }

    public String formatStartDate() {
        return startDate.format(DISPLAY_DATE_FORMATTER);
    }

    public String formatStartTime() {
        return startTime.format(DISPLAY_TIME_FORMATTER);
    }

    public String formatSummary(int minutesPerSession) {
        return formatStudyDays() + " | " + formatStartDate() + " | "
                + formatStartTime() + "-" + getEndTime(minutesPerSession).format(DISPLAY_TIME_FORMATTER);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof CourseSchedule)) {
            return false;
        }
        CourseSchedule that = (CourseSchedule) o;
        return studyDays.equals(that.studyDays)
                && startDate.equals(that.startDate)
                && startTime.equals(that.startTime);
    }

    @Override
    public int hashCode() {
        return Objects.hash(studyDays, startDate, startTime);
    }

    @Override
    public String toString() {
        return formatStudyDays() + " | " + formatStartDate() + " | " + formatStartTime();
    }
}
