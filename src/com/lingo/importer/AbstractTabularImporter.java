package com.lingo.importer;

import com.lingo.exception.LingoException;
import com.lingo.exception.StorageException;
import com.lingo.exception.ValidationException;
import com.lingo.model.Identifiable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Template Method base importer reading CSV/XLSX rows, skipping invalid rows with error tracking,
 * preventing duplicate IDs or counter over-counting before batch commit, and persisting once at the end.
 */
public abstract class AbstractTabularImporter<T extends Identifiable<String>> {
    private final List<TabularFileReader> readers;

    protected AbstractTabularImporter(List<TabularFileReader> readers) {
        this.readers = Objects.requireNonNull(readers, "readers");
    }

    public ImportReport importFromFile(Path filePath) {
        if (filePath == null || !Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new ValidationException("Khong tim thay file import hop le: " + filePath);
        }

        String fileName = filePath.getFileName().toString();
        TabularFileReader reader = selectReader(fileName);
        List<RawRow> rows;
        try {
            rows = reader.readRows(filePath);
        } catch (IOException ex) {
            throw new StorageException("Khong the doc file import: " + filePath, ex);
        }

        ImportReport report = new ImportReport(fileName);
        if (rows.size() <= 1) {
            return report;
        }

        List<T> validBatch = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        // Skip row 0 (header row)
        for (int i = 1; i < rows.size(); i++) {
            RawRow row = rows.get(i);
            report.incrementTotalRows();
            try {
                T entity = validateAndParse(row, seenIds, validBatch.size());
                seenIds.add(entity.getId());
                validBatch.add(entity);
                report.incrementSuccessCount();
            } catch (LingoException | IllegalArgumentException ex) {
                report.addError(row.getRowNumber(), row.rawSummary(), ex.getMessage());
            }
        }

        commitBatch(validBatch, fileName, report.getTotalRows(), report.getErrorCount());
        return report;
    }

    protected abstract T validateAndParse(RawRow row, Set<String> seenIds, int stagedCount);

    protected abstract void commitBatch(List<T> validBatch, String sourceFile, int totalRows, int errorCount);

    private TabularFileReader selectReader(String fileName) {
        String ext = extractExtension(fileName);
        for (TabularFileReader reader : readers) {
            if (reader.supports(ext)) {
                return reader;
            }
        }
        throw new ValidationException(
                "Khong ho tro dinh dang file '." + ext + "'. Chi ho tro .xlsx va .csv."
        );
    }

    private static String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1);
    }

    protected static int parseStrictInt(String raw, String fieldLabel) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new ValidationException(fieldLabel + " khong duoc de trong.");
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException(fieldLabel + " phai la so nguyen hop le, nhan duoc: '" + raw + "'.");
        }
    }

    protected static long parseStrictLong(String raw, String fieldLabel) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new ValidationException(fieldLabel + " khong duoc de trong.");
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ex) {
            throw new ValidationException(fieldLabel + " phai la so nguyen hop le, nhan duoc: '" + raw + "'.");
        }
    }
}
