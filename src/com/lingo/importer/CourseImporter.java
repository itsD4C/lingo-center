package com.lingo.importer;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.CapacityExceededException;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.ValidationException;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.service.CourseService;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Importer for course spreadsheets (.xlsx / .csv).
 * Expected columns: MaKhoa | TenKhoa | NgonNgu | TrinhDo | SoBuoi | SoPhutMoiBuoi | HocPhi | SiSoToiDa | ThuHoc | NgayKhaiGiang | GioHoc
 */
public class CourseImporter extends AbstractTabularImporter<Course> {
    private final CourseService courseService;

    public CourseImporter(List<TabularFileReader> readers, CourseService courseService) {
        super(readers);
        this.courseService = Objects.requireNonNull(courseService, "courseService");
    }

    @Override
    protected Course validateAndParse(RawRow row, Set<String> seenIds, int stagedCount) {
        if (row.size() < 11) {
            throw new ValidationException(
                    "Thieu cot du lieu khoa hoc (yeu cau 11 cot gom lich hoc Thu/Ngay/Gio, hien co "
                            + row.size() + " cot)."
            );
        }

        String normalizedCode = row.getTrimmedCell(0).toUpperCase(Locale.ROOT);
        if (courseService.existsByCode(normalizedCode) || seenIds.contains(normalizedCode)) {
            throw new DuplicateIdException("Trung ma khoa hoc: '" + normalizedCode + "'.");
        }

        CenterPolicy policy = courseService.getPolicy();
        if (courseService.count() + stagedCount >= policy.getMaxTotalCourses()) {
            throw new CapacityExceededException(
                    "Vuot gioi han toi da " + policy.getMaxTotalCourses() + " khoa hoc toan trung tam."
            );
        }

        String name = row.getTrimmedCell(1);
        Language language = Language.fromText(row.getTrimmedCell(2));
        int level = language.parseLevel(row.getTrimmedCell(3));
        int totalSessions = parseStrictInt(row.getTrimmedCell(4), "So buoi hoc");
        int minutesPerSession = parseStrictInt(row.getTrimmedCell(5), "So phut moi buoi");
        long tuitionFee = parseStrictLong(row.getTrimmedCell(6), "Hoc phi");
        int maxStudents = parseStrictInt(row.getTrimmedCell(7), "Si so toi da");
        CourseSchedule schedule = CourseSchedule.of(
                row.getTrimmedCell(8),
                row.getTrimmedCell(9),
                row.getTrimmedCell(10),
                policy
        );

        return new Course(
                normalizedCode, name, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule, policy
        );
    }

    @Override
    protected void commitBatch(List<Course> validBatch, String sourceFile, int totalRows, int errorCount) {
        courseService.addCoursesBatch(validBatch, sourceFile, totalRows, errorCount);
    }
}
