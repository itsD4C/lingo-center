package com.lingo;

import com.lingo.config.CenterPolicy;
import com.lingo.importer.CourseImporter;
import com.lingo.importer.CsvFileReader;
import com.lingo.importer.StudentImporter;
import com.lingo.importer.TabularFileReader;
import com.lingo.importer.XlsxFileReader;
import com.lingo.logging.AuditLogger;
import com.lingo.logging.FileAuditLogger;
import com.lingo.model.Student;
import com.lingo.model.StudentIdGenerator;
import com.lingo.repository.CsvCodec;
import com.lingo.repository.CsvFileCourseRepository;
import com.lingo.repository.CsvFileEnrollmentRepository;
import com.lingo.repository.CsvFileStudentRepository;
import com.lingo.repository.MetadataStore;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;
import com.lingo.web.JsonCodec;
import com.lingo.web.LingoWebServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Self-contained integration test suite verifying LingoWebServer HTTP static serving,
 * REST CRUD, strict validation (HTTP 400/409/404), binary .xlsx import, audit logs, and 10k pagination.
 */
public class WebApiTestSuite {
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("lingo-web-test-");
        try {
            runTest("1. Static Files & Path Traversal Protection", () -> withServer(tempRoot.resolve("s1"), baseUrl -> {
                HttpResp index = request("GET", baseUrl + "/", null, null);
                assertEquals(200, index.status, "GET / returns 200");
                assertTrue(index.bodyString().contains("Lingo Center"), "index.html contains Lingo Center");

                HttpResp css = request("GET", baseUrl + "/styles.css", null, null);
                assertEquals(200, css.status, "GET /styles.css returns 200");

                HttpResp js = request("GET", baseUrl + "/app.js", null, null);
                assertEquals(200, js.status, "GET /app.js returns 200");

                HttpResp traversal = request("GET", baseUrl + "/../cont.md", null, null);
                assertTrue(traversal.status == 403 || traversal.status == 404,
                        "Path traversal blocked (status=" + traversal.status + ")");
            }));

            runTest("2. Overview & Course CRUD + Strict Validation (31/04, Negative Tuition, Audit Log)",
                    () -> withServer(tempRoot.resolve("s2"), baseUrl -> {
                        HttpResp ov = request("GET", baseUrl + "/api/overview", null, null);
                        assertEquals(200, ov.status, "Overview 200");
                        Map<String, Object> ovJson = JsonCodec.parseObject(ov.bodyString());
                        assertEquals(200L, ovJson.get("maxTotalCourses"), "Policy maxTotalCourses=200");
                        assertTrue(ov.bodyString().contains("\"levelsByLanguage\"") && ov.bodyString().contains("N5"),
                                "Overview exposes language-specific level lists");

                        // Valid create
                        Map<String, Object> c1 = new LinkedHashMap<>();
                        c1.put("courseCode", "EN101");
                        c1.put("courseName", "IELTS Foundation");
                        c1.put("language", "ENGLISH");
                        c1.put("level", 1);
                        c1.put("totalSessions", 24);
                        c1.put("minutesPerSession", 90);
                        c1.put("tuitionFee", 3500000L);
                        c1.put("maxStudents", 20);
                        c1.put("studyDays", "T2, T4, T6");
                        c1.put("startDate", "15/05/2026");
                        c1.put("startTime", "18:30");

                        HttpResp createResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(c1).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, createResp.status, "POST valid course -> 201");
                        Map<String, Object> created = JsonCodec.parseObject(createResp.bodyString());
                        assertEquals("EN101", created.get("courseCode"), "Created code");
                        assertEquals(36.0, ((Number) created.get("totalHours")).doubleValue(), 0.001, "Total hours=36.0");

                        // Strict date 31/04/2026 -> 400
                        Map<String, Object> badDate = new LinkedHashMap<>(c1);
                        badDate.put("courseCode", "EN102");
                        badDate.put("startDate", "31/04/2026");
                        HttpResp badDateResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(badDate).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(400, badDateResp.status, "Invalid date 31/04/2026 -> 400");

                        // Negative tuition -> 400
                        Map<String, Object> negFee = new LinkedHashMap<>(c1);
                        negFee.put("courseCode", "EN103");
                        negFee.put("tuitionFee", -1000);
                        HttpResp negFeeResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(negFee).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(400, negFeeResp.status, "Negative tuition -> 400");

                        // Duplicate code -> 409
                        HttpResp dupResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(c1).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(409, dupResp.status, "Duplicate courseCode -> 409");

                        // Update EN101 -> 200 and verify audit log
                        Map<String, Object> upd = new LinkedHashMap<>(c1);
                        upd.put("courseName", "IELTS Pro");
                        upd.put("tuitionFee", 4500000L);
                        HttpResp updResp = request("PUT", baseUrl + "/api/courses/EN101",
                                JsonCodec.toJson(upd).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(200, updResp.status, "PUT course -> 200");

                        HttpResp logsResp = request("GET", baseUrl + "/api/logs?action=UPDATE&entity=COURSE", null, null);
                        assertEquals(200, logsResp.status, "GET logs -> 200");
                        assertTrue(logsResp.bodyString().contains("BEFORE:") && logsResp.bodyString().contains("AFTER:"),
                                "Audit log contains BEFORE and AFTER for course update");

                        // Delete EN101 -> 200, second delete -> 404
                        HttpResp delResp = request("DELETE", baseUrl + "/api/courses/EN101", null, null);
                        assertEquals(200, delResp.status, "DELETE course -> 200");
                        HttpResp delAgain = request("DELETE", baseUrl + "/api/courses/EN101", null, null);
                        assertEquals(404, delAgain.status, "DELETE missing course -> 404");

                        // Language-specific level validation via API: JP accepts N4 (2), rejects 6
                        Map<String, Object> jpValid = new LinkedHashMap<>(c1);
                        jpValid.put("courseCode", "JP401");
                        jpValid.put("language", "JAPANESE");
                        jpValid.put("level", "N4");
                        HttpResp jpOk = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(jpValid).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, jpOk.status, "POST JP course with level N4 -> 201");
                        Map<String, Object> jpCreated = JsonCodec.parseObject(jpOk.bodyString());
                        assertEquals(2L, jpCreated.get("level"), "JP N4 maps to level 2");
                        assertEquals("N4", jpCreated.get("levelCode"), "JP levelCode is N4");

                        Map<String, Object> jpBad = new LinkedHashMap<>(jpValid);
                        jpBad.put("courseCode", "JP402");
                        jpBad.put("level", 6);
                        HttpResp jpBadResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(jpBad).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(400, jpBadResp.status, "POST JP course with level 6 -> 400");

                        // DELETE /api/logs clears all audit logs
                        HttpResp clearResp = request("DELETE", baseUrl + "/api/logs", null, null);
                        assertEquals(200, clearResp.status, "DELETE /api/logs -> 200");
                        Map<String, Object> clearJson = JsonCodec.parseObject(clearResp.bodyString());
                        assertEquals(Boolean.TRUE, clearJson.get("cleared"), "cleared=true");
                        assertTrue(((Number) clearJson.get("clearedCount")).intValue() >= 3, "clearedCount >= 3");

                        HttpResp afterClear = request("GET", baseUrl + "/api/logs", null, null);
                        assertEquals(200, afterClear.status, "GET /api/logs after clear -> 200");
                        assertEquals(0L, JsonCodec.parseObject(afterClear.bodyString()).get("count"), "Log count is 0 after clear");
                    }));

            runTest("3. Student CRUD, Phone Validation & Cumulative Profile Counter via API",
                    () -> withServer(tempRoot.resolve("s3"), baseUrl -> {
                        Map<String, Object> st = new LinkedHashMap<>();
                        st.put("fullName", "Nguyen Van An");
                        st.put("birthYear", 2002);
                        st.put("phoneNumber", "0912345678");
                        st.put("audience", "UNIVERSITY_STUDENT");
                        st.put("note", "Lop toi");

                        HttpResp createResp = request("POST", baseUrl + "/api/students",
                                JsonCodec.toJson(st).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, createResp.status, "POST student -> 201");
                        Map<String, Object> created = JsonCodec.parseObject(createResp.bodyString());
                        assertEquals(1L, created.get("totalProfilesCreated"), "totalProfilesCreated=1");
                        @SuppressWarnings("unchecked")
                        Map<String, Object> stObj = (Map<String, Object>) created.get("student");
                        assertEquals("HV0001", stObj.get("studentId"), "Auto-generated ID HV0001");

                        // Invalid VN phone -> 400 and counter unchanged
                        Map<String, Object> badPhone = new LinkedHashMap<>(st);
                        badPhone.put("phoneNumber", "0123456789");
                        HttpResp badPhoneResp = request("POST", baseUrl + "/api/students",
                                JsonCodec.toJson(badPhone).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(400, badPhoneResp.status, "Bad VN phone -> 400");

                        // Update HV0001 -> 200 and counter still 1
                        Map<String, Object> upd = new LinkedHashMap<>(st);
                        upd.put("fullName", "Nguyen Van An Updated");
                        upd.put("phoneNumber", "0987654321");
                        HttpResp updResp = request("PUT", baseUrl + "/api/students/HV0001",
                                JsonCodec.toJson(upd).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(200, updResp.status, "PUT student -> 200");
                        Map<String, Object> updJson = JsonCodec.parseObject(updResp.bodyString());
                        assertEquals(1L, updJson.get("totalProfilesCreated"), "Update preserves counter=1");

                        HttpResp logsResp = request("GET", baseUrl + "/api/logs?action=UPDATE&entity=STUDENT", null, null);
                        assertTrue(logsResp.bodyString().contains("BEFORE:") && logsResp.bodyString().contains("AFTER:"),
                                "Audit log records student BEFORE/AFTER");

                        // Delete HV0001 -> activeCount=0, totalProfilesCreated=1
                        HttpResp delResp = request("DELETE", baseUrl + "/api/students/HV0001", null, null);
                        assertEquals(200, delResp.status, "DELETE student -> 200");
                        Map<String, Object> delJson = JsonCodec.parseObject(delResp.bodyString());
                        assertEquals(0L, delJson.get("activeCount"), "Active count=0");
                        assertEquals(1L, delJson.get("totalProfilesCreated"), "Cumulative count stays 1");
                    }));

            runTest("4. Binary .xlsx Upload Import (Courses & Students Sample Files)",
                    () -> withServer(tempRoot.resolve("s4"), baseUrl -> {
                        byte[] courseXlsx = Files.readAllBytes(Paths.get("sample-data", "courses_sample.xlsx"));
                        HttpResp cImp = request("POST", baseUrl + "/api/import/courses?filename=courses_sample.xlsx",
                                courseXlsx, "application/octet-stream");
                        assertEquals(200, cImp.status, "Course XLSX upload -> 200");
                        Map<String, Object> cRep = JsonCodec.parseObject(cImp.bodyString());
                        assertEquals(16L, cRep.get("totalRows"), "Courses totalRows=16");
                        assertEquals(4L, cRep.get("successCount"), "Courses successCount=4");
                        assertEquals(12L, cRep.get("errorCount"), "Courses errorCount=12");

                        byte[] studentXlsx = Files.readAllBytes(Paths.get("sample-data", "students_sample.xlsx"));
                        HttpResp sImp = request("POST", baseUrl + "/api/import/students?filename=students_sample.xlsx",
                                studentXlsx, "application/octet-stream");
                        assertEquals(200, sImp.status, "Student XLSX upload -> 200");
                        Map<String, Object> sRep = JsonCodec.parseObject(sImp.bodyString());
                        assertEquals(11L, sRep.get("totalRows"), "Students totalRows=11");
                        assertEquals(4L, sRep.get("successCount"), "Students successCount=4");
                        assertEquals(7L, sRep.get("errorCount"), "Students errorCount=7");
                    }));

            runTest("5. 10,000-Student Upload & Server-Side Pagination",
                    () -> withServer(tempRoot.resolve("s5"), baseUrl -> {
                        StringBuilder csv = new StringBuilder();
                        csv.append('\uFEFF');
                        csv.append("MaHocVien,HoTen,NamSinh,SoDienThoai,DoiTuong,GhiChu\n");
                        for (int i = 1; i <= 10_000; i++) {
                            String id = i < 10_000 ? String.format("HV%04d", i) : "HV" + i;
                            csv.append(CsvCodec.encodeRow(Arrays.asList(
                                    id, "Hoc Vien " + i, "2001", "0912345678", "Sinh vien", "Web 10k"
                            ))).append('\n');
                        }
                        byte[] csvBytes = csv.toString().getBytes(StandardCharsets.UTF_8);
                        HttpResp imp = request("POST", baseUrl + "/api/import/students?filename=students_10k.csv",
                                csvBytes, "application/octet-stream");
                        assertEquals(200, imp.status, "10k CSV upload -> 200");
                        Map<String, Object> impJson = JsonCodec.parseObject(imp.bodyString());
                        assertEquals(10_000L, impJson.get("successCount"), "10k imported");

                        HttpResp page500 = request("GET", baseUrl + "/api/students?page=500&size=20&sort=id_asc", null, null);
                        assertEquals(200, page500.status, "GET page 500 -> 200");
                        Map<String, Object> pageJson = JsonCodec.parseObject(page500.bodyString());
                        assertEquals(10_000L, pageJson.get("totalFiltered"), "totalFiltered=10000");
                        assertEquals(500L, pageJson.get("totalPages"), "totalPages=500");
                        @SuppressWarnings("unchecked")
                        List<Object> items = (List<Object>) pageJson.get("items");
                        assertEquals(20, items.size(), "Page 500 has 20 items");
                        @SuppressWarnings("unchecked")
                        Map<String, Object> firstOnPage = (Map<String, Object>) items.get(0);
                        @SuppressWarnings("unchecked")
                        Map<String, Object> lastOnPage = (Map<String, Object>) items.get(19);
                        assertEquals("HV9981", firstOnPage.get("studentId"), "First on page 500 is HV9981");
                        assertEquals("HV10000", lastOnPage.get("studentId"), "Last on page 500 is HV10000");
                    }));

            runTest("6. Enrollment API (Create Course >=1 Student, Add/Remove Student, Student Courses, Conflict)",
                    () -> withServer(tempRoot.resolve("s6"), baseUrl -> {
                        // Create 2 students
                        Map<String, Object> st1 = new LinkedHashMap<>();
                        st1.put("fullName", "Nguyen Van An");
                        st1.put("birthYear", 2002);
                        st1.put("phoneNumber", "0912345678");
                        st1.put("audience", "UNIVERSITY_STUDENT");
                        HttpResp r1 = request("POST", baseUrl + "/api/students",
                                JsonCodec.toJson(st1).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, r1.status, "Create HV0001 -> 201");

                        Map<String, Object> st2 = new LinkedHashMap<>();
                        st2.put("fullName", "Tran Thi Binh");
                        st2.put("birthYear", 1998);
                        st2.put("phoneNumber", "0387654321");
                        st2.put("audience", "WORKING_ADULT");
                        HttpResp r2 = request("POST", baseUrl + "/api/students",
                                JsonCodec.toJson(st2).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, r2.status, "Create HV0002 -> 201");

                        // Create course with empty initialStudentIds -> 400
                        Map<String, Object> cEmpty = new LinkedHashMap<>();
                        cEmpty.put("courseCode", "EN101");
                        cEmpty.put("courseName", "English A1");
                        cEmpty.put("language", "ENGLISH");
                        cEmpty.put("level", 1);
                        cEmpty.put("totalSessions", 20);
                        cEmpty.put("minutesPerSession", 90);
                        cEmpty.put("tuitionFee", 3500000L);
                        cEmpty.put("maxStudents", 2);
                        cEmpty.put("studyDays", "T2, T4");
                        cEmpty.put("startDate", "15/05/2026");
                        cEmpty.put("startTime", "18:00");
                        cEmpty.put("initialStudentIds", new ArrayList<>());
                        HttpResp emptyResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(cEmpty).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(400, emptyResp.status, "POST course with empty initialStudentIds -> 400");

                        // Create EN101 with HV0001 -> 201, enrolledCount=1
                        Map<String, Object> cValid = new LinkedHashMap<>(cEmpty);
                        cValid.put("initialStudentIds", Arrays.asList("HV0001"));
                        HttpResp okResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(cValid).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, okResp.status, "POST course with HV0001 -> 201");
                        assertEquals(1L, JsonCodec.parseObject(okResp.bodyString()).get("enrolledCount"), "enrolledCount=1");

                        // Add HV0002 to EN101 -> 201, enrolledCount=2
                        Map<String, Object> enrollBody = new LinkedHashMap<>();
                        enrollBody.put("studentId", "HV0002");
                        HttpResp addStu = request("POST", baseUrl + "/api/courses/EN101/students",
                                JsonCodec.toJson(enrollBody).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, addStu.status, "POST /api/courses/EN101/students -> 201");
                        assertEquals(2L, JsonCodec.parseObject(addStu.bodyString()).get("enrolledCount"), "enrolledCount=2");

                        // Duplicate HV0002 -> 409
                        HttpResp dupStu = request("POST", baseUrl + "/api/courses/EN101/students",
                                JsonCodec.toJson(enrollBody).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(409, dupStu.status, "Duplicate enroll -> 409");

                        // Create non-overlapping JP201 with HV0001 -> 201 (HV0001 takes 2 courses)
                        Map<String, Object> jp201 = new LinkedHashMap<>(cValid);
                        jp201.put("courseCode", "JP201");
                        jp201.put("courseName", "Japanese N4");
                        jp201.put("language", "JAPANESE");
                        jp201.put("level", "N4");
                        jp201.put("studyDays", "T3, T5");
                        jp201.put("startTime", "18:00");
                        jp201.put("initialStudentIds", Arrays.asList("HV0001"));
                        HttpResp jpResp = request("POST", baseUrl + "/api/courses",
                                JsonCodec.toJson(jp201).getBytes(StandardCharsets.UTF_8), "application/json");
                        assertEquals(201, jpResp.status, "POST JP201 with HV0001 -> 201");

                        // GET /api/students/HV0001/courses -> 2 courses
                        HttpResp stuCourses = request("GET", baseUrl + "/api/students/HV0001/courses", null, null);
                        assertEquals(200, stuCourses.status, "GET student courses -> 200");
                        assertEquals(2L, JsonCodec.parseObject(stuCourses.bodyString()).get("enrolledCount"), "HV0001 enrolled in 2 courses");

                        // GET /api/students includes enrolledCourses badges
                        HttpResp stuList = request("GET", baseUrl + "/api/students?q=HV0001", null, null);
                        assertTrue(stuList.bodyString().contains("EN101") && stuList.bodyString().contains("JP201"),
                                "Student list includes EN101 & JP201 badges");

                        // GET /api/courses/EN101/students -> 2 students
                        HttpResp courseStus = request("GET", baseUrl + "/api/courses/EN101/students", null, null);
                        assertEquals(200, courseStus.status, "GET course students -> 200");
                        assertEquals(2L, JsonCodec.parseObject(courseStus.bodyString()).get("enrolledCount"), "EN101 has 2 students");

                        // DELETE /api/courses/EN101/students/HV0002 -> 200
                        HttpResp unenrollResp = request("DELETE", baseUrl + "/api/courses/EN101/students/HV0002", null, null);
                        assertEquals(200, unenrollResp.status, "Unenroll HV0002 -> 200");
                        assertEquals(1L, JsonCodec.parseObject(unenrollResp.bodyString()).get("enrolledCount"), "EN101 has 1 student left");
                    }));
        } finally {
            deleteRecursively(tempRoot);
        }

        System.out.println("\n=======================================================");
        System.out.println("WEB API TEST RESULT: " + passed + " PASSED, " + failed + " FAILED.");
        System.out.println("=======================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void withServer(Path workDir, ServerConsumer fn) throws Exception {
        Files.createDirectories(workDir);
        Student.initTotalProfilesCreated(0);
        CenterPolicy policy = CenterPolicy.defaultPolicy();
        AuditLogger auditLogger = new FileAuditLogger(workDir.resolve("logs/audit.log"));
        MetadataStore metadataStore = new MetadataStore(workDir.resolve("data/metadata.properties"));
        CsvFileCourseRepository courseRepo = new CsvFileCourseRepository(workDir.resolve("data/courses.csv"), policy);
        CsvFileStudentRepository studentRepo = new CsvFileStudentRepository(workDir.resolve("data/students.csv"), policy);
        CsvFileEnrollmentRepository enrollmentRepo = new CsvFileEnrollmentRepository(workDir.resolve("data/enrollments.csv"), policy);
        StudentIdGenerator idGenerator = new StudentIdGenerator();
        CourseService courseService = new CourseService(courseRepo, policy, auditLogger);
        StudentService studentService = new StudentService(studentRepo, idGenerator, metadataStore, policy, auditLogger);
        EnrollmentService enrollmentService = new EnrollmentService(enrollmentRepo, courseService, studentService, auditLogger);

        List<TabularFileReader> readers = Arrays.asList(new XlsxFileReader(), new CsvFileReader());
        CourseImporter courseImporter = new CourseImporter(readers, courseService);
        StudentImporter studentImporter = new StudentImporter(readers, studentService);

        LingoWebServer server = new LingoWebServer(
                0,
                courseService,
                studentService,
                enrollmentService,
                courseImporter,
                studentImporter,
                auditLogger,
                Paths.get("web"),
                Paths.get("sample-data")
        );
        server.start();
        try {
            fn.accept("http://127.0.0.1:" + server.getPort());
        } finally {
            server.stop(0);
        }
    }

    private static HttpResp request(String method, String urlStr, byte[] body, String contentType) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(10000);
        if (contentType != null) {
            conn.setRequestProperty("Content-Type", contentType);
        }
        if (body != null) {
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }
        }
        int status = conn.getResponseCode();
        InputStream stream = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        byte[] respBytes = stream == null ? new byte[0] : readAll(stream);
        return new HttpResp(status, respBytes);
    }

    private static byte[] readAll(InputStream is) throws IOException {
        try (InputStream in = is; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = in.read(buf)) != -1) {
                out.write(buf, 0, r);
            }
            return out.toByteArray();
        }
    }

    private static void runTest(String name, ThrowingRunnable test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable ex) {
            failed++;
            System.out.println("[FAIL] " + name + " -> " + ex.getMessage());
            ex.printStackTrace(System.out);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + " | Expected: <" + expected + "> but was: <" + actual + ">");
        }
    }

    private static void assertEquals(double expected, double actual, double delta, String message) {
        if (Math.abs(expected - actual) > delta) {
            throw new AssertionError(message + " | Expected: <" + expected + "> but was: <" + actual + ">");
        }
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        List<Path> paths = new ArrayList<>();
        Files.walk(dir).forEach(paths::add);
        paths.sort(Comparator.reverseOrder());
        for (Path p : paths) {
            Files.deleteIfExists(p);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @FunctionalInterface
    private interface ServerConsumer {
        void accept(String baseUrl) throws Exception;
    }

    private static final class HttpResp {
        private final int status;
        private final byte[] bytes;

        private HttpResp(int status, byte[] bytes) {
            this.status = status;
            this.bytes = bytes;
        }

        private String bodyString() {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
}
