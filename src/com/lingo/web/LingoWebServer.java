package com.lingo.web;

import com.lingo.importer.CourseImporter;
import com.lingo.importer.StudentImporter;
import com.lingo.logging.AuditLogger;
import com.lingo.service.CourseService;
import com.lingo.service.EnrollmentService;
import com.lingo.service.StudentService;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-JDK embedded HTTP server binding to localhost and serializing requests on a single worker thread
 * so repository maps, ID generation, CSV persistence, and audit logs remain strictly thread-safe.
 */
public class LingoWebServer {
    private final HttpServer server;
    private final ExecutorService executor;

    public LingoWebServer(
            int port,
            CourseService courseService,
            StudentService studentService,
            EnrollmentService enrollmentService,
            CourseImporter courseImporter,
            StudentImporter studentImporter,
            AuditLogger auditLogger,
            Path webDir,
            Path sampleDir) throws IOException {
        this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        this.executor = Executors.newSingleThreadExecutor();
        this.server.setExecutor(this.executor);
        this.server.createContext("/api", new LingoApiHandler(
                courseService, studentService, enrollmentService,
                courseImporter, studentImporter, auditLogger, sampleDir
        ));
        this.server.createContext("/", new StaticFileHandler(webDir));
    }

    public void start() {
        server.start();
    }

    public void stop(int delaySeconds) {
        server.stop(delaySeconds);
        executor.shutdownNow();
    }

    public int getPort() {
        return server.getAddress().getPort();
    }
}
