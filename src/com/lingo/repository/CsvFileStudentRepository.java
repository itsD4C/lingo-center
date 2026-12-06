package com.lingo.repository;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;
import com.lingo.model.Student;
import com.lingo.model.TargetAudience;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * CSV repository for persisting and reloading Lingo students via Student.rehydrate()
 * so reloading existing records never inflates totalProfilesCreated.
 */
public final class CsvFileStudentRepository extends AbstractCsvRepository<Student> {
    private static final List<String> HEADER = Arrays.asList(
            "MaHocVien", "HoTen", "NamSinh", "SoDienThoai", "DoiTuong", "GhiChu"
    );

    public CsvFileStudentRepository(Path storageFile, CenterPolicy policy) {
        super(storageFile, policy);
        load();
    }

    @Override
    protected List<String> getHeaderColumns() {
        return HEADER;
    }

    @Override
    protected List<String> serialize(Student student) {
        return Arrays.asList(
                student.getStudentId(),
                student.getFullName(),
                Integer.toString(student.getBirthYear()),
                student.getPhoneNumber(),
                student.getAudience().getDisplayName(),
                student.getNote()
        );
    }

    @Override
    protected Student deserialize(List<String> columns) {
        if (columns.size() < 5) {
            throw new ValidationException(
                    "Dong du lieu hoc vien khong du cot trong file luu tru: " + storageFile
            );
        }
        try {
            String studentId = columns.get(0);
            String fullName = columns.get(1);
            int birthYear = Integer.parseInt(columns.get(2).trim());
            String phoneNumber = columns.get(3);
            TargetAudience audience = TargetAudience.fromText(columns.get(4));
            String note = columns.size() > 5 ? columns.get(5) : "";
            return Student.rehydrate(studentId, fullName, birthYear, phoneNumber, audience, note, policy);
        } catch (NumberFormatException ex) {
            throw new ValidationException("Loi dinh dang nam sinh trong file hoc vien: " + ex.getMessage());
        }
    }
}
