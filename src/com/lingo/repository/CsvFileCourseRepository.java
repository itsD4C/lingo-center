package com.lingo.repository;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.ValidationException;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/**
 * CSV repository for persisting and reloading Lingo courses.
 */
public final class CsvFileCourseRepository extends AbstractCsvRepository<Course> {
    private static final List<String> HEADER = Arrays.asList(
            "MaKhoa", "TenKhoa", "NgonNgu", "TrinhDo", "SoBuoi",
            "SoPhutMoiBuoi", "HocPhi", "SiSoToiDa",
            "ThuHoc", "NgayKhaiGiang", "GioHoc"
    );

    public CsvFileCourseRepository(Path storageFile, CenterPolicy policy) {
        super(storageFile, policy);
        load();
    }

    @Override
    protected List<String> getHeaderColumns() {
        return HEADER;
    }

    @Override
    protected List<String> serialize(Course course) {
        CourseSchedule schedule = course.getSchedule();
        return Arrays.asList(
                course.getCourseCode(),
                course.getCourseName(),
                course.getLanguage().getDisplayName(),
                Integer.toString(course.getLevel()),
                Integer.toString(course.getTotalSessions()),
                Integer.toString(course.getMinutesPerSession()),
                Long.toString(course.getTuitionFee()),
                Integer.toString(course.getMaxStudents()),
                schedule.formatStudyDays(),
                schedule.formatStartDate(),
                schedule.formatStartTime()
        );
    }

    @Override
    protected Course deserialize(List<String> columns) {
        if (columns.size() < 11) {
            throw new ValidationException(
                    "Dong du lieu khoa hoc khong du 11 cot trong file luu tru: " + storageFile
            );
        }
        try {
            String code = columns.get(0);
            String name = columns.get(1);
            Language language = Language.fromText(columns.get(2));
            int level = language.parseLevel(columns.get(3));
            int totalSessions = Integer.parseInt(columns.get(4).trim());
            int minutesPerSession = Integer.parseInt(columns.get(5).trim());
            long tuitionFee = Long.parseLong(columns.get(6).trim());
            int maxStudents = Integer.parseInt(columns.get(7).trim());
            CourseSchedule schedule = CourseSchedule.of(
                    columns.get(8),
                    columns.get(9),
                    columns.get(10),
                    policy
            );
            return new Course(
                    code, name, language, level, totalSessions,
                    minutesPerSession, tuitionFee, maxStudents, schedule, policy
            );
        } catch (NumberFormatException ex) {
            throw new ValidationException("Loi dinh dang so trong file khoa hoc: " + ex.getMessage());
        }
    }
}
