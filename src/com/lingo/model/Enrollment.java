package com.lingo.model;

import com.lingo.exception.ValidationException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Objects;

/**
 * Association entity linking a Student and a Course in a Many-to-Many (N-M) relationship
 * while keeping Course and Student strictly decoupled.
 */
public final class Enrollment implements Identifiable<String> {
    public static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String enrollmentId;
    private final String courseCode;
    private final String studentId;
    private final LocalDateTime enrolledAt;

    public Enrollment(String courseCode, String studentId, LocalDateTime enrolledAt) {
        String normCourse = TextSupport.safeTrim(courseCode).toUpperCase(Locale.ROOT);
        String normStudent = TextSupport.safeTrim(studentId).toUpperCase(Locale.ROOT);
        if (normCourse.isEmpty()) {
            throw new ValidationException("Ma khoa hoc de ghi danh khong duoc de trong.");
        }
        if (normStudent.isEmpty()) {
            throw new ValidationException("Ma hoc vien de ghi danh khong duoc de trong.");
        }
        this.courseCode = normCourse;
        this.studentId = normStudent;
        this.enrollmentId = buildId(normCourse, normStudent);
        this.enrolledAt = enrolledAt == null ? LocalDateTime.now() : enrolledAt;
    }

    public static String buildId(String courseCode, String studentId) {
        return TextSupport.safeTrim(courseCode).toUpperCase(Locale.ROOT)
                + "::"
                + TextSupport.safeTrim(studentId).toUpperCase(Locale.ROOT);
    }

    public static LocalDateTime parseTimestamp(String raw) {
        String trimmed = TextSupport.safeTrim(raw);
        if (trimmed.isEmpty()) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(trimmed, TIMESTAMP_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new ValidationException("Thoi gian ghi danh khong hop le: '" + raw + "'.");
        }
    }

    @Override
    public String getId() {
        return enrollmentId;
    }

    public String getEnrollmentId() {
        return enrollmentId;
    }

    public String getCourseCode() {
        return courseCode;
    }

    public String getStudentId() {
        return studentId;
    }

    public LocalDateTime getEnrolledAt() {
        return enrolledAt;
    }

    public String formatEnrolledAt() {
        return enrolledAt.format(TIMESTAMP_FORMATTER);
    }

    public String toAuditString() {
        return "course=" + courseCode + ", student=" + studentId + ", enrolledAt=" + formatEnrolledAt();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Enrollment)) {
            return false;
        }
        Enrollment that = (Enrollment) o;
        return enrollmentId.equals(that.enrollmentId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(enrollmentId);
    }
}
