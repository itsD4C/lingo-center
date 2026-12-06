package com.lingo;

import com.lingo.config.CenterPolicy;
import com.lingo.importer.CourseImporter;
import com.lingo.importer.CsvFileReader;
import com.lingo.importer.StudentImporter;
import com.lingo.importer.TabularFileReader;
import com.lingo.importer.XlsxFileReader;
import com.lingo.logging.AuditLogger;
import com.lingo.logging.FileAuditLogger;
import com.lingo.model.StudentIdGenerator;
import com.lingo.repository.CsvFileCourseRepository;
import com.lingo.repository.CsvFileEnrollmentRepository;
import com.lingo.repository.CsvFileStudentRepository;
import com.lingo.repository.MetadataStore;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;
import com.lingo.ui.ConsoleApp;
import com.lingo.ui.CourseMenu;
import com.lingo.ui.ImportMenu;
import com.lingo.ui.InputHelper;
import com.lingo.ui.StudentMenu;

import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/**
 * Application composition root wiring configuration, repositories, services, importers, and console UI.
 */
public class Main {
    public static void main(String[] args) {
        configureUtf8Console();

        CenterPolicy policy = CenterPolicy.defaultPolicy();
        Path dataDir = Paths.get("data");
        Path logsDir = Paths.get("logs");

        AuditLogger auditLogger = new FileAuditLogger(logsDir.resolve("audit.log"));
        MetadataStore metadataStore = new MetadataStore(dataDir.resolve("metadata.properties"));
        CsvFileCourseRepository courseRepo = new CsvFileCourseRepository(dataDir.resolve("courses.csv"), policy);
        CsvFileStudentRepository studentRepo = new CsvFileStudentRepository(dataDir.resolve("students.csv"), policy);
        CsvFileEnrollmentRepository enrollmentRepo = new CsvFileEnrollmentRepository(dataDir.resolve("enrollments.csv"), policy);

        StudentIdGenerator idGenerator = new StudentIdGenerator();
        CourseService courseService = new CourseService(courseRepo, policy, auditLogger);
        StudentService studentService = new StudentService(studentRepo, idGenerator, metadataStore, policy, auditLogger);
        EnrollmentService enrollmentService = new EnrollmentService(enrollmentRepo, courseService, studentService, auditLogger);

        List<TabularFileReader> readers = Arrays.asList(new XlsxFileReader(), new CsvFileReader());
        CourseImporter courseImporter = new CourseImporter(readers, courseService);
        StudentImporter studentImporter = new StudentImporter(readers, studentService);

        InputHelper input = new InputHelper();
        CourseMenu courseMenu = new CourseMenu(courseService, studentService, enrollmentService, input);
        StudentMenu studentMenu = new StudentMenu(studentService, courseService, enrollmentService, input);
        ImportMenu importMenu = new ImportMenu(courseImporter, studentImporter, input);

        ConsoleApp app = new ConsoleApp(
                courseService, studentService, enrollmentService, auditLogger,
                courseMenu, studentMenu, importMenu, input
        );
        app.run();
    }

    private static void configureUtf8Console() {
        try {
            System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8.name()));
            System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8.name()));
        } catch (UnsupportedEncodingException ignored) {
            // UTF-8 is always supported on standard JVMs
        }
    }
}
