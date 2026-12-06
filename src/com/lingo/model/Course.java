package com.lingo.model;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain entity representing a course at Lingo Language Center.
 * All invariants are enforced at construction and atomically during updates.
 */
public class Course implements Identifiable<String> {
    private static final Pattern COURSE_CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]+$");

    private final String courseCode;
    private String courseName;
    private Language language;
    private int level;
    private int totalSessions;
    private int minutesPerSession;
    private long tuitionFee;
    private int maxStudents;
    private CourseSchedule schedule;

    public Course(
            String courseCode,
            String courseName,
            Language language,
            int level,
            int totalSessions,
            int minutesPerSession,
            long tuitionFee,
            int maxStudents,
            CourseSchedule schedule,
            CenterPolicy policy) {
        CenterPolicy activePolicy = Objects.requireNonNull(policy, "CenterPolicy khong duoc null.");
        String normalizedCode = validateCourseCode(courseCode, activePolicy);
        validateMutableFields(
                courseName, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule, activePolicy
        );

        this.courseCode = normalizedCode;
        this.courseName = courseName.trim();
        this.language = language;
        this.level = level;
        this.totalSessions = totalSessions;
        this.minutesPerSession = minutesPerSession;
        this.tuitionFee = tuitionFee;
        this.maxStudents = maxStudents;
        this.schedule = schedule;
    }

    private static String validateCourseCode(String rawCode, CenterPolicy policy) {
        String code = TextSupport.safeTrim(rawCode).toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > policy.getMaxCourseCodeLength()) {
            throw new ValidationException(
                    "Ma khoa hoc phai tu 1 den " + policy.getMaxCourseCodeLength() + " ky tu: '" + rawCode + "'."
            );
        }
        if (!COURSE_CODE_PATTERN.matcher(code).matches()) {
            throw new ValidationException(
                    "Ma khoa hoc chi duoc chua chu, so, '-' hoac '_' (khong khoang trang): '" + rawCode + "'."
            );
        }
        return code;
    }

    private static void validateMutableFields(
            String courseName,
            Language language,
            int level,
            int totalSessions,
            int minutesPerSession,
            long tuitionFee,
            int maxStudents,
            CourseSchedule schedule,
            CenterPolicy policy) {
        if (TextSupport.safeTrim(courseName).isEmpty()) {
            throw new ValidationException("Ten khoa hoc khong duoc de trong.");
        }
        if (language == null) {
            throw new ValidationException("Ngon ngu khoa hoc khong duoc de trong.");
        }
        language.validateLevel(level);
        if (totalSessions < 1) {
            throw new ValidationException("So buoi hoc phai >= 1, nhan duoc: " + totalSessions);
        }
        if (minutesPerSession < policy.getMinMinutesPerSession()
                || minutesPerSession > policy.getMaxMinutesPerSession()) {
            throw new ValidationException(
                    "So phut moi buoi phai trong khoang " + policy.getMinMinutesPerSession()
                            + ".." + policy.getMaxMinutesPerSession() + " phut, nhan duoc: " + minutesPerSession
            );
        }
        if (tuitionFee < policy.getMinTuitionFee() || tuitionFee > policy.getMaxTuitionFee()) {
            throw new ValidationException(
                    "Hoc phi phai trong khoang " + policy.getMinTuitionFee()
                            + ".." + policy.getMaxTuitionFee() + " VND (khong duoc am), nhan duoc: " + tuitionFee
            );
        }
        if (maxStudents < policy.getMinStudentsPerCourse()
                || maxStudents > policy.getMaxStudentsPerCourse()) {
            throw new ValidationException(
                    "Si so toi da cua khoa phai trong khoang " + policy.getMinStudentsPerCourse()
                            + ".." + policy.getMaxStudentsPerCourse() + " hoc vien, nhan duoc: " + maxStudents
            );
        }
        if (schedule == null) {
            throw new ValidationException("Lich hoc (thu, ngay khai giang, gio hoc) khong duoc de trong.");
        }
    }

    /**
     * Atomically validates all fields before mutating any attribute so failed updates leave no partial state.
     */
    public void updateAll(
            String courseName,
            Language language,
            int level,
            int totalSessions,
            int minutesPerSession,
            long tuitionFee,
            int maxStudents,
            CourseSchedule schedule,
            CenterPolicy policy) {
        CenterPolicy activePolicy = Objects.requireNonNull(policy, "CenterPolicy khong duoc null.");
        validateMutableFields(
                courseName, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule, activePolicy
        );
        this.courseName = courseName.trim();
        this.language = language;
        this.level = level;
        this.totalSessions = totalSessions;
        this.minutesPerSession = minutesPerSession;
        this.tuitionFee = tuitionFee;
        this.maxStudents = maxStudents;
        this.schedule = schedule;
    }

    @Override
    public String getId() {
        return courseCode;
    }

    public String getCourseCode() {
        return courseCode;
    }

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        if (TextSupport.safeTrim(courseName).isEmpty()) {
            throw new ValidationException("Ten khoa hoc khong duoc de trong.");
        }
        this.courseName = courseName.trim();
    }

    public Language getLanguage() {
        return language;
    }

    public void setLanguage(Language language) {
        if (language == null) {
            throw new ValidationException("Ngon ngu khoa hoc khong duoc de trong.");
        }
        language.validateLevel(this.level);
        this.language = language;
    }

    public int getLevel() {
        return level;
    }

    public String getLevelCode() {
        return language.getLevelCode(level);
    }

    public String getLevelLabel() {
        return language.getLevelLabel(level);
    }

    public void setLevel(int level) {
        this.language.validateLevel(level);
        this.level = level;
    }

    public int getTotalSessions() {
        return totalSessions;
    }

    public void setTotalSessions(int totalSessions) {
        if (totalSessions < 1) {
            throw new ValidationException("So buoi hoc phai >= 1.");
        }
        this.totalSessions = totalSessions;
    }

    public int getMinutesPerSession() {
        return minutesPerSession;
    }

    public void setMinutesPerSession(int minutesPerSession, CenterPolicy policy) {
        if (minutesPerSession < policy.getMinMinutesPerSession()
                || minutesPerSession > policy.getMaxMinutesPerSession()) {
            throw new ValidationException(
                    "So phut moi buoi phai trong khoang " + policy.getMinMinutesPerSession()
                            + ".." + policy.getMaxMinutesPerSession() + " phut."
            );
        }
        this.minutesPerSession = minutesPerSession;
    }

    public long getTuitionFee() {
        return tuitionFee;
    }

    public void setTuitionFee(long tuitionFee, CenterPolicy policy) {
        if (tuitionFee < policy.getMinTuitionFee() || tuitionFee > policy.getMaxTuitionFee()) {
            throw new ValidationException(
                    "Hoc phi phai trong khoang " + policy.getMinTuitionFee()
                            + ".." + policy.getMaxTuitionFee() + " VND."
            );
        }
        this.tuitionFee = tuitionFee;
    }

    public int getMaxStudents() {
        return maxStudents;
    }

    public void setMaxStudents(int maxStudents, CenterPolicy policy) {
        if (maxStudents < policy.getMinStudentsPerCourse()
                || maxStudents > policy.getMaxStudentsPerCourse()) {
            throw new ValidationException(
                    "Si so toi da phai trong khoang " + policy.getMinStudentsPerCourse()
                            + ".." + policy.getMaxStudentsPerCourse() + " hoc vien."
            );
        }
        this.maxStudents = maxStudents;
    }

    public CourseSchedule getSchedule() {
        return schedule;
    }

    public void setSchedule(CourseSchedule schedule) {
        if (schedule == null) {
            throw new ValidationException("Lich hoc khong duoc de trong.");
        }
        this.schedule = schedule;
    }

    public double getTotalHours() {
        return (totalSessions * (double) minutesPerSession) / 60.0;
    }

    public String toAuditString() {
        return String.format(
                Locale.ROOT,
                "code=%s, name='%s', lang=%s, level=%d(%s), sessions=%d, min=%d, hours=%.2f, fee=%d, max=%d, schedule='%s'",
                courseCode, courseName, language.getDisplayName(), level, getLevelCode(),
                totalSessions, minutesPerSession, getTotalHours(), tuitionFee,
                maxStudents, schedule.formatSummary(minutesPerSession)
        );
    }
}
