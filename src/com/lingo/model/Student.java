package com.lingo.model;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Domain entity representing a student at Lingo Language Center.
 * Tracks total valid profiles created without counting reloads, updates, or rejected imports.
 */
public class Student implements Identifiable<String> {
    public static final Pattern STUDENT_ID_PATTERN = Pattern.compile("^HV\\d{4,}$");
    public static final Comparator<Student> BY_ID_ASC = Comparator
            .comparingLong((Student s) -> {
                try {
                    return Long.parseLong(s.getStudentId().substring(2));
                } catch (NumberFormatException ex) {
                    return Long.MAX_VALUE;
                }
            })
            .thenComparing(Student::getStudentId);
    private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^0[35789]\\d{8}$");

    private static int totalProfilesCreated = 0;

    private final String studentId;
    private String fullName;
    private int birthYear;
    private String phoneNumber;
    private TargetAudience audience;
    private String note;

    private Student(
            String studentId,
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note,
            CenterPolicy policy) {
        CenterPolicy activePolicy = Objects.requireNonNull(policy, "CenterPolicy khong duoc null.");
        String normalizedId = validateStudentId(studentId);
        validateMutableFields(fullName, birthYear, phoneNumber, audience, note, activePolicy);

        this.studentId = normalizedId;
        this.fullName = fullName.trim();
        this.birthYear = birthYear;
        this.phoneNumber = phoneNumber.trim();
        this.audience = audience;
        this.note = note == null ? "" : note.trim();
    }

    /**
     * Creates a brand-new student profile and increments the static created-profile counter
     * only after all validation rules succeed.
     */
    public static Student createNew(
            String studentId,
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note,
            CenterPolicy policy) {
        Student student = new Student(studentId, fullName, birthYear, phoneNumber, audience, note, policy);
        totalProfilesCreated++;
        return student;
    }

    /**
     * Rehydrates an existing student from storage or stages an import candidate without
     * mutating {@code totalProfilesCreated} until the batch is committed.
     */
    public static Student rehydrate(
            String studentId,
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note,
            CenterPolicy policy) {
        return new Student(studentId, fullName, birthYear, phoneNumber, audience, note, policy);
    }

    public static void initTotalProfilesCreated(int count) {
        if (count < 0) {
            throw new ValidationException("Tong so ho so da tao khong duoc am.");
        }
        totalProfilesCreated = count;
    }

    public static void incrementTotalProfilesCreated(int delta) {
        if (delta < 0) {
            throw new ValidationException("Gia tri tang tong ho so khong duoc am.");
        }
        totalProfilesCreated += delta;
    }

    public static int getTotalProfilesCreated() {
        return totalProfilesCreated;
    }

    private static String validateStudentId(String rawId) {
        String id = TextSupport.safeTrim(rawId).toUpperCase(Locale.ROOT);
        if (!STUDENT_ID_PATTERN.matcher(id).matches()) {
            throw new ValidationException(
                    "Ma hoc vien phai bat dau bang 'HV' va theo sau it nhat 4 chu so (VD: HV0001): '" + rawId + "'."
            );
        }
        return id;
    }

    private static void validateMutableFields(
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note,
            CenterPolicy policy) {
        if (TextSupport.safeTrim(fullName).isEmpty()) {
            throw new ValidationException("Ho ten hoc vien khong duoc de trong.");
        }
        int maxBirthYear = LocalDate.now().getYear() - policy.getMinStudentAge();
        if (birthYear < policy.getMinBirthYear() || birthYear > maxBirthYear) {
            throw new ValidationException(
                    "Nam sinh phai trong khoang " + policy.getMinBirthYear()
                            + ".." + maxBirthYear + ", nhan duoc: " + birthYear
            );
        }
        String cleanPhone = TextSupport.safeTrim(phoneNumber);
        if (!VN_PHONE_PATTERN.matcher(cleanPhone).matches()) {
            throw new ValidationException(
                    "So dien thoai phai gom 10 chu so hop le tai Viet Nam (bat dau bang 03, 05, 07, 08, 09): '"
                            + phoneNumber + "'."
            );
        }
        if (audience == null) {
            throw new ValidationException("Doi tuong hoc vien khong duoc de trong.");
        }
        String cleanNote = note == null ? "" : note.trim();
        if (cleanNote.length() > policy.getMaxNoteLength()) {
            throw new ValidationException(
                    "Ghi chu khong duoc vuot qua " + policy.getMaxNoteLength()
                            + " ky tu (hien tai: " + cleanNote.length() + ")."
            );
        }
    }

    /**
     * Atomically validates all fields before mutating any attribute on this student.
     */
    public void updateAll(
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note,
            CenterPolicy policy) {
        CenterPolicy activePolicy = Objects.requireNonNull(policy, "CenterPolicy khong duoc null.");
        validateMutableFields(fullName, birthYear, phoneNumber, audience, note, activePolicy);
        this.fullName = fullName.trim();
        this.birthYear = birthYear;
        this.phoneNumber = phoneNumber.trim();
        this.audience = audience;
        this.note = note == null ? "" : note.trim();
    }

    @Override
    public String getId() {
        return studentId;
    }

    public String getStudentId() {
        return studentId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        if (TextSupport.safeTrim(fullName).isEmpty()) {
            throw new ValidationException("Ho ten hoc vien khong duoc de trong.");
        }
        this.fullName = fullName.trim();
    }

    public int getBirthYear() {
        return birthYear;
    }

    public void setBirthYear(int birthYear, CenterPolicy policy) {
        int maxBirthYear = LocalDate.now().getYear() - policy.getMinStudentAge();
        if (birthYear < policy.getMinBirthYear() || birthYear > maxBirthYear) {
            throw new ValidationException(
                    "Nam sinh phai trong khoang " + policy.getMinBirthYear() + ".." + maxBirthYear + "."
            );
        }
        this.birthYear = birthYear;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        String cleanPhone = TextSupport.safeTrim(phoneNumber);
        if (!VN_PHONE_PATTERN.matcher(cleanPhone).matches()) {
            throw new ValidationException(
                    "So dien thoai phai gom 10 chu so hop le (bat dau bang 03, 05, 07, 08, 09)."
            );
        }
        this.phoneNumber = cleanPhone;
    }

    public TargetAudience getAudience() {
        return audience;
    }

    public void setAudience(TargetAudience audience) {
        if (audience == null) {
            throw new ValidationException("Doi tuong hoc vien khong duoc de trong.");
        }
        this.audience = audience;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note, CenterPolicy policy) {
        String cleanNote = note == null ? "" : note.trim();
        if (cleanNote.length() > policy.getMaxNoteLength()) {
            throw new ValidationException(
                    "Ghi chu khong duoc vuot qua " + policy.getMaxNoteLength() + " ky tu."
            );
        }
        this.note = cleanNote;
    }

    public String toAuditString() {
        return String.format(
                "id=%s, name='%s', birthYear=%d, phone=%s, audience=%s, note='%s'",
                studentId, fullName, birthYear, phoneNumber, audience.getDisplayName(), note
        );
    }
}
