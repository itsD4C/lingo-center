package com.lingo.service;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.CapacityExceededException;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.logging.AuditEntry;
import com.lingo.logging.AuditLogger;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.model.TextSupport;
import com.lingo.repository.Repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Business service for managing Lingo courses, enforcing uniqueness and capacity limits,
 * and recording all additions, updates, deletions, and imports to the audit log.
 */
public class CourseService {
    private final Repository<Course, String> courseRepo;
    private final CenterPolicy policy;
    private final AuditLogger auditLogger;

    public CourseService(
            Repository<Course, String> courseRepo,
            CenterPolicy policy,
            AuditLogger auditLogger) {
        this.courseRepo = Objects.requireNonNull(courseRepo, "courseRepo");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.auditLogger = Objects.requireNonNull(auditLogger, "auditLogger");
    }

    public void addCourse(Course course) {
        if (course == null) {
            throw new IllegalArgumentException("Khoa hoc khong duoc null.");
        }
        String code = course.getCourseCode();
        if (courseRepo.existsById(code)) {
            throw new DuplicateIdException("Ma khoa hoc da ton tai: " + code);
        }
        if (courseRepo.count() >= policy.getMaxTotalCourses()) {
            throw new CapacityExceededException(
                    "Trung tam da dat gioi han toi da " + policy.getMaxTotalCourses() + " khoa hoc."
            );
        }
        courseRepo.save(course);
        auditLogger.log("ADD", "COURSE", code, course.toAuditString());
    }

    public void addCoursesBatch(List<Course> validBatch, String sourceFile, int totalRows, int errorCount) {
        List<Course> batch = validBatch == null ? new ArrayList<>() : validBatch;
        if (courseRepo.count() + batch.size() > policy.getMaxTotalCourses()) {
            throw new CapacityExceededException(
                    "Tong so khoa hoc sau import vuot gioi han " + policy.getMaxTotalCourses() + " khoa."
            );
        }

        Set<String> batchCodes = new HashSet<>();
        for (Course course : batch) {
            String code = course.getCourseCode();
            if (courseRepo.existsById(code) || !batchCodes.add(code)) {
                throw new DuplicateIdException("Trung ma khoa hoc trong batch import: " + code);
            }
        }

        if (!batch.isEmpty()) {
            courseRepo.saveAll(batch);
        }

        List<AuditEntry> entries = new ArrayList<>(batch.size() + 1);
        for (Course course : batch) {
            entries.add(new AuditEntry(
                    "ADD",
                    "COURSE",
                    course.getCourseCode(),
                    "source=" + sourceFile + " | " + course.toAuditString()
            ));
        }
        entries.add(new AuditEntry(
                "IMPORT",
                "COURSE",
                sourceFile,
                "totalRows=" + totalRows + ", success=" + batch.size() + ", errors=" + errorCount
        ));
        auditLogger.logBatch(entries);
    }

    public Course updateCourse(
            String courseCode,
            String courseName,
            Language language,
            int level,
            int totalSessions,
            int minutesPerSession,
            long tuitionFee,
            int maxStudents,
            CourseSchedule schedule) {
        String normalizedCode = normalizeCode(courseCode);
        Course existing = courseRepo.findById(normalizedCode)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode));

        String before = existing.toAuditString();
        existing.updateAll(
                courseName, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule, policy
        );
        courseRepo.update(existing);
        auditLogger.log(
                "UPDATE",
                "COURSE",
                existing.getCourseCode(),
                "BEFORE: " + before + " | AFTER: " + existing.toAuditString()
        );
        return existing;
    }

    public void deleteCourse(String courseCode) {
        String normalizedCode = normalizeCode(courseCode);
        Course existing = courseRepo.findById(normalizedCode)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode));
        boolean removed = courseRepo.deleteById(normalizedCode);
        if (!removed) {
            throw new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode);
        }
        auditLogger.log("DELETE", "COURSE", normalizedCode, existing.toAuditString());
    }

    public Optional<Course> findByCode(String courseCode) {
        return courseRepo.findById(normalizeCode(courseCode));
    }

    public boolean existsByCode(String courseCode) {
        return courseRepo.existsById(normalizeCode(courseCode));
    }

    public List<Course> findAll() {
        return courseRepo.findAll();
    }

    public List<Course> search(String keyword, Language language, Integer level) {
        String foldedKeyword = TextSupport.fold(keyword);
        List<Course> matches = new ArrayList<>();
        for (Course course : courseRepo.findAll()) {
            if (!foldedKeyword.isEmpty()) {
                boolean matchCode = TextSupport.fold(course.getCourseCode()).contains(foldedKeyword);
                boolean matchName = TextSupport.fold(course.getCourseName()).contains(foldedKeyword);
                if (!matchCode && !matchName) {
                    continue;
                }
            }
            if (language != null && course.getLanguage() != language) {
                continue;
            }
            if (level != null && course.getLevel() != level) {
                continue;
            }
            matches.add(course);
        }
        return matches;
    }

    public List<Course> listSorted(Comparator<Course> comparator) {
        List<Course> list = courseRepo.findAll();
        if (comparator != null) {
            list.sort(comparator);
        }
        return list;
    }

    public double getTotalHours(String courseCode) {
        Course course = findByCode(courseCode)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode));
        return course.getTotalHours();
    }

    public int count() {
        return courseRepo.count();
    }

    public CenterPolicy getPolicy() {
        return policy;
    }

    private static String normalizeCode(String rawCode) {
        return TextSupport.safeTrim(rawCode).toUpperCase(Locale.ROOT);
    }
}
