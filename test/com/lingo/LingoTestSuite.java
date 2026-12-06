package com.lingo;

import com.lingo.config.CenterPolicy;
import com.lingo.exception.CapacityExceededException;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.exception.ValidationException;
import com.lingo.importer.CourseImporter;
import com.lingo.importer.CsvFileReader;
import com.lingo.importer.ImportReport;
import com.lingo.importer.StudentImporter;
import com.lingo.importer.TabularFileReader;
import com.lingo.importer.XlsxFileReader;
import com.lingo.logging.FileAuditLogger;
import com.lingo.model.Course;
import com.lingo.model.CourseSchedule;
import com.lingo.model.Language;
import com.lingo.model.Student;
import com.lingo.model.StudentIdGenerator;
import com.lingo.model.TargetAudience;
import com.lingo.repository.CsvFileCourseRepository;
import com.lingo.repository.CsvFileEnrollmentRepository;
import com.lingo.repository.CsvFileStudentRepository;
import com.lingo.repository.MetadataStore;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Self-contained automated test suite verifying all Lingo Phase 1 business rules,
 * strict date/schedule parsing, audit logging, Excel/CSV error reporting, persistence, and 10k-row performance.
 */
public class LingoTestSuite {
    private static final CenterPolicy POLICY = CenterPolicy.defaultPolicy();
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("lingo-test-suite-");
        try {
            runTest("1. Course & Schedule Validation (Strict Dates, Tuition, Minutes, MaxStudents)",
                    LingoTestSuite::testCourseAndScheduleValidation);
            runTest("2. Student Validation (VN Phone, BirthYear, Note 200, HV9999 -> HV10000)",
                    LingoTestSuite::testStudentValidationAndIdExpansion);
            runTest("3. TotalProfilesCreated Integrity & Persistence Across Restart",
                    () -> testProfileCounterAndPersistence(tempRoot.resolve("t3")));
            runTest("4. Atomic Update Safety & Audit Log Verification (ADD/UPDATE BEFORE->AFTER)",
                    () -> testAtomicUpdateAndAuditLog(tempRoot.resolve("t4")));
            runTest("5. Course Capacity Limit (200 Courses Allowed, 201st Rejected) & Duplicate Rules",
                    () -> testCourseCapacityAndUniqueness(tempRoot.resolve("t5")));
            runTest("6. Import Sample CSV & XLSX (Error Reporting, Skip Bad Rows, Sync ID Gen)",
                    () -> testCsvAndXlsxImportWithErrors(tempRoot.resolve("t6")));
            runTest("7. XLSX Numeric Date/Time Serial & InlineStr Parsing",
                    () -> testXlsxExcelSerialDateAndTime(tempRoot.resolve("t7")));
            runTest("8. 10,000-Student Batch Import Performance & Reload (< 5s)",
                    () -> testTenThousandStudentImportPerformance(tempRoot.resolve("t8")));
            runTest("9. Many-to-Many Enrollment (Create Course >=1 Student, Capacity, Conflict, Cascade Delete)",
                    () -> testManyToManyEnrollment(tempRoot.resolve("t9")));
        } finally {
            deleteRecursively(tempRoot);
        }

        System.out.println("\n=======================================================");
        System.out.println("TEST RESULT: " + passed + " PASSED, " + failed + " FAILED.");
        System.out.println("=======================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testCourseAndScheduleValidation() {
        CourseSchedule validSchedule = CourseSchedule.of("T2, T4, T6", "15/05/2026", "18:30", POLICY);
        assertEquals("T2, T4, T6", validSchedule.formatStudyDays(), "Formatted days");
        assertEquals("15/05/2026", validSchedule.formatStartDate(), "Formatted date");
        assertEquals("18:30", validSchedule.formatStartTime(), "Formatted time");

        Course validMin = new Course("KR00", "Free Intro", Language.KOREAN, 1, 1, 45, 0L, 1, validSchedule, POLICY);
        assertEquals(0.75, validMin.getTotalHours(), 0.0001, "45m * 1 session = 0.75h");

        Course validMax = new Course("JP9999", "VIP Intensive", Language.JAPANESE, 5, 40, 180, 30_000_000L, 30, validSchedule, POLICY);
        assertEquals(120.0, validMax.getTotalHours(), 0.0001, "180m * 40 sessions = 120.0h");

        // Strict calendar checks
        CourseSchedule leap = CourseSchedule.of("CN", "29/02/2024", "09:00", POLICY);
        assertEquals("29/02/2024", leap.formatStartDate(), "Leap year 2024 allowed");

        assertThrows(ValidationException.class, () -> CourseSchedule.of("T2", "31/04/2026", "18:00", POLICY), "31/04 must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("T2", "29/02/2025", "18:00", POLICY), "29/02/2025 non-leap must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("T2", "30/02/2026", "18:00", POLICY), "30/02 must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("T2", "15/05/2026", "25:00", POLICY), "25:00 must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("T2", "15/05/2026", "18:60", POLICY), "18:60 must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("T9", "15/05/2026", "18:00", POLICY), "T9 must fail");
        assertThrows(ValidationException.class, () -> CourseSchedule.of("", "15/05/2026", "18:00", POLICY), "Empty days must fail");

        // Course constraints
        assertThrows(ValidationException.class, () -> new Course("TOOLONG1", "Name", Language.ENGLISH, 1, 10, 90, 1_000_000L, 15, validSchedule, POLICY), "Code > 6");
        assertThrows(ValidationException.class, () -> new Course("EN 01", "Name", Language.ENGLISH, 1, 10, 90, 1_000_000L, 15, validSchedule, POLICY), "Space in code");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 90, -1L, 15, validSchedule, POLICY), "Negative tuition");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 90, 30_000_001L, 15, validSchedule, POLICY), "Tuition > 30M");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 44, 1_000_000L, 15, validSchedule, POLICY), "Minutes < 45");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 181, 1_000_000L, 15, validSchedule, POLICY), "Minutes > 180");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 90, 1_000_000L, 0, validSchedule, POLICY), "MaxStudents < 1");
        assertThrows(ValidationException.class, () -> new Course("EN01", "Name", Language.ENGLISH, 1, 10, 90, 1_000_000L, 31, validSchedule, POLICY), "MaxStudents > 30");

        // Language-specific level rules (EN: 1..6 A1..C2, JP: 1..5 N5..N1, KR: 1..6 TOPIK 1..6)
        assertEquals(1, Language.ENGLISH.parseLevel("A1"), "EN A1 -> 1");
        assertEquals(6, Language.ENGLISH.parseLevel("C2"), "EN C2 -> 6");
        assertEquals(2, Language.JAPANESE.parseLevel("N4"), "JP N4 -> 2");
        assertEquals(5, Language.JAPANESE.parseLevel("N1"), "JP N1 -> 5");
        assertEquals(6, Language.KOREAN.parseLevel("TOPIK 6"), "KR TOPIK 6 -> 6");
        assertEquals("N1", validMax.getLevelCode(), "JP level 5 code is N1");
        assertThrows(ValidationException.class, () -> new Course("JP06", "Bad JP Lv", Language.JAPANESE, 6, 10, 90, 1_000_000L, 15, validSchedule, POLICY), "JP level 6 must fail");
        assertThrows(ValidationException.class, () -> new Course("EN07", "Bad EN Lv", Language.ENGLISH, 7, 10, 90, 1_000_000L, 15, validSchedule, POLICY), "EN level 7 must fail");
        assertThrows(ValidationException.class, () -> Language.JAPANESE.parseLevel("A1"), "EN code A1 rejected for JP");
    }

    private static void testStudentValidationAndIdExpansion() {
        Student.initTotalProfilesCreated(0);
        String note200 = SampleDataGenerator.repeat('x', 200);
        Student s = Student.createNew("hv0001", "Nguyen Van A", 2000, "0912345678", TargetAudience.UNIVERSITY_STUDENT, note200, POLICY);
        assertEquals("HV0001", s.getStudentId(), "Uppercase normalized ID");
        assertEquals(200, s.getNote().length(), "200-char note accepted");

        assertThrows(ValidationException.class, () -> Student.createNew("SV0001", "Name", 2000, "0912345678", TargetAudience.KIDS, "", POLICY), "Wrong ID prefix");
        assertThrows(ValidationException.class, () -> Student.createNew("HV123", "Name", 2000, "0912345678", TargetAudience.KIDS, "", POLICY), "3 digits ID");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 2000, "0123456789", TargetAudience.KIDS, "", POLICY), "Invalid VN prefix 01");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 2000, "0000000000", TargetAudience.KIDS, "", POLICY), "Invalid phone 00");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 2000, "09123456", TargetAudience.KIDS, "", POLICY), "Short phone");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 1919, "0912345678", TargetAudience.KIDS, "", POLICY), "BirthYear < 1920");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 2026, "0912345678", TargetAudience.KIDS, "", POLICY), "Age < 3");
        assertThrows(ValidationException.class, () -> Student.createNew("HV0002", "Name", 2000, "0912345678", TargetAudience.KIDS, SampleDataGenerator.repeat('y', 201), POLICY), "Note > 200");

        StudentIdGenerator gen = new StudentIdGenerator();
        assertEquals("HV0001", gen.nextId(), "First ID");
        gen.syncWithExistingId("HV9999");
        assertEquals("HV10000", gen.nextId(), "Seamless expansion past 9999");
    }

    private static void testProfileCounterAndPersistence(Path dir) {
        Student.initTotalProfilesCreated(0);
        StudentService svc1 = createStudentService(dir);
        Student a = svc1.createStudentManually("Le A", 2001, "0987654321", TargetAudience.UNIVERSITY_STUDENT, "Note 1");
        Student b = svc1.createStudentManually("Tran B", 1995, "0387654321", TargetAudience.WORKING_ADULT, "");
        assertEquals("HV0001", a.getStudentId(), "Manual ID 1");
        assertEquals("HV0002", b.getStudentId(), "Manual ID 2");
        assertEquals(2, svc1.getTotalProfilesCreated(), "2 created");

        // Failed create must NOT increment counter
        assertThrows(ValidationException.class,
                () -> svc1.createStudentManually("Bad Phone", 2001, "0123456789", TargetAudience.KIDS, ""),
                "Invalid manual student must fail");
        assertEquals(2, svc1.getTotalProfilesCreated(), "Failed create leaves counter at 2");

        // Update must NOT increment counter
        svc1.updateStudent("HV0001", "Le A Updated", 2001, "0987654322", TargetAudience.WORKING_ADULT, "Updated");
        assertEquals(2, svc1.getTotalProfilesCreated(), "Update leaves counter at 2");

        // Delete must NOT decrement counter
        svc1.deleteStudent("HV0002");
        assertEquals(1, svc1.countActiveStudents(), "Active count = 1 after delete");
        assertEquals(2, svc1.getTotalProfilesCreated(), "Cumulative created stays 2 after delete");

        // Simulate app restart (rehydrate from CSV + MetadataStore)
        Student.initTotalProfilesCreated(0);
        StudentService svc2 = createStudentService(dir);
        assertEquals(1, svc2.countActiveStudents(), "Reloaded active = 1");
        assertEquals(2, svc2.getTotalProfilesCreated(), "Reloaded cumulative created = 2");
        Student c = svc2.createStudentManually("Pham C", 2016, "0771112233", TargetAudience.KIDS, "");
        assertEquals("HV0003", c.getStudentId(), "Sequence preserved across restart");
        assertEquals(3, svc2.getTotalProfilesCreated(), "Counter increments to 3");
    }

    private static void testAtomicUpdateAndAuditLog(Path dir) throws IOException {
        Student.initTotalProfilesCreated(0);
        FileAuditLogger logger = new FileAuditLogger(dir.resolve("logs/audit.log"));
        CourseService courseSvc = new CourseService(
                new CsvFileCourseRepository(dir.resolve("data/courses.csv"), POLICY), POLICY, logger
        );
        StudentService studentSvc = new StudentService(
                new CsvFileStudentRepository(dir.resolve("data/students.csv"), POLICY),
                new StudentIdGenerator(),
                new MetadataStore(dir.resolve("data/metadata.properties")),
                POLICY,
                logger
        );

        CourseSchedule s1 = CourseSchedule.of("T2, T4", "15/05/2026", "18:30", POLICY);
        courseSvc.addCourse(new Course("EN101", "IELTS Foundation", Language.ENGLISH, 1, 20, 90, 4_000_000L, 15, s1, POLICY));

        // Attempt invalid update (negative tuition) -> original must stay untouched
        assertThrows(ValidationException.class,
                () -> courseSvc.updateCourse("EN101", "IELTS New", Language.ENGLISH, 2, 24, 90, -500L, 20, s1),
                "Negative tuition update rejected");
        Course unchangedCourse = courseSvc.findByCode("EN101").orElseThrow(AssertionError::new);
        assertEquals("IELTS Foundation", unchangedCourse.getCourseName(), "Atomic rollback kept old name");
        assertEquals(4_000_000L, unchangedCourse.getTuitionFee(), "Atomic rollback kept old tuition");

        // Valid update -> BEFORE/AFTER written to audit.log
        CourseSchedule s2 = CourseSchedule.of("T3, T5", "20/06/2026", "19:00", POLICY);
        courseSvc.updateCourse("EN101", "IELTS Pro", Language.ENGLISH, 2, 24, 120, 5_500_000L, 20, s2);

        Student st = studentSvc.createStudentManually("Do Minh", 2003, "0911223344", TargetAudience.UNIVERSITY_STUDENT, "Old note");
        assertThrows(ValidationException.class,
                () -> studentSvc.updateStudent(st.getStudentId(), "Do Minh Moi", 2003, "0111223344", TargetAudience.WORKING_ADULT, "New"),
                "Invalid phone update rejected");
        assertEquals("0911223344", studentSvc.findById(st.getStudentId()).orElseThrow(AssertionError::new).getPhoneNumber(),
                "Student atomic rollback kept old phone");

        studentSvc.updateStudent(st.getStudentId(), "Do Minh Moi", 2003, "0911223399", TargetAudience.WORKING_ADULT, "New note");

        String logContent = new String(Files.readAllBytes(logger.getLogFile()), StandardCharsets.UTF_8);
        assertTrue(logContent.contains("[ADD] [COURSE] id=EN101"), "Audit log contains ADD COURSE");
        assertTrue(logContent.contains("[UPDATE] [COURSE] id=EN101 | BEFORE:") && logContent.contains("AFTER:"),
                "Audit log contains UPDATE COURSE BEFORE/AFTER");
        assertTrue(logContent.contains("[ADD] [STUDENT] id=HV0001"), "Audit log contains ADD STUDENT");
        assertTrue(logContent.contains("[UPDATE] [STUDENT] id=HV0001 | BEFORE:") && logContent.contains("AFTER:"),
                "Audit log contains UPDATE STUDENT BEFORE/AFTER");

        // Clear all logs frees file completely and allows fresh writes afterwards
        int clearedCount = logger.clearLogs();
        assertTrue(clearedCount >= 4, "clearLogs returns number of cleared lines");
        assertEquals(0, logger.readRecentLogs(100).size(), "Logs are empty after clearLogs");
        logger.log("ADD", "COURSE", "POST1", "fresh entry after clear");
        assertEquals(1, logger.readRecentLogs(100).size(), "Logger writes cleanly after clearLogs");
    }

    private static void testCourseCapacityAndUniqueness(Path dir) {
        CourseService courseSvc = new CourseService(
                new CsvFileCourseRepository(dir.resolve("data/courses.csv"), POLICY),
                POLICY,
                new FileAuditLogger(dir.resolve("logs/audit.log"))
        );
        CourseSchedule schedule = CourseSchedule.of("T2, T4", "10/05/2026", "18:00", POLICY);
        List<Course> batch = new ArrayList<>();
        for (int i = 1; i <= 200; i++) {
            // Same course name & language & level allowed as long as courseCode is unique!
            batch.add(new Course("C" + String.format("%03d", i), "Tieng Anh Co Ban", Language.ENGLISH, 1, 20, 90, 2_000_000L, 20, schedule, POLICY));
        }
        courseSvc.addCoursesBatch(batch, "init.csv", 200, 0);
        assertEquals(200, courseSvc.count(), "200 courses stored");

        // Duplicate code rejected
        assertThrows(DuplicateIdException.class,
                () -> courseSvc.addCourse(new Course("C001", "Dup", Language.ENGLISH, 1, 10, 60, 1_000_000L, 10, schedule, POLICY)),
                "Duplicate courseCode must throw DuplicateIdException");

        // 201st course rejected
        assertThrows(CapacityExceededException.class,
                () -> courseSvc.addCourse(new Course("C201", "Over Limit", Language.ENGLISH, 1, 10, 60, 1_000_000L, 10, schedule, POLICY)),
                "201st course must throw CapacityExceededException");
    }

    private static void testCsvAndXlsxImportWithErrors(Path dir) throws IOException {
        Path sampleDir = dir.resolve("samples");
        Files.createDirectories(sampleDir);
        List<List<String>> courseRows = SampleDataGenerator.buildCourseSampleRows();
        List<List<String>> studentRows = SampleDataGenerator.buildStudentSampleRows();
        Path coursesCsv = sampleDir.resolve("courses.csv");
        Path coursesXlsx = sampleDir.resolve("courses.xlsx");
        Path studentsCsv = sampleDir.resolve("students.csv");
        Path studentsXlsx = sampleDir.resolve("students.xlsx");
        SampleDataGenerator.writeCsv(coursesCsv, courseRows);
        SampleDataGenerator.writeMinimalXlsx(coursesXlsx, courseRows);
        SampleDataGenerator.writeCsv(studentsCsv, studentRows);
        SampleDataGenerator.writeMinimalXlsx(studentsXlsx, studentRows);

        List<TabularFileReader> readers = Arrays.asList(new XlsxFileReader(), new CsvFileReader());

        // Test XLSX import into fresh repo 1
        Student.initTotalProfilesCreated(0);
        Path xlsxRun = dir.resolve("run-xlsx");
        CourseService cSvcXlsx = createCourseService(xlsxRun);
        StudentService sSvcXlsx = createStudentService(xlsxRun);

        ImportReport cReportXlsx = new CourseImporter(readers, cSvcXlsx).importFromFile(coursesXlsx);
        assertEquals(16, cReportXlsx.getTotalRows(), "XLSX Course total data rows");
        assertEquals(4, cReportXlsx.getSuccessCount(), "XLSX Course valid rows");
        assertEquals(12, cReportXlsx.getErrorCount(), "XLSX Course error rows");
        assertTrue(cReportXlsx.formatReport().contains("Dong 8:"), "Error report pinpoints row 8 (31/04/2026)");

        ImportReport sReportXlsx = new StudentImporter(readers, sSvcXlsx).importFromFile(studentsXlsx);
        assertEquals(11, sReportXlsx.getTotalRows(), "XLSX Student total data rows");
        assertEquals(4, sReportXlsx.getSuccessCount(), "XLSX Student valid rows");
        assertEquals(7, sReportXlsx.getErrorCount(), "XLSX Student error rows");
        // Crucial check: rejected rows must NOT inflate totalProfilesCreated!
        assertEquals(4, sSvcXlsx.getTotalProfilesCreated(), "totalProfilesCreated equals 4 valid imported students");

        // Creating manually after importing HV0001, HV0002, HV0005, HV0010 must auto-assign HV0011!
        Student manualNext = sSvcXlsx.createStudentManually("Hoang Nam", 2004, "0909888777", TargetAudience.UNIVERSITY_STUDENT, "");
        assertEquals("HV0011", manualNext.getStudentId(), "Generator synced past max imported HV0010");

        // Test CSV import into fresh repo 2
        Student.initTotalProfilesCreated(0);
        Path csvRun = dir.resolve("run-csv");
        ImportReport cReportCsv = new CourseImporter(readers, createCourseService(csvRun)).importFromFile(coursesCsv);
        ImportReport sReportCsv = new StudentImporter(readers, createStudentService(csvRun)).importFromFile(studentsCsv);
        assertEquals(4, cReportCsv.getSuccessCount(), "CSV Course valid rows");
        assertEquals(12, cReportCsv.getErrorCount(), "CSV Course error rows");
        assertEquals(4, sReportCsv.getSuccessCount(), "CSV Student valid rows");
        assertEquals(7, sReportCsv.getErrorCount(), "CSV Student error rows");
    }

    private static void testXlsxExcelSerialDateAndTime(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path xlsx = dir.resolve("excel-serial.xlsx");
        // Excel serial date: 46157 = 2026-05-15; Excel time fraction: 0.7708333333333334 = 18:30
        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                + "</Types>";
        String rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";
        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                + "</Relationships>";
        String styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<cellXfs count=\"3\">"
                + "<xf numFmtId=\"0\"/>"
                + "<xf numFmtId=\"14\"/>"
                + "<xf numFmtId=\"20\"/>"
                + "</cellXfs></styleSheet>";
        String sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
                + "<row r=\"1\">"
                + "<c r=\"A1\" t=\"inlineStr\"><is><t>MaKhoa</t></is></c>"
                + "<c r=\"B1\" t=\"inlineStr\"><is><t>TenKhoa</t></is></c>"
                + "<c r=\"C1\" t=\"inlineStr\"><is><t>NgonNgu</t></is></c>"
                + "<c r=\"D1\" t=\"inlineStr\"><is><t>TrinhDo</t></is></c>"
                + "<c r=\"E1\" t=\"inlineStr\"><is><t>SoBuoi</t></is></c>"
                + "<c r=\"F1\" t=\"inlineStr\"><is><t>SoPhutMoiBuoi</t></is></c>"
                + "<c r=\"G1\" t=\"inlineStr\"><is><t>HocPhi</t></is></c>"
                + "<c r=\"H1\" t=\"inlineStr\"><is><t>SiSoToiDa</t></is></c>"
                + "<c r=\"I1\" t=\"inlineStr\"><is><t>ThuHoc</t></is></c>"
                + "<c r=\"J1\" t=\"inlineStr\"><is><t>NgayKhaiGiang</t></is></c>"
                + "<c r=\"K1\" t=\"inlineStr\"><is><t>GioHoc</t></is></c>"
                + "</row>"
                + "<row r=\"2\">"
                + "<c r=\"A2\" t=\"inlineStr\"><is><t>EN500</t></is></c>"
                + "<c r=\"B2\" t=\"inlineStr\"><is><t>Excel Serial Test</t></is></c>"
                + "<c r=\"C2\" t=\"inlineStr\"><is><t>Tieng Anh</t></is></c>"
                + "<c r=\"D2\"><v>2</v></c>"
                + "<c r=\"E2\"><v>20</v></c>"
                + "<c r=\"F2\"><v>90</v></c>"
                + "<c r=\"G2\"><v>5.5E6</v></c>"
                + "<c r=\"H2\"><v>18.0</v></c>"
                + "<c r=\"I2\" t=\"inlineStr\"><is><t>T2, T4</t></is></c>"
                + "<c r=\"J2\" s=\"1\"><v>46157</v></c>"
                + "<c r=\"K2\" s=\"2\"><v>0.7708333333333334</v></c>"
                + "</row>"
                + "</sheetData></worksheet>";

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(xlsx), StandardCharsets.UTF_8)) {
            writeZip(zos, "[Content_Types].xml", contentTypes);
            writeZip(zos, "_rels/.rels", rootRels);
            writeZip(zos, "xl/workbook.xml", workbook);
            writeZip(zos, "xl/_rels/workbook.xml.rels", workbookRels);
            writeZip(zos, "xl/styles.xml", styles);
            writeZip(zos, "xl/worksheets/sheet1.xml", sheet);
        }

        CourseService svc = createCourseService(dir);
        ImportReport report = new CourseImporter(Arrays.asList(new XlsxFileReader()), svc).importFromFile(xlsx);
        assertEquals(1, report.getSuccessCount(), "Serial date/time and 5.5E6 numeric XLSX imported");
        Course imported = svc.findByCode("EN500").orElseThrow(AssertionError::new);
        assertEquals(5_500_000L, imported.getTuitionFee(), "5.5E6 parsed cleanly");
        assertEquals("15/05/2026", imported.getSchedule().formatStartDate(), "Excel serial 46157 -> 15/05/2026");
        assertEquals("18:30", imported.getSchedule().formatStartTime(), "Excel time 0.7708333 -> 18:30");
    }

    private static void testTenThousandStudentImportPerformance(Path dir) throws IOException {
        Files.createDirectories(dir);
        Path bigCsv = dir.resolve("students_10k.csv");
        List<List<String>> rows = new ArrayList<>(10_001);
        rows.add(Arrays.asList("MaHocVien", "HoTen", "NamSinh", "SoDienThoai", "DoiTuong", "GhiChu"));
        for (int i = 1; i <= 10_000; i++) {
            String id = i < 10_000 ? String.format("HV%04d", i) : "HV" + i;
            rows.add(Arrays.asList(id, "Hoc Vien " + i, "2000", "0912345678", "Sinh vien", "Batch 10k"));
        }
        SampleDataGenerator.writeCsv(bigCsv, rows);

        Student.initTotalProfilesCreated(0);
        StudentService svc = createStudentService(dir);
        StudentImporter importer = new StudentImporter(Arrays.asList(new CsvFileReader()), svc);

        long startMs = System.currentTimeMillis();
        ImportReport report = importer.importFromFile(bigCsv);
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertEquals(10_000, report.getSuccessCount(), "10,000 students imported");
        assertEquals(0, report.getErrorCount(), "Zero errors in 10k batch");
        assertEquals(10_000, svc.countActiveStudents(), "10,000 active students");
        assertEquals(10_000, svc.getTotalProfilesCreated(), "10,000 profiles created");
        assertTrue(elapsedMs < 5000, "10k batch import completed in " + elapsedMs + " ms (< 5000 ms)");

        // Verify next auto-generated ID is HV10001 and persistence reloads 10,000 rows cleanly
        StudentService reloaded = createStudentService(dir);
        assertEquals(10_000, reloaded.countActiveStudents(), "Reloaded 10,000 students");
        Student next = reloaded.createStudentManually("Hoc Vien Moi", 2001, "0912345678", TargetAudience.WORKING_ADULT, "");
        assertEquals("HV10001", next.getStudentId(), "Next manual ID after HV10000 is HV10001");
        System.out.println("    [Perf] 10,000-student batch import + persist took " + elapsedMs + " ms.");
    }

    private static void testManyToManyEnrollment(Path dir) {
        FileAuditLogger logger = new FileAuditLogger(dir.resolve("logs/audit.log"));
        CourseService courseSvc = new CourseService(
                new CsvFileCourseRepository(dir.resolve("data/courses.csv"), POLICY), POLICY, logger
        );
        StudentService studentSvc = new StudentService(
                new CsvFileStudentRepository(dir.resolve("data/students.csv"), POLICY),
                new StudentIdGenerator(),
                new MetadataStore(dir.resolve("data/metadata.properties")),
                POLICY,
                logger
        );
        EnrollmentService enrollSvc = new EnrollmentService(
                new CsvFileEnrollmentRepository(dir.resolve("data/enrollments.csv"), POLICY),
                courseSvc,
                studentSvc,
                logger
        );

        Student s1 = studentSvc.createStudentManually("Nguyen Van An", 2002, "0912345678", TargetAudience.UNIVERSITY_STUDENT, "");
        Student s2 = studentSvc.createStudentManually("Tran Thi Binh", 1998, "0387654321", TargetAudience.WORKING_ADULT, "");

        CourseSchedule schedMorning = CourseSchedule.of("T2, T4", "15/05/2026", "08:00", POLICY);
        CourseSchedule schedEvening = CourseSchedule.of("T3, T5", "16/05/2026", "18:30", POLICY);
        CourseSchedule schedOverlap = CourseSchedule.of("T2, T6", "18/05/2026", "09:00", POLICY);

        Course en101 = new Course("EN101", "English A1", Language.ENGLISH, 1, 20, 90, 3_000_000L, 1, schedMorning, POLICY);
        assertThrows(ValidationException.class,
                () -> enrollSvc.createCourseWithInitialStudents(en101, new ArrayList<>()),
                "Create course without initial students must fail");
        assertTrue(!courseSvc.existsByCode("EN101"), "Rejected initial enrollment leaves no orphan course");

        enrollSvc.createCourseWithInitialStudents(en101, Arrays.asList(s1.getStudentId()));
        assertEquals(1, enrollSvc.countStudentsInCourse("EN101"), "EN101 has 1 student");

        // Capacity exceeded (maxStudents = 1)
        assertThrows(CapacityExceededException.class,
                () -> enrollSvc.enroll("EN101", s2.getStudentId()),
                "Exceeding course maxStudents rejected");

        // Duplicate enrollment rejected
        assertThrows(DuplicateIdException.class,
                () -> enrollSvc.enroll("EN101", s1.getStudentId()),
                "Duplicate enrollment rejected");

        // Non-overlapping course -> student enrolls in multiple courses (N-M)
        Course jp201 = new Course("JP201", "Japanese N4", Language.JAPANESE, 2, 24, 90, 4_000_000L, 10, schedEvening, POLICY);
        enrollSvc.createCourseWithInitialStudents(jp201, Arrays.asList(s1.getStudentId(), s2.getStudentId()));
        assertEquals(2, enrollSvc.findCoursesOfStudent(s1.getStudentId()).size(), "s1 studies 2 courses");

        // Overlapping schedule rejected (T2 08:00-09:30 overlaps T2 09:00-10:30)
        Course kr101 = new Course("KR101", "Korean TOPIK 1", Language.KOREAN, 1, 20, 90, 3_500_000L, 10, schedOverlap, POLICY);
        courseSvc.addCourse(kr101);
        assertThrows(ValidationException.class,
                () -> enrollSvc.enroll("KR101", s1.getStudentId()),
                "Overlapping schedule rejected");

        // Persistence reload from enrollments.csv
        EnrollmentService reloadedEnrollSvc = new EnrollmentService(
                new CsvFileEnrollmentRepository(dir.resolve("data/enrollments.csv"), POLICY),
                courseSvc,
                studentSvc,
                logger
        );
        assertEquals(3, reloadedEnrollSvc.countAllEnrollments(), "Reloaded 3 enrollments");

        // Cascade delete
        int removed = reloadedEnrollSvc.removeAllByCourse("JP201");
        assertEquals(2, removed, "Cascade remove by course removes 2 enrollments");
        assertEquals(1, reloadedEnrollSvc.findCoursesOfStudent(s1.getStudentId()).size(), "s1 has 1 course left");
    }

    private static CourseService createCourseService(Path root) {
        return new CourseService(
                new CsvFileCourseRepository(root.resolve("data/courses.csv"), POLICY),
                POLICY,
                new FileAuditLogger(root.resolve("logs/audit.log"))
        );
    }

    private static StudentService createStudentService(Path root) {
        return new StudentService(
                new CsvFileStudentRepository(root.resolve("data/students.csv"), POLICY),
                new StudentIdGenerator(),
                new MetadataStore(root.resolve("data/metadata.properties")),
                POLICY,
                new FileAuditLogger(root.resolve("logs/audit.log"))
        );
    }

    private static void writeZip(ZipOutputStream zos, String name, String xml) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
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

    private static void assertThrows(Class<? extends Throwable> expectedType, ThrowingRunnable action, String message) {
        try {
            action.run();
        } catch (Throwable thrown) {
            if (expectedType.isInstance(thrown)) {
                return;
            }
            throw new AssertionError(message + " | Expected " + expectedType.getSimpleName()
                    + " but got " + thrown.getClass().getSimpleName() + ": " + thrown.getMessage());
        }
        throw new AssertionError(message + " | Expected " + expectedType.getSimpleName() + " to be thrown.");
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
}
