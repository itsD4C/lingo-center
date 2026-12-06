package com.lingo.logging;

import com.lingo.exception.StorageException;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * File-backed audit logger writing UTF-8 lines to an append-only log file (e.g. logs/audit.log).
 */
public class FileAuditLogger implements AuditLogger {
    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Path logFile;

    public FileAuditLogger(Path logFile) {
        this.logFile = logFile;
    }

    @Override
    public void log(String action, String entityType, String entityId, String detail) {
        logBatch(Collections.singletonList(new AuditEntry(action, entityType, entityId, detail)));
    }

    @Override
    public synchronized void logBatch(List<AuditEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return;
        }
        try {
            Path parent = logFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            String timestamp = LocalDateTime.now().format(TS_FORMAT);
            try (BufferedWriter writer = Files.newBufferedWriter(
                    logFile,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND)) {
                for (AuditEntry entry : entries) {
                    String safeDetail = entry.getDetail()
                            .replace("\r", " ")
                            .replace("\n", " ");
                    writer.write("[" + timestamp + "] [" + entry.getAction() + "] ["
                            + entry.getEntityType() + "] id=" + entry.getEntityId()
                            + " | " + safeDetail);
                    writer.newLine();
                }
            }
        } catch (IOException ex) {
            throw new StorageException("Khong the ghi file audit log: " + logFile, ex);
        }
    }

    @Override
    public List<String> readRecentLogs(int maxLines) {
        if (maxLines <= 0 || !Files.exists(logFile)) {
            return Collections.emptyList();
        }
        try {
            List<String> allLines = Files.readAllLines(logFile, StandardCharsets.UTF_8);
            int fromIndex = Math.max(0, allLines.size() - maxLines);
            return new ArrayList<>(allLines.subList(fromIndex, allLines.size()));
        } catch (IOException ex) {
            throw new StorageException("Khong the doc file audit log: " + logFile, ex);
        }
    }

    @Override
    public synchronized int clearLogs() {
        if (!Files.exists(logFile)) {
            return 0;
        }
        try {
            int count = Files.readAllLines(logFile, StandardCharsets.UTF_8).size();
            Files.write(
                    logFile,
                    new byte[0],
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            return count;
        } catch (IOException ex) {
            throw new StorageException("Khong the xoa file audit log: " + logFile, ex);
        }
    }

    public Path getLogFile() {
        return logFile;
    }
}
