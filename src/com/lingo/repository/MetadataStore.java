package com.lingo.repository;

import com.lingo.exception.StorageException;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

/**
 * Persists global counters across restarts (total student profiles created and next student ID sequence).
 */
public class MetadataStore {
    private static final String KEY_TOTAL_PROFILES = "student.totalProfilesCreated";
    private static final String KEY_NEXT_SEQUENCE = "student.nextSequence";

    private final Path metadataFile;
    private int totalProfilesCreated = 0;
    private int nextStudentSequence = 1;

    public MetadataStore(Path metadataFile) {
        this.metadataFile = metadataFile;
        load();
    }

    private void load() {
        if (!Files.exists(metadataFile)) {
            return;
        }
        Properties props = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(metadataFile, StandardCharsets.UTF_8)) {
            props.load(reader);
            totalProfilesCreated = parseIntOrDefault(props.getProperty(KEY_TOTAL_PROFILES), 0);
            nextStudentSequence = Math.max(1, parseIntOrDefault(props.getProperty(KEY_NEXT_SEQUENCE), 1));
        } catch (IOException ex) {
            throw new StorageException("Khong the doc metadata tu file: " + metadataFile, ex);
        }
    }

    public void save(int totalProfilesCreated, int nextStudentSequence) {
        this.totalProfilesCreated = Math.max(0, totalProfilesCreated);
        this.nextStudentSequence = Math.max(1, nextStudentSequence);

        Properties props = new Properties();
        props.setProperty(KEY_TOTAL_PROFILES, Integer.toString(this.totalProfilesCreated));
        props.setProperty(KEY_NEXT_SEQUENCE, Integer.toString(this.nextStudentSequence));

        try {
            Path parent = metadataFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = metadataFile.resolveSibling(metadataFile.getFileName() + ".tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(tempFile, StandardCharsets.UTF_8)) {
                props.store(writer, "Lingo Center Metadata");
            }
            try {
                Files.move(tempFile, metadataFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, metadataFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new StorageException("Khong the luu metadata ra file: " + metadataFile, ex);
        }
    }

    private static int parseIntOrDefault(String value, int fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public int getTotalProfilesCreated() {
        return totalProfilesCreated;
    }

    public int getNextStudentSequence() {
        return nextStudentSequence;
    }
}
