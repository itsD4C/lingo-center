package com.lingo.repository;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;
import com.lingo.model.Enrollment;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * CSV repository for persisting Student-Course enrollments atomically in data/enrollments.csv.
 */
public final class CsvFileEnrollmentRepository extends AbstractCsvRepository<Enrollment> {
    private static final List<String> HEADER = Arrays.asList(
            "MaGhiDanh", "MaKhoa", "MaHocVien", "ThoiGianGhiDanh"
    );

    public CsvFileEnrollmentRepository(Path storageFile, CenterPolicy policy) {
        super(storageFile, policy);
        load();
    }

    @Override
    protected List<String> getHeaderColumns() {
        return HEADER;
    }

    @Override
    protected List<String> serialize(Enrollment enrollment) {
        return Arrays.asList(
                enrollment.getEnrollmentId(),
                enrollment.getCourseCode(),
                enrollment.getStudentId(),
                enrollment.formatEnrolledAt()
        );
    }

    @Override
    protected Enrollment deserialize(List<String> columns) {
        if (columns.size() < 4) {
            throw new ValidationException(
                    "Dong du lieu ghi danh khong du 4 cot trong file luu tru: " + storageFile
            );
        }
        String courseCode = columns.get(1);
        String studentId = columns.get(2);
        LocalDateTime enrolledAt = Enrollment.parseTimestamp(columns.get(3));
        return new Enrollment(courseCode, studentId, enrolledAt);
    }
}
