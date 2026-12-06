package com.lingo.web;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.exception.ValidationException;
import com.lingo.importer.CourseImporter;
import com.lingo.importer.ImportError;
import com.lingo.importer.ImportReport;
import com.lingo.importer.StudentImporter;
import com.lingo.logging.AuditLogger;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Enrollment;
import com.lingo.model.Language;
import com.lingo.model.Student;
import com.lingo.model.TargetAudience;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * REST API handler exposing Lingo Phase 1 services over /api/* with JSON payloads and binary file import.
 */
public class LingoApiHandler implements HttpHandler {
    private static final int MAX_JSON_BYTES = 1024 * 1024;
    private static final int MAX_UPLOAD_BYTES = 20 * 1024 * 1024;
    private static final Pattern LOG_PATTERN = Pattern.compile(
            "^\\[([^\\]]+)\\]\\s+\\[([^\\]]+)\\]\\s+\\[([^\\]]+)\\]\\s+id=([^\\s|]+)\\s*\\|\\s*(.*)$"
    );
    private static final Set<String> SAMPLE_ALLOWLIST = new HashSet<>(Arrays.asList(
            "courses_sample.xlsx",
            "courses_sample.csv",
            "students_sample.xlsx",
            "students_sample.csv"
    ));

    private final CourseService courseService;
    private final StudentService studentService;
    private final EnrollmentService enrollmentService;
    private final CourseImporter courseImporter;
    private final StudentImporter studentImporter;
    private final AuditLogger auditLogger;
    private final Path sampleDir;

    public LingoApiHandler(
            CourseService courseService,
            StudentService studentService,
            EnrollmentService enrollmentService,
            CourseImporter courseImporter,
            StudentImporter studentImporter,
            AuditLogger auditLogger,
            Path sampleDir) {
        this.courseService = courseService;
        this.studentService = studentService;
        this.enrollmentService = enrollmentService;
        this.courseImporter = courseImporter;
        this.studentImporter = studentImporter;
        this.auditLogger = auditLogger;
        this.sampleDir = sampleDir;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
            if ("OPTIONS".equals(method)) {
                HttpUtils.sendEmpty(exchange, 204);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            Map<String, String> query = HttpUtils.parseQueryParams(exchange.getRequestURI());

            if ("/api/overview".equals(path) && "GET".equals(method)) {
                handleOverview(exchange);
            } else if ("/api/courses".equals(path) && "GET".equals(method)) {
                handleListCourses(exchange, query);
            } else if ("/api/courses".equals(path) && "POST".equals(method)) {
                handleCreateCourse(exchange);
            } else if (path.startsWith("/api/courses/") && path.contains("/students")) {
                handleCourseStudentsRoute(exchange, method, path);
            } else if (path.startsWith("/api/courses/") && "PUT".equals(method)) {
                String code = extractTailSegment(path, "/api/courses/");
                handleUpdateCourse(exchange, code);
            } else if (path.startsWith("/api/courses/") && "DELETE".equals(method)) {
                String code = extractTailSegment(path, "/api/courses/");
                handleDeleteCourse(exchange, code);
            } else if ("/api/students".equals(path) && "GET".equals(method)) {
                handleListStudents(exchange, query);
            } else if ("/api/students".equals(path) && "POST".equals(method)) {
                handleCreateStudent(exchange);
            } else if (path.startsWith("/api/students/") && path.endsWith("/courses") && "GET".equals(method)) {
                String id = extractMiddleSegment(path, "/api/students/", "/courses");
                handleGetStudentCourses(exchange, id);
            } else if (path.startsWith("/api/students/") && "PUT".equals(method)) {
                String id = extractTailSegment(path, "/api/students/");
                handleUpdateStudent(exchange, id);
            } else if (path.startsWith("/api/students/") && "DELETE".equals(method)) {
                String id = extractTailSegment(path, "/api/students/");
                handleDeleteStudent(exchange, id);
            } else if ("/api/import/courses".equals(path) && "POST".equals(method)) {
                handleImport(exchange, query, true);
            } else if ("/api/import/students".equals(path) && "POST".equals(method)) {
                handleImport(exchange, query, false);
            } else if ("/api/logs".equals(path) && "GET".equals(method)) {
                handleLogs(exchange, query);
            } else if ("/api/logs".equals(path) && "DELETE".equals(method)) {
                handleClearLogs(exchange);
            } else if (path.startsWith("/api/samples/") && "GET".equals(method)) {
                String sampleName = extractTailSegment(path, "/api/samples/");
                handleDownloadSample(exchange, sampleName);
            } else {
                Map<String, Object> notFound = new LinkedHashMap<>();
                notFound.put("error", "Khong tim thay API endpoint: " + method + " " + path);
                notFound.put("status", 404);
                HttpUtils.sendJson(exchange, 404, notFound);
            }
        } catch (Throwable ex) {
            HttpUtils.sendError(exchange, ex);
        }
    }

    private void handleOverview(HttpExchange exchange) throws IOException {
        List<Course> courses = courseService.findAll();
        List<Student> students = studentService.findAll();
        CenterPolicy policy = courseService.getPolicy();

        double totalHours = 0.0;
        Map<String, Integer> byLanguage = new LinkedHashMap<>();
        for (Language lang : Language.values()) {
            byLanguage.put(lang.getDisplayName(), 0);
        }
        for (Course c : courses) {
            totalHours += c.getTotalHours();
            String key = c.getLanguage().getDisplayName();
            byLanguage.put(key, byLanguage.get(key) + 1);
        }

        Map<String, Integer> byAudience = new LinkedHashMap<>();
        for (TargetAudience audience : TargetAudience.values()) {
            byAudience.put(audience.getDisplayName(), 0);
        }
        for (Student s : students) {
            String key = s.getAudience().getDisplayName();
            byAudience.put(key, byAudience.get(key) + 1);
        }

        Map<String, Object> policyMap = new LinkedHashMap<>();
        policyMap.put("maxCourseCodeLength", policy.getMaxCourseCodeLength());
        policyMap.put("minMinutesPerSession", policy.getMinMinutesPerSession());
        policyMap.put("maxMinutesPerSession", policy.getMaxMinutesPerSession());
        policyMap.put("minStudentsPerCourse", policy.getMinStudentsPerCourse());
        policyMap.put("maxStudentsPerCourse", policy.getMaxStudentsPerCourse());
        policyMap.put("minTuitionFee", policy.getMinTuitionFee());
        policyMap.put("maxTuitionFee", policy.getMaxTuitionFee());
        policyMap.put("maxTotalCourses", policy.getMaxTotalCourses());
        policyMap.put("maxNoteLength", policy.getMaxNoteLength());

        Map<String, List<Map<String, Object>>> levelsByLanguage = new LinkedHashMap<>();
        for (Language lang : Language.values()) {
            List<Map<String, Object>> levelItems = new ArrayList<>();
            for (int lv = 1; lv <= lang.getMaxLevel(); lv++) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("value", lv);
                item.put("code", lang.getLevelCode(lv));
                item.put("label", lang.getLevelLabel(lv));
                levelItems.add(item);
            }
            levelsByLanguage.put(lang.name(), levelItems);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("coursesCount", courses.size());
        res.put("maxTotalCourses", policy.getMaxTotalCourses());
        res.put("activeStudentsCount", studentService.countActiveStudents());
        res.put("totalProfilesCreated", studentService.getTotalProfilesCreated());
        res.put("totalEnrollments", enrollmentService.countAllEnrollments());
        res.put("totalTrainingHours", Math.round(totalHours * 100.0) / 100.0);
        res.put("byLanguage", byLanguage);
        res.put("byAudience", byAudience);
        res.put("policy", policyMap);
        res.put("levelsByLanguage", levelsByLanguage);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleListCourses(HttpExchange exchange, Map<String, String> query) throws IOException {
        String keyword = query.getOrDefault("q", "");
        String langRaw = query.getOrDefault("lang", "").trim();
        String levelRaw = query.getOrDefault("level", "").trim();
        String sort = query.getOrDefault("sort", "code");

        Language language = langRaw.isEmpty() ? null : Language.fromText(langRaw);
        Integer level = null;
        if (!levelRaw.isEmpty()) {
            if (language != null) {
                level = language.parseLevel(levelRaw);
            } else {
                try {
                    level = Integer.parseInt(levelRaw);
                } catch (NumberFormatException ex) {
                    throw new ValidationException("Loc trinh do (level) phai la so nguyen.");
                }
            }
        }

        List<Course> filtered = courseService.search(keyword, language, level);
        Comparator<Course> comparator = resolveCourseComparator(sort);
        if (comparator != null) {
            filtered.sort(comparator);
        }

        Map<String, Integer> enrolledCounts = enrollmentService.countByCourseMap();
        List<Map<String, Object>> items = new ArrayList<>(filtered.size());
        for (Course course : filtered) {
            int enrolledCount = enrolledCounts.getOrDefault(course.getCourseCode(), 0);
            items.add(courseToMap(course, enrolledCount));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", items.size());
        res.put("totalCoursesActive", courseService.count());
        res.put("maxTotalCourses", courseService.getPolicy().getMaxTotalCourses());
        res.put("items", items);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleCreateCourse(HttpExchange exchange) throws IOException {
        Map<String, Object> body = JsonCodec.parseObject(HttpUtils.readUtf8Body(exchange, MAX_JSON_BYTES));
        CenterPolicy policy = courseService.getPolicy();

        String code = JsonCodec.reqString(body, "courseCode", "Ma khoa hoc");
        String name = JsonCodec.reqString(body, "courseName", "Ten khoa hoc");
        Language language = Language.fromText(JsonCodec.reqString(body, "language", "Ngon ngu"));
        int level = parseCourseLevel(body, language);
        int totalSessions = JsonCodec.reqInt(body, "totalSessions", "So buoi hoc");
        int minutesPerSession = JsonCodec.reqInt(body, "minutesPerSession", "So phut moi buoi");
        long tuitionFee = JsonCodec.reqLong(body, "tuitionFee", "Hoc phi");
        int maxStudents = JsonCodec.reqInt(body, "maxStudents", "Si so toi da");
        CourseSchedule schedule = CourseSchedule.of(
                JsonCodec.reqString(body, "studyDays", "Thu hoc"),
                JsonCodec.reqString(body, "startDate", "Ngay khai giang"),
                JsonCodec.reqString(body, "startTime", "Gio hoc"),
                policy
        );

        Course course = new Course(
                code, name, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule, policy
        );
        int enrolledCount = 0;
        if (body.containsKey("initialStudentIds")) {
            List<String> initialStudentIds = extractStringList(body.get("initialStudentIds"), "Danh sach hoc vien ban dau");
            List<Enrollment> createdEnrollments = enrollmentService.createCourseWithInitialStudents(course, initialStudentIds);
            enrolledCount = createdEnrollments.size();
        } else {
            courseService.addCourse(course);
        }
        HttpUtils.sendJson(exchange, 201, courseToMap(course, enrolledCount));
    }

    private void handleUpdateCourse(HttpExchange exchange, String rawCode) throws IOException {
        Map<String, Object> body = JsonCodec.parseObject(HttpUtils.readUtf8Body(exchange, MAX_JSON_BYTES));
        CenterPolicy policy = courseService.getPolicy();

        String name = JsonCodec.reqString(body, "courseName", "Ten khoa hoc");
        Language language = Language.fromText(JsonCodec.reqString(body, "language", "Ngon ngu"));
        int level = parseCourseLevel(body, language);
        int totalSessions = JsonCodec.reqInt(body, "totalSessions", "So buoi hoc");
        int minutesPerSession = JsonCodec.reqInt(body, "minutesPerSession", "So phut moi buoi");
        long tuitionFee = JsonCodec.reqLong(body, "tuitionFee", "Hoc phi");
        int maxStudents = JsonCodec.reqInt(body, "maxStudents", "Si so toi da");
        CourseSchedule schedule = CourseSchedule.of(
                JsonCodec.reqString(body, "studyDays", "Thu hoc"),
                JsonCodec.reqString(body, "startDate", "Ngay khai giang"),
                JsonCodec.reqString(body, "startTime", "Gio hoc"),
                policy
        );

        Course updated = courseService.updateCourse(
                rawCode, name, language, level, totalSessions,
                minutesPerSession, tuitionFee, maxStudents, schedule
        );
        int enrolledCount = enrollmentService.countStudentsInCourse(updated.getCourseCode());
        HttpUtils.sendJson(exchange, 200, courseToMap(updated, enrolledCount));
    }

    private void handleDeleteCourse(HttpExchange exchange, String rawCode) throws IOException {
        enrollmentService.removeAllByCourse(rawCode);
        courseService.deleteCourse(rawCode);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("deleted", true);
        res.put("courseCode", rawCode.trim().toUpperCase(Locale.ROOT));
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleListStudents(HttpExchange exchange, Map<String, String> query) throws IOException {
        String keyword = query.getOrDefault("q", "");
        String audienceRaw = query.getOrDefault("audience", "").trim();
        String sort = query.getOrDefault("sort", "id_asc");
        int page = parsePositiveIntOrDefault(query.get("page"), 1);
        int size = clamp(parsePositiveIntOrDefault(query.get("size"), 20), 1, 200);

        TargetAudience audience = audienceRaw.isEmpty() ? null : TargetAudience.fromText(audienceRaw);
        List<Student> filtered = studentService.search(keyword, audience);
        Comparator<Student> comparator = resolveStudentComparator(sort);
        if (comparator != null) {
            filtered.sort(comparator);
        }

        int totalFiltered = filtered.size();
        int totalPages = Math.max(1, (totalFiltered + size - 1) / size);
        int safePage = Math.min(page, totalPages);
        int fromIndex = (safePage - 1) * size;
        int toIndex = Math.min(fromIndex + size, totalFiltered);

        Map<String, List<Course>> coursesByStudent = enrollmentService.coursesByStudentMap();
        List<Map<String, Object>> items = new ArrayList<>(Math.max(0, toIndex - fromIndex));
        for (int i = fromIndex; i < toIndex; i++) {
            Student s = filtered.get(i);
            List<Course> enrolled = coursesByStudent.getOrDefault(s.getStudentId(), Collections.emptyList());
            items.add(studentToMap(s, enrolled));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("totalFiltered", totalFiltered);
        res.put("activeCount", studentService.countActiveStudents());
        res.put("totalProfilesCreated", studentService.getTotalProfilesCreated());
        res.put("page", safePage);
        res.put("size", size);
        res.put("totalPages", totalPages);
        res.put("items", items);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleCreateStudent(HttpExchange exchange) throws IOException {
        Map<String, Object> body = JsonCodec.parseObject(HttpUtils.readUtf8Body(exchange, MAX_JSON_BYTES));
        String fullName = JsonCodec.reqString(body, "fullName", "Ho ten hoc vien");
        int birthYear = JsonCodec.reqInt(body, "birthYear", "Nam sinh");
        String phone = JsonCodec.reqString(body, "phoneNumber", "So dien thoai");
        TargetAudience audience = TargetAudience.fromText(JsonCodec.reqString(body, "audience", "Doi tuong"));
        String note = JsonCodec.optString(body, "note");

        Student created = studentService.createStudentManually(fullName, birthYear, phone, audience, note);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("student", studentToMap(created));
        res.put("activeCount", studentService.countActiveStudents());
        res.put("totalProfilesCreated", studentService.getTotalProfilesCreated());
        HttpUtils.sendJson(exchange, 201, res);
    }

    private void handleUpdateStudent(HttpExchange exchange, String rawId) throws IOException {
        Map<String, Object> body = JsonCodec.parseObject(HttpUtils.readUtf8Body(exchange, MAX_JSON_BYTES));
        String fullName = JsonCodec.reqString(body, "fullName", "Ho ten hoc vien");
        int birthYear = JsonCodec.reqInt(body, "birthYear", "Nam sinh");
        String phone = JsonCodec.reqString(body, "phoneNumber", "So dien thoai");
        TargetAudience audience = TargetAudience.fromText(JsonCodec.reqString(body, "audience", "Doi tuong"));
        String note = JsonCodec.optString(body, "note");

        Student updated = studentService.updateStudent(rawId, fullName, birthYear, phone, audience, note);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("student", studentToMap(updated));
        res.put("activeCount", studentService.countActiveStudents());
        res.put("totalProfilesCreated", studentService.getTotalProfilesCreated());
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleDeleteStudent(HttpExchange exchange, String rawId) throws IOException {
        enrollmentService.removeAllByStudent(rawId);
        studentService.deleteStudent(rawId);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("deleted", true);
        res.put("studentId", rawId.trim().toUpperCase(Locale.ROOT));
        res.put("activeCount", studentService.countActiveStudents());
        res.put("totalProfilesCreated", studentService.getTotalProfilesCreated());
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleCourseStudentsRoute(HttpExchange exchange, String method, String path) throws IOException {
        String tail = path.substring("/api/courses/".length());
        int studentsIdx = tail.indexOf("/students");
        if (studentsIdx <= 0) {
            sendNotFound(exchange, method, path);
            return;
        }
        String courseCode = HttpUtils.urlDecode(tail.substring(0, studentsIdx));
        String rest = tail.substring(studentsIdx + "/students".length());

        if (rest.isEmpty() && "GET".equals(method)) {
            handleGetCourseStudents(exchange, courseCode);
        } else if (rest.isEmpty() && "POST".equals(method)) {
            handleAddCourseStudents(exchange, courseCode);
        } else if (rest.startsWith("/") && rest.length() > 1 && "DELETE".equals(method)) {
            String studentId = HttpUtils.urlDecode(rest.substring(1));
            handleRemoveCourseStudent(exchange, courseCode, studentId);
        } else {
            sendNotFound(exchange, method, path);
        }
    }

    private void handleGetCourseStudents(HttpExchange exchange, String rawCode) throws IOException {
        Course course = courseService.findByCode(rawCode)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay khoa hoc co ma: " + rawCode));
        List<Enrollment> enrollments = enrollmentService.findEnrollmentsByCourse(course.getCourseCode());
        Map<String, String> enrolledAtMap = new LinkedHashMap<>();
        for (Enrollment e : enrollments) {
            enrolledAtMap.put(e.getStudentId(), e.formatEnrolledAt());
        }

        List<Student> students = enrollmentService.findStudentsInCourse(course.getCourseCode());
        List<Map<String, Object>> items = new ArrayList<>(students.size());
        for (Student s : students) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("studentId", s.getStudentId());
            row.put("fullName", s.getFullName());
            row.put("birthYear", s.getBirthYear());
            row.put("phoneNumber", s.getPhoneNumber());
            row.put("audience", s.getAudience().name());
            row.put("audienceDisplay", s.getAudience().getDisplayName());
            row.put("enrolledAt", enrolledAtMap.getOrDefault(s.getStudentId(), ""));
            items.add(row);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("courseCode", course.getCourseCode());
        res.put("courseName", course.getCourseName());
        res.put("languageDisplay", course.getLanguage().getDisplayName());
        res.put("levelCode", course.getLevelCode());
        res.put("maxStudents", course.getMaxStudents());
        res.put("enrolledCount", students.size());
        res.put("scheduleSummary", course.getSchedule().formatSummary(course.getMinutesPerSession()));
        res.put("items", items);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleAddCourseStudents(HttpExchange exchange, String rawCode) throws IOException {
        Map<String, Object> body = JsonCodec.parseObject(HttpUtils.readUtf8Body(exchange, MAX_JSON_BYTES));
        List<Enrollment> added;
        if (body.containsKey("studentIds")) {
            List<String> ids = extractStringList(body.get("studentIds"), "Danh sach ma hoc vien");
            added = enrollmentService.enrollBatch(rawCode, ids);
        } else {
            String studentId = JsonCodec.reqString(body, "studentId", "Ma hoc vien");
            added = Collections.singletonList(enrollmentService.enroll(rawCode, studentId));
        }

        String normCode = rawCode.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("enrolled", added.size());
        res.put("courseCode", normCode);
        res.put("enrolledCount", enrollmentService.countStudentsInCourse(normCode));
        HttpUtils.sendJson(exchange, 201, res);
    }

    private void handleRemoveCourseStudent(HttpExchange exchange, String rawCode, String rawStudentId) throws IOException {
        enrollmentService.unenroll(rawCode, rawStudentId);
        String normCode = rawCode.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("unenrolled", true);
        res.put("courseCode", normCode);
        res.put("studentId", rawStudentId.trim().toUpperCase(Locale.ROOT));
        res.put("enrolledCount", enrollmentService.countStudentsInCourse(normCode));
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleGetStudentCourses(HttpExchange exchange, String rawId) throws IOException {
        Student student = studentService.findById(rawId)
                .orElseThrow(() -> new EntityNotFoundException("Khong tim thay hoc vien co ma: " + rawId));
        List<Enrollment> enrollments = enrollmentService.findEnrollmentsByStudent(student.getStudentId());
        Map<String, String> enrolledAtMap = new LinkedHashMap<>();
        for (Enrollment e : enrollments) {
            enrolledAtMap.put(e.getCourseCode(), e.formatEnrolledAt());
        }

        List<Course> courses = enrollmentService.findCoursesOfStudent(student.getStudentId());
        List<Map<String, Object>> items = new ArrayList<>(courses.size());
        for (Course c : courses) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("courseCode", c.getCourseCode());
            row.put("courseName", c.getCourseName());
            row.put("languageDisplay", c.getLanguage().getDisplayName());
            row.put("level", c.getLevel());
            row.put("levelCode", c.getLevelCode());
            row.put("scheduleSummary", c.getSchedule().formatSummary(c.getMinutesPerSession()));
            row.put("enrolledAt", enrolledAtMap.getOrDefault(c.getCourseCode(), ""));
            items.add(row);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("studentId", student.getStudentId());
        res.put("fullName", student.getFullName());
        res.put("enrolledCount", courses.size());
        res.put("items", items);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private static void sendNotFound(HttpExchange exchange, String method, String path) throws IOException {
        Map<String, Object> notFound = new LinkedHashMap<>();
        notFound.put("error", "Khong tim thay API endpoint: " + method + " " + path);
        notFound.put("status", 404);
        HttpUtils.sendJson(exchange, 404, notFound);
    }

    private static String extractMiddleSegment(String path, String prefix, String suffix) {
        String middle = path.substring(prefix.length(), path.length() - suffix.length());
        return HttpUtils.urlDecode(middle);
    }

    private static List<String> extractStringList(Object raw, String label) {
        if (!(raw instanceof List<?>)) {
            throw new ValidationException(label + " phai la mot mang JSON.");
        }
        List<?> rawList = (List<?>) raw;
        List<String> result = new ArrayList<>(rawList.size());
        for (Object item : rawList) {
            if (item != null) {
                String text = String.valueOf(item).trim();
                if (!text.isEmpty()) {
                    result.add(text);
                }
            }
        }
        return result;
    }

    private void handleImport(HttpExchange exchange, Map<String, String> query, boolean isCourseImport)
            throws IOException {
        String rawName = query.getOrDefault("filename", "");
        if (rawName.isEmpty()) {
            String headerName = exchange.getRequestHeaders().getFirst("X-File-Name");
            rawName = headerName == null ? "" : HttpUtils.urlDecode(headerName);
        }
        String safeName = sanitizeUploadFilename(rawName);
        byte[] fileBytes = HttpUtils.readRawBytes(exchange, MAX_UPLOAD_BYTES);
        if (fileBytes.length == 0) {
            throw new ValidationException("File upload bi rong.");
        }

        Path tempDir = Files.createTempDirectory("lingo-upload-");
        Path tempFile = tempDir.resolve(safeName);
        try {
            Files.write(tempFile, fileBytes);
            ImportReport report = isCourseImport
                    ? courseImporter.importFromFile(tempFile)
                    : studentImporter.importFromFile(tempFile);
            HttpUtils.sendJson(exchange, 200, reportToMap(report));
        } finally {
            Files.deleteIfExists(tempFile);
            Files.deleteIfExists(tempDir);
        }
    }

    private void handleLogs(HttpExchange exchange, Map<String, String> query) throws IOException {
        int limit = clamp(parsePositiveIntOrDefault(query.get("limit"), 100), 1, 500);
        String actionFilter = query.getOrDefault("action", "").trim().toUpperCase(Locale.ROOT);
        String entityFilter = query.getOrDefault("entity", "").trim().toUpperCase(Locale.ROOT);

        List<String> rawLines = auditLogger.readRecentLogs(2000);
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = rawLines.size() - 1; i >= 0 && items.size() < limit; i--) {
            String line = rawLines.get(i);
            Map<String, Object> parsed = parseLogLine(line);
            String action = String.valueOf(parsed.get("action"));
            String entity = String.valueOf(parsed.get("entity"));
            if (!actionFilter.isEmpty() && !actionFilter.equalsIgnoreCase(action)) {
                continue;
            }
            if (!entityFilter.isEmpty() && !entityFilter.equalsIgnoreCase(entity)) {
                continue;
            }
            items.add(parsed);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("count", items.size());
        res.put("items", items);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private void handleClearLogs(HttpExchange exchange) throws IOException {
        int clearedCount = auditLogger.clearLogs();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("cleared", true);
        res.put("clearedCount", clearedCount);
        HttpUtils.sendJson(exchange, 200, res);
    }

    private static int parseCourseLevel(Map<String, Object> body, Language language) {
        Object raw = body.get("level");
        if (raw == null) {
            throw new ValidationException("Trinh do (level) khong duoc de trong.");
        }
        if (raw instanceof Number) {
            int numeric = JsonCodec.reqInt(body, "level", "Trinh do (level)");
            language.validateLevel(numeric);
            return numeric;
        }
        return language.parseLevel(String.valueOf(raw));
    }

    private void handleDownloadSample(HttpExchange exchange, String sampleName) throws IOException {
        if (!SAMPLE_ALLOWLIST.contains(sampleName)) {
            Map<String, Object> notFound = new LinkedHashMap<>();
            notFound.put("error", "Khong tim thay file mau: " + sampleName);
            notFound.put("status", 404);
            HttpUtils.sendJson(exchange, 404, notFound);
            return;
        }
        Path file = sampleDir.resolve(sampleName).normalize();
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            Map<String, Object> notFound = new LinkedHashMap<>();
            notFound.put("error", "File mau chua duoc tao tren may chu: " + sampleName);
            notFound.put("status", 404);
            HttpUtils.sendJson(exchange, 404, notFound);
            return;
        }
        byte[] bytes = Files.readAllBytes(file);
        String contentType = sampleName.endsWith(".xlsx")
                ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                : "text/csv; charset=utf-8";
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + sampleName + "\"");
        HttpUtils.sendBytes(exchange, 200, bytes);
    }

    private static String extractTailSegment(String path, String prefix) {
        String encoded = path.substring(prefix.length());
        int slash = encoded.indexOf('/');
        if (slash >= 0) {
            encoded = encoded.substring(0, slash);
        }
        return HttpUtils.urlDecode(encoded);
    }

    private static String sanitizeUploadFilename(String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) {
            throw new ValidationException("Thieu ten file upload (?filename=...).");
        }
        String normalized = rawName.trim().replace('\\', '/');
        String baseName = Paths.get(normalized).getFileName().toString();
        if (baseName.isEmpty() || baseName.contains("..")) {
            throw new ValidationException("Ten file upload khong hop le: " + rawName);
        }
        String lower = baseName.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".xlsx") && !lower.endsWith(".csv")) {
            throw new ValidationException("Chi ho tro file dinh dang .xlsx hoac .csv: " + baseName);
        }
        return baseName;
    }

    private static Comparator<Course> resolveCourseComparator(String sort) {
        switch (sort) {
            case "fee_asc":
                return Comparator.comparingLong(Course::getTuitionFee).thenComparing(Course::getCourseCode);
            case "fee_desc":
                return Comparator.comparingLong(Course::getTuitionFee).reversed().thenComparing(Course::getCourseCode);
            case "hours_desc":
                return Comparator.comparingDouble(Course::getTotalHours).reversed().thenComparing(Course::getCourseCode);
            case "level_asc":
                return Comparator.comparingInt(Course::getLevel).thenComparing(Course::getCourseCode);
            case "date_asc":
                return Comparator.comparing((Course c) -> c.getSchedule().getStartDate())
                        .thenComparing(Course::getCourseCode);
            case "code":
            default:
                return Comparator.comparing(Course::getCourseCode);
        }
    }

    private static Comparator<Student> resolveStudentComparator(String sort) {
        switch (sort) {
            case "id_desc":
                return Student.BY_ID_ASC.reversed();
            case "name_asc":
                return Comparator.comparing(Student::getFullName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Student.BY_ID_ASC);
            case "birthYear_asc":
                return Comparator.comparingInt(Student::getBirthYear).thenComparing(Student.BY_ID_ASC);
            case "birthYear_desc":
                return Comparator.comparingInt(Student::getBirthYear).reversed().thenComparing(Student.BY_ID_ASC);
            case "id_asc":
            default:
                return Student.BY_ID_ASC;
        }
    }

    private static Map<String, Object> courseToMap(Course c, int enrolledCount) {
        CourseSchedule s = c.getSchedule();
        List<String> dayCodes = new ArrayList<>();
        for (DayOfWeek day : s.getStudyDays()) {
            dayCodes.add(day.name());
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("courseCode", c.getCourseCode());
        map.put("courseName", c.getCourseName());
        map.put("language", c.getLanguage().name());
        map.put("languageDisplay", c.getLanguage().getDisplayName());
        map.put("level", c.getLevel());
        map.put("levelCode", c.getLevelCode());
        map.put("levelLabel", c.getLevelLabel());
        map.put("totalSessions", c.getTotalSessions());
        map.put("minutesPerSession", c.getMinutesPerSession());
        map.put("totalHours", Math.round(c.getTotalHours() * 100.0) / 100.0);
        map.put("tuitionFee", c.getTuitionFee());
        map.put("maxStudents", c.getMaxStudents());
        map.put("enrolledCount", enrolledCount);
        map.put("studyDays", s.formatStudyDays());
        map.put("studyDayCodes", dayCodes);
        map.put("startDate", s.formatStartDate());
        map.put("startTime", s.formatStartTime());
        map.put("endTime", s.getEndTime(c.getMinutesPerSession()).format(CourseSchedule.DISPLAY_TIME_FORMATTER));
        map.put("scheduleSummary", s.formatSummary(c.getMinutesPerSession()));
        return map;
    }

    private static Map<String, Object> studentToMap(Student s) {
        return studentToMap(s, Collections.emptyList());
    }

    private static Map<String, Object> studentToMap(Student s, List<Course> enrolledCourses) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("studentId", s.getStudentId());
        map.put("fullName", s.getFullName());
        map.put("birthYear", s.getBirthYear());
        map.put("phoneNumber", s.getPhoneNumber());
        map.put("audience", s.getAudience().name());
        map.put("audienceDisplay", s.getAudience().getDisplayName());
        map.put("note", s.getNote());
        List<Map<String, Object>> courseBadges = new ArrayList<>(enrolledCourses.size());
        for (Course c : enrolledCourses) {
            Map<String, Object> cMap = new LinkedHashMap<>();
            cMap.put("courseCode", c.getCourseCode());
            cMap.put("courseName", c.getCourseName());
            cMap.put("languageDisplay", c.getLanguage().getDisplayName());
            cMap.put("levelCode", c.getLevelCode());
            cMap.put("scheduleSummary", c.getSchedule().formatSummary(c.getMinutesPerSession()));
            courseBadges.add(cMap);
        }
        map.put("enrolledCount", courseBadges.size());
        map.put("enrolledCourses", courseBadges);
        return map;
    }

    private static Map<String, Object> reportToMap(ImportReport report) {
        List<Map<String, Object>> errList = new ArrayList<>(report.getErrors().size());
        for (ImportError err : report.getErrors()) {
            Map<String, Object> eMap = new LinkedHashMap<>();
            eMap.put("rowNumber", err.getRowNumber());
            eMap.put("reason", err.getReason());
            eMap.put("rawData", err.getRawData());
            errList.add(eMap);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("sourceFile", report.getSourceFile());
        map.put("totalRows", report.getTotalRows());
        map.put("successCount", report.getSuccessCount());
        map.put("errorCount", report.getErrorCount());
        map.put("errors", errList);
        return map;
    }

    private static Map<String, Object> parseLogLine(String line) {
        Map<String, Object> map = new LinkedHashMap<>();
        Matcher m = LOG_PATTERN.matcher(line);
        if (m.matches()) {
            map.put("timestamp", m.group(1));
            map.put("action", m.group(2));
            map.put("entity", m.group(3));
            map.put("entityId", m.group(4));
            map.put("detail", m.group(5));
        } else {
            map.put("timestamp", "");
            map.put("action", "INFO");
            map.put("entity", "-");
            map.put("entityId", "-");
            map.put("detail", line);
        }
        return map;
    }

    private static int parsePositiveIntOrDefault(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val > 0 ? val : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
