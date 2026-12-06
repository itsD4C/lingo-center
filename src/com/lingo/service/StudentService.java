package com.lingo.service;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.logging.AuditEntry;
import com.lingo.logging.AuditLogger;
import com.lingo.model.Student;
import com.lingo.model.StudentIdGenerator;
import com.lingo.model.TargetAudience;
import com.lingo.model.TextSupport;
import com.lingo.repository.MetadataStore;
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
 * Business service for managing Lingo students, auto-generating sequential IDs,
 * persisting cumulative created-profile metrics, and auditing all mutations.
 */
public class StudentService {
    private final Repository<Student, String> studentRepo;
    private final StudentIdGenerator idGenerator;
    private final MetadataStore metadataStore;
    private final CenterPolicy policy;
    private final AuditLogger auditLogger;

    public StudentService(
            Repository<Student, String> studentRepo,
            StudentIdGenerator idGenerator,
            MetadataStore metadataStore,
            CenterPolicy policy,
            AuditLogger auditLogger) {
        this.studentRepo = Objects.requireNonNull(studentRepo, "studentRepo");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
        this.metadataStore = Objects.requireNonNull(metadataStore, "metadataStore");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.auditLogger = Objects.requireNonNull(auditLogger, "auditLogger");
        synchronizeCountersOnStartup();
    }

    private void synchronizeCountersOnStartup() {
        idGenerator.initNextSequence(metadataStore.getNextStudentSequence());
        for (Student student : studentRepo.findAll()) {
            idGenerator.syncWithExistingId(student.getStudentId());
        }
        int initialProfileCount = Math.max(metadataStore.getTotalProfilesCreated(), studentRepo.count());
        Student.initTotalProfilesCreated(initialProfileCount);
    }

    public Student createStudentManually(
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note) {
        String candidateId = idGenerator.nextId();
        while (studentRepo.existsById(candidateId)) {
            candidateId = idGenerator.nextId();
        }
        Student student = Student.createNew(candidateId, fullName, birthYear, phoneNumber, audience, note, policy);
        studentRepo.save(student);
        metadataStore.save(Student.getTotalProfilesCreated(), idGenerator.getNextSequence());
        auditLogger.log("ADD", "STUDENT", student.getStudentId(), "manual=true | " + student.toAuditString());
        return student;
    }

    public void importStudentsBatch(List<Student> validBatch, String sourceFile, int totalRows, int errorCount) {
        List<Student> batch = validBatch == null ? new ArrayList<>() : validBatch;
        Set<String> batchIds = new HashSet<>();
        for (Student student : batch) {
            String id = student.getStudentId();
            if (studentRepo.existsById(id) || !batchIds.add(id)) {
                throw new DuplicateIdException("Trung ma hoc vien trong batch import: " + id);
            }
        }

        if (!batch.isEmpty()) {
            studentRepo.saveAll(batch);
            Student.incrementTotalProfilesCreated(batch.size());
            for (Student student : batch) {
                idGenerator.syncWithExistingId(student.getStudentId());
            }
            metadataStore.save(Student.getTotalProfilesCreated(), idGenerator.getNextSequence());
        }

        List<AuditEntry> entries = new ArrayList<>(batch.size() + 1);
        for (Student student : batch) {
            entries.add(new AuditEntry(
                    "ADD",
                    "STUDENT",
                    student.getStudentId(),
                    "source=" + sourceFile + " | " + student.toAuditString()
            ));
        }
        entries.add(new AuditEntry(
                "IMPORT",
                "STUDENT",
                sourceFile,
                "totalRows=" + totalRows + ", success=" + batch.size() + ", errors=" + errorCount
        ));
        auditLogger.logBatch(entries);
    }

    public Student updateStudent(
            String studentId,
            String fullName,
            int birthYear,
            String phoneNumber,
            TargetAudience audience,
            String note) {
        String normalizedId = normalizeId(studentId);
        Student existing = studentRepo.findById(normalizedId)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + studentId));

        String before = existing.toAuditString();
        existing.updateAll(fullName, birthYear, phoneNumber, audience, note, policy);
        studentRepo.update(existing);
        auditLogger.log(
                "UPDATE",
                "STUDENT",
                existing.getStudentId(),
                "BEFORE: " + before + " | AFTER: " + existing.toAuditString()
        );
        return existing;
    }

    public void deleteStudent(String studentId) {
        String normalizedId = normalizeId(studentId);
        Student existing = studentRepo.findById(normalizedId)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + studentId));
        boolean removed = studentRepo.deleteById(normalizedId);
        if (!removed) {
            throw new EntityNotFoundException("Khong tim thay hoc vien co ma: " + studentId);
        }
        auditLogger.log("DELETE", "STUDENT", normalizedId, existing.toAuditString());
    }

    public Optional<Student> findById(String studentId) {
        return studentRepo.findById(normalizeId(studentId));
    }

    public boolean existsById(String studentId) {
        return studentRepo.existsById(normalizeId(studentId));
    }

    public List<Student> findAll() {
        return studentRepo.findAll();
    }

    public List<Student> search(String keyword, TargetAudience audience) {
        String foldedKeyword = TextSupport.fold(keyword);
        List<Student> matches = new ArrayList<>();
        for (Student student : studentRepo.findAll()) {
            if (!foldedKeyword.isEmpty()) {
                boolean matchId = TextSupport.fold(student.getStudentId()).contains(foldedKeyword);
                boolean matchName = TextSupport.fold(student.getFullName()).contains(foldedKeyword);
                boolean matchPhone = student.getPhoneNumber().contains(foldedKeyword);
                if (!matchId && !matchName && !matchPhone) {
                    continue;
                }
            }
            if (audience != null && student.getAudience() != audience) {
                continue;
            }
            matches.add(student);
        }
        return matches;
    }

    public List<Student> listSorted(Comparator<Student> comparator) {
        List<Student> list = studentRepo.findAll();
        if (comparator != null) {
            list.sort(comparator);
        }
        return list;
    }

    public int countActiveStudents() {
        return studentRepo.count();
    }

    public int getTotalProfilesCreated() {
        return Student.getTotalProfilesCreated();
    }

    public CenterPolicy getPolicy() {
        return policy;
    }

    private static String normalizeId(String rawId) {
        return TextSupport.safeTrim(rawId).toUpperCase(Locale.ROOT);
    }
}
