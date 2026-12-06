package com.lingo.service;

import com.lingo.exception.CapacityExceededException;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.exception.ValidationException;
import com.lingo.logging.AuditEntry;
import com.lingo.logging.AuditLogger;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Enrollment;
import com.lingo.model.Student;
import com.lingo.model.TextSupport;
import com.lingo.repository.Repository;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Business service managing Many-to-Many enrollments between Students and Courses:
 * enforces duplicate checks, course maxStudents capacity, schedule conflict detection,
 * cascading cleanup, and audit logging.
 */
public class EnrollmentService {
    private final Repository<Enrollment, String> enrollmentRepo;
    private final CourseService courseService;
    private final StudentService studentService;
    private final AuditLogger auditLogger;

    public EnrollmentService(
            Repository<Enrollment, String> enrollmentRepo,
            CourseService courseService,
            StudentService studentService,
            AuditLogger auditLogger) {
        this.enrollmentRepo = Objects.requireNonNull(enrollmentRepo, "enrollmentRepo");
        this.courseService = Objects.requireNonNull(courseService, "courseService");
        this.studentService = Objects.requireNonNull(studentService, "studentService");
        this.auditLogger = Objects.requireNonNull(auditLogger, "auditLogger");
    }

    public Enrollment enroll(String courseCode, String studentId) {
        String normCourse = normalize(courseCode);
        String normStudent = normalize(studentId);

        Course course = courseService.findByCode(normCourse)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode));
        Student student = studentService.findById(normStudent)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + studentId));

        String enrollmentId = Enrollment.buildId(course.getCourseCode(), student.getStudentId());
        if (enrollmentRepo.existsById(enrollmentId)) {
            throw new DuplicateIdException(
                    "Hoc vien " + student.getStudentId() + " da dang ky khoa hoc " + course.getCourseCode() + " truoc do."
            );
        }

        int currentCount = countStudentsInCourse(course.getCourseCode());
        if (currentCount >= course.getMaxStudents()) {
            throw new CapacityExceededException(
                    "Khoa hoc " + course.getCourseCode() + " da du si so toi da ("
                            + currentCount + "/" + course.getMaxStudents() + " hoc vien)."
            );
        }

        checkScheduleConflict(course, student);

        Enrollment enrollment = new Enrollment(course.getCourseCode(), student.getStudentId(), LocalDateTime.now());
        enrollmentRepo.save(enrollment);
        auditLogger.log(
                "ENROLL",
                "ENROLLMENT",
                enrollment.getEnrollmentId(),
                enrollment.toAuditString() + " | studentName='" + student.getFullName()
                        + "', courseName='" + course.getCourseName() + "'"
        );
        return enrollment;
    }

    /**
     * Atomically validates all candidate student IDs before saving any enrollment for a course.
     */
    public List<Enrollment> enrollBatch(String courseCode, List<String> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            throw new ValidationException("Vui long chon it nhat 1 hoc vien de ghi danh vao khoa hoc.");
        }
        String normCourse = normalize(courseCode);
        Course course = courseService.findByCode(normCourse)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + courseCode));

        Set<String> uniqueIds = new LinkedHashSet<>();
        for (String rawId : studentIds) {
            String norm = normalize(rawId);
            if (!norm.isEmpty()) {
                uniqueIds.add(norm);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new ValidationException("Vui long chon it nhat 1 hoc vien hop le de ghi danh.");
        }

        int currentCount = countStudentsInCourse(course.getCourseCode());
        if (currentCount + uniqueIds.size() > course.getMaxStudents()) {
            throw new CapacityExceededException(
                    "So hoc vien vuot si so toi da cua khoa " + course.getCourseCode()
                            + " (" + (currentCount + uniqueIds.size()) + "/" + course.getMaxStudents() + ")."
            );
        }

        List<Enrollment> staged = new ArrayList<>(uniqueIds.size());
        List<AuditEntry> logs = new ArrayList<>(uniqueIds.size());
        LocalDateTime now = LocalDateTime.now();

        for (String sid : uniqueIds) {
            Student student = studentService.findById(sid)
                    .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + sid));
            String enrollmentId = Enrollment.buildId(course.getCourseCode(), student.getStudentId());
            if (enrollmentRepo.existsById(enrollmentId)) {
                throw new DuplicateIdException(
                        "Hoc vien " + student.getStudentId() + " da dang ky khoa hoc " + course.getCourseCode() + "."
                );
            }
            checkScheduleConflict(course, student);
            Enrollment e = new Enrollment(course.getCourseCode(), student.getStudentId(), now);
            staged.add(e);
            logs.add(new AuditEntry(
                    "ENROLL",
                    "ENROLLMENT",
                    e.getEnrollmentId(),
                    e.toAuditString() + " | studentName='" + student.getFullName()
                            + "', courseName='" + course.getCourseName() + "'"
            ));
        }

        enrollmentRepo.saveAll(staged);
        auditLogger.logBatch(logs);
        return staged;
    }

    /**
     * Validates a prospective course + initial student IDs BEFORE persisting anything,
     * then atomically saves the course and its initial enrollments (>= 1 student).
     */
    public List<Enrollment> createCourseWithInitialStudents(Course course, List<String> initialStudentIds) {
        if (course == null) {
            throw new IllegalArgumentException("Khoa hoc khong duoc null.");
        }
        if (initialStudentIds == null || initialStudentIds.isEmpty()) {
            throw new ValidationException("Khi tao khoa hoc moi phai chon it nhat 1 hoc vien.");
        }

        Set<String> uniqueIds = new LinkedHashSet<>();
        for (String rawId : initialStudentIds) {
            String norm = normalize(rawId);
            if (!norm.isEmpty()) {
                uniqueIds.add(norm);
            }
        }
        if (uniqueIds.isEmpty()) {
            throw new ValidationException("Khi tao khoa hoc moi phai chon it nhat 1 hoc vien hop le.");
        }
        if (uniqueIds.size() > course.getMaxStudents()) {
            throw new CapacityExceededException(
                    "So hoc vien ban dau (" + uniqueIds.size() + ") vuot si so toi da cua khoa ("
                            + course.getMaxStudents() + ")."
            );
        }

        // Pre-validate every student & schedule conflict before creating the course
        for (String sid : uniqueIds) {
            Student student = studentService.findById(sid)
                    .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + sid));
            checkScheduleConflict(course, student);
        }

        courseService.addCourse(course);
        return enrollBatch(course.getCourseCode(), new ArrayList<>(uniqueIds));
    }

    public void unenroll(String courseCode, String studentId) {
        String normCourse = normalize(courseCode);
        String normStudent = normalize(studentId);
        String enrollmentId = Enrollment.buildId(normCourse, normStudent);
        Enrollment existing = enrollmentRepo.findById(enrollmentId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Hoc vien " + normStudent + " chua dang ky khoa hoc " + normCourse + "."
                ));
        enrollmentRepo.deleteById(enrollmentId);
        auditLogger.log("UNENROLL", "ENROLLMENT", enrollmentId, existing.toAuditString());
    }

    public int removeAllByCourse(String courseCode) {
        String normCourse = normalize(courseCode);
        List<Enrollment> toRemove = new ArrayList<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            if (e.getCourseCode().equals(normCourse)) {
                toRemove.add(e);
            }
        }
        List<AuditEntry> logs = new ArrayList<>(toRemove.size());
        for (Enrollment e : toRemove) {
            enrollmentRepo.deleteById(e.getEnrollmentId());
            logs.add(new AuditEntry("UNENROLL", "ENROLLMENT", e.getEnrollmentId(), "cascade=DELETE_COURSE | " + e.toAuditString()));
        }
        if (!logs.isEmpty()) {
            auditLogger.logBatch(logs);
        }
        return toRemove.size();
    }

    public int removeAllByStudent(String studentId) {
        String normStudent = normalize(studentId);
        List<Enrollment> toRemove = new ArrayList<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            if (e.getStudentId().equals(normStudent)) {
                toRemove.add(e);
            }
        }
        List<AuditEntry> logs = new ArrayList<>(toRemove.size());
        for (Enrollment e : toRemove) {
            enrollmentRepo.deleteById(e.getEnrollmentId());
            logs.add(new AuditEntry("UNENROLL", "ENROLLMENT", e.getEnrollmentId(), "cascade=DELETE_STUDENT | " + e.toAuditString()));
        }
        if (!logs.isEmpty()) {
            auditLogger.logBatch(logs);
        }
        return toRemove.size();
    }

    public List<Enrollment> findEnrollmentsByCourse(String courseCode) {
        String normCourse = normalize(courseCode);
        List<Enrollment> result = new ArrayList<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            if (e.getCourseCode().equals(normCourse)) {
                result.add(e);
            }
        }
        return result;
    }

    public List<Enrollment> findEnrollmentsByStudent(String studentId) {
        String normStudent = normalize(studentId);
        List<Enrollment> result = new ArrayList<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            if (e.getStudentId().equals(normStudent)) {
                result.add(e);
            }
        }
        return result;
    }

    public List<Student> findStudentsInCourse(String courseCode) {
        List<Student> students = new ArrayList<>();
        for (Enrollment e : findEnrollmentsByCourse(courseCode)) {
            studentService.findById(e.getStudentId()).ifPresent(students::add);
        }
        students.sort(Student.BY_ID_ASC);
        return students;
    }

    public List<Course> findCoursesOfStudent(String studentId) {
        List<Course> courses = new ArrayList<>();
        for (Enrollment e : findEnrollmentsByStudent(studentId)) {
            courseService.findByCode(e.getCourseCode()).ifPresent(courses::add);
        }
        return courses;
    }

    public int countStudentsInCourse(String courseCode) {
        String normCourse = normalize(courseCode);
        int count = 0;
        for (Enrollment e : enrollmentRepo.findAll()) {
            if (e.getCourseCode().equals(normCourse)) {
                count++;
            }
        }
        return count;
    }

    public Map<String, Integer> countByCourseMap() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            counts.merge(e.getCourseCode(), 1, Integer::sum);
        }
        return counts;
    }

    public Map<String, List<Course>> coursesByStudentMap() {
        Map<String, Course> courseByCode = new LinkedHashMap<>();
        for (Course c : courseService.findAll()) {
            courseByCode.put(c.getCourseCode(), c);
        }
        Map<String, List<Course>> map = new LinkedHashMap<>();
        for (Enrollment e : enrollmentRepo.findAll()) {
            Course c = courseByCode.get(e.getCourseCode());
            if (c != null) {
                map.computeIfAbsent(e.getStudentId(), k -> new ArrayList<>()).add(c);
            }
        }
        return map;
    }

    public int countAllEnrollments() {
        return enrollmentRepo.count();
    }

    public boolean isEnrolled(String courseCode, String studentId) {
        return enrollmentRepo.existsById(Enrollment.buildId(courseCode, studentId));
    }

    private void checkScheduleConflict(Course targetCourse, Student student) {
        CourseSchedule targetSchedule = targetCourse.getSchedule();
        EnumSet<DayOfWeek> targetDays = targetSchedule.getStudyDays();
        LocalTime targetStart = targetSchedule.getStartTime();
        LocalTime targetEnd = targetSchedule.getEndTime(targetCourse.getMinutesPerSession());

        for (Enrollment existing : findEnrollmentsByStudent(student.getStudentId())) {
            Optional<Course> otherOpt = courseService.findByCode(existing.getCourseCode());
            if (!otherOpt.isPresent()) {
                continue;
            }
            Course other = otherOpt.get();
            if (other.getCourseCode().equals(targetCourse.getCourseCode())) {
                continue;
            }
            CourseSchedule otherSchedule = other.getSchedule();
            EnumSet<DayOfWeek> sharedDays = EnumSet.copyOf(targetDays);
            sharedDays.retainAll(otherSchedule.getStudyDays());
            if (sharedDays.isEmpty()) {
                continue;
            }
            LocalTime otherStart = otherSchedule.getStartTime();
            LocalTime otherEnd = otherSchedule.getEndTime(other.getMinutesPerSession());
            boolean overlaps = targetStart.isBefore(otherEnd) && otherStart.isBefore(targetEnd);
            if (overlaps) {
                throw new ValidationException(
                        "Trung lich hoc! Hoc vien " + student.getStudentId()
                                + " dang hoc khoa " + other.getCourseCode()
                                + " (" + otherSchedule.formatSummary(other.getMinutesPerSession())
                                + "), trung voi " + targetCourse.getCourseCode()
                                + " (" + targetSchedule.formatSummary(targetCourse.getMinutesPerSession()) + ")."
                );
            }
        }
    }

    public List<Enrollment> findAll() {
        return Collections.unmodifiableList(enrollmentRepo.findAll());
    }

    private static String normalize(String raw) {
        return TextSupport.safeTrim(raw).toUpperCase(Locale.ROOT);
    }
}
