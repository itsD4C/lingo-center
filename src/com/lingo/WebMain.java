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
import com.lingo.web.LingoWebServer;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.net.BindException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

/**
 * Web UI composition root wiring the same OOP core services used by the CLI into LingoWebServer.
 */
public class WebMain {
    public static void main(String[] args) throws IOException {
        configureUtf8Console();
        int requestedPort = parsePortArg(args, 8080);

        CenterPolicy policy = CenterPolicy.defaultPolicy();
        Path dataDir = Paths.get("data");
        Path logsDir = Paths.get("logs");
        Path webDir = Paths.get("web");
        Path sampleDir = Paths.get("sample-data");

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

        LingoWebServer server = startWithFallback(
                requestedPort, courseService, studentService, enrollmentService,
                courseImporter, studentImporter, auditLogger, webDir, sampleDir
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(0);
            System.out.println("\nLingo Web Server da dung an toan.");
        }));

        System.out.println("=======================================================");
        System.out.println("  LINGO WEB UI DANG CHAY TAI: http://localhost:" + server.getPort());
        System.out.println("  Du lieu luu tai: " + dataDir.toAbsolutePath());
        System.out.println("  Nhat ky log tai: " + logsDir.resolve("audit.log").toAbsolutePath());
        System.out.println("  Nhan Ctrl+C de dung server.");
        System.out.println("=======================================================");
    }

    private static LingoWebServer startWithFallback(
            int port,
            CourseService courseService,
            StudentService studentService,
            EnrollmentService enrollmentService,
            CourseImporter courseImporter,
            StudentImporter studentImporter,
            AuditLogger auditLogger,
            Path webDir,
            Path sampleDir) throws IOException {
        try {
            LingoWebServer server = new LingoWebServer(
                    port, courseService, studentService, enrollmentService,
                    courseImporter, studentImporter, auditLogger, webDir, sampleDir
            );
            server.start();
            return server;
        } catch (BindException ex) {
            if (port == 8080) {
                LingoWebServer fallback = new LingoWebServer(
                        8081, courseService, studentService, enrollmentService,
                        courseImporter, studentImporter, auditLogger, webDir, sampleDir
                );
                fallback.start();
                return fallback;
            }
            throw ex;
        }
    }

    private static int parsePortArg(String[] args, int defaultPort) {
        if (args == null) {
            return defaultPort;
        }
        for (int i = 0; i < args.length; i++) {
            if ("--port".equals(args[i]) && i + 1 < args.length) {
                try {
                    return Integer.parseInt(args[i + 1]);
                } catch (NumberFormatException ignored) {
                    return defaultPort;
                }
            }
        }
        return defaultPort;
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
