package com.lingo.importer;

import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.ValidationException;
import com.lingo.model.Student;
import com.lingo.model.StudentIdGenerator;
import com.lingo.model.TargetAudience;
import com.lingo.service.StudentService;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Importer for student spreadsheets (.xlsx / .csv).
 * Expected columns: MaHocVien | HoTen | NamSinh | SoDienThoai | DoiTuong | [GhiChu]
 * Stages candidates via Student.rehydrate() so invalid or duplicate rows never inflate totalProfilesCreated.
 */
public class StudentImporter extends AbstractTabularImporter<Student> {
    private final StudentService studentService;

    public StudentImporter(List<TabularFileReader> readers, StudentService studentService) {
        super(readers);
        this.studentService = Objects.requireNonNull(studentService, "studentService");
    }

    @Override
    protected Student validateAndParse(RawRow row, Set<String> seenIds, int stagedCount) {
        if (row.size() < 5) {
            throw new ValidationException(
                    "Thieu cot du lieu hoc vien (yeu cau it nhat 5 cot, hien co " + row.size() + " cot)."
            );
        }

        String normalizedId = row.getTrimmedCell(0).toUpperCase(Locale.ROOT);
        if (!StudentIdGenerator.isValidFormat(normalizedId)) {
            throw new ValidationException(
                    "Ma hoc vien phai co dinh dang HV + it nhat 4 chu so (VD: HV0001): '" + row.getCell(0) + "'."
            );
        }
        if (studentService.existsById(normalizedId) || seenIds.contains(normalizedId)) {
            throw new DuplicateIdException("Trung ma hoc vien: '" + normalizedId + "'.");
        }

        String fullName = row.getTrimmedCell(1);
        int birthYear = parseStrictInt(row.getTrimmedCell(2), "Nam sinh");
        String phone = row.getTrimmedCell(3);
        TargetAudience audience = TargetAudience.fromText(row.getTrimmedCell(4));
        String note = row.getCell(5);

        return Student.rehydrate(
                normalizedId, fullName, birthYear, phone, audience, note, studentService.getPolicy()
        );
    }

    @Override
    protected void commitBatch(List<Student> validBatch, String sourceFile, int totalRows, int errorCount) {
        studentService.importStudentsBatch(validBatch, sourceFile, totalRows, errorCount);
    }
}
