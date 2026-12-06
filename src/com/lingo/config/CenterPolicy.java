package com.lingo.config;

import com.lingo.exception.ValidationException;

/**
 * Centralized immutable configuration of Lingo business rules and thresholds.
 * Updating thresholds here avoids scattering magic constants across models and services.
 */
public final class CenterPolicy {
    private final int maxCourseCodeLength;
    private final int minMinutesPerSession;
    private final int maxMinutesPerSession;
    private final int minStudentsPerCourse;
    private final int maxStudentsPerCourse;
    private final long minTuitionFee;
    private final long maxTuitionFee;
    private final int maxTotalCourses;
    private final int maxNoteLength;
    private final int minBirthYear;
    private final int minStudentAge;
    private final int minScheduleYear;
    private final int maxScheduleYear;

    public CenterPolicy(
            int maxCourseCodeLength,
            int minMinutesPerSession,
            int maxMinutesPerSession,
            int minStudentsPerCourse,
            int maxStudentsPerCourse,
            long minTuitionFee,
            long maxTuitionFee,
            int maxTotalCourses,
            int maxNoteLength,
            int minBirthYear,
            int minStudentAge,
            int minScheduleYear,
            int maxScheduleYear) {
        if (maxCourseCodeLength < 1
                || minMinutesPerSession < 1 || maxMinutesPerSession < minMinutesPerSession
                || minStudentsPerCourse < 1 || maxStudentsPerCourse < minStudentsPerCourse
                || minTuitionFee < 0 || maxTuitionFee < minTuitionFee
                || maxTotalCourses < 1 || maxNoteLength < 0
                || minBirthYear < 1900 || minStudentAge < 0
                || minScheduleYear < 1900 || maxScheduleYear < minScheduleYear) {
            throw new ValidationException("Cau hinh CenterPolicy khong hop le.");
        }
        this.maxCourseCodeLength = maxCourseCodeLength;
        this.minMinutesPerSession = minMinutesPerSession;
        this.maxMinutesPerSession = maxMinutesPerSession;
        this.minStudentsPerCourse = minStudentsPerCourse;
        this.maxStudentsPerCourse = maxStudentsPerCourse;
        this.minTuitionFee = minTuitionFee;
        this.maxTuitionFee = maxTuitionFee;
        this.maxTotalCourses = maxTotalCourses;
        this.maxNoteLength = maxNoteLength;
        this.minBirthYear = minBirthYear;
        this.minStudentAge = minStudentAge;
        this.minScheduleYear = minScheduleYear;
        this.maxScheduleYear = maxScheduleYear;
    }

    public static CenterPolicy defaultPolicy() {
        return new CenterPolicy(
                6,
                45,
                180,
                1,
                30,
                0L,
                30_000_000L,
                200,
                200,
                1920,
                3,
                2000,
                2100
        );
    }

    public int getMaxCourseCodeLength() {
        return maxCourseCodeLength;
    }

    public int getMinMinutesPerSession() {
        return minMinutesPerSession;
    }

    public int getMaxMinutesPerSession() {
        return maxMinutesPerSession;
    }

    public int getMinStudentsPerCourse() {
        return minStudentsPerCourse;
    }

    public int getMaxStudentsPerCourse() {
        return maxStudentsPerCourse;
    }

    public long getMinTuitionFee() {
        return minTuitionFee;
    }

    public long getMaxTuitionFee() {
        return maxTuitionFee;
    }

    public int getMaxTotalCourses() {
        return maxTotalCourses;
    }

    public int getMaxNoteLength() {
        return maxNoteLength;
    }

    public int getMinBirthYear() {
        return minBirthYear;
    }

    public int getMinStudentAge() {
        return minStudentAge;
    }

    public int getMinScheduleYear() {
        return minScheduleYear;
    }

    public int getMaxScheduleYear() {
        return maxScheduleYear;
    }
}
