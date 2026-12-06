package com.lingo.importer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Summarizes an Excel/CSV import run including total data rows, accepted records, and detailed per-row errors.
 */
public class ImportReport {
    private final String sourceFile;
    private int totalRows = 0;
    private int successCount = 0;
    private final List<ImportError> errors = new ArrayList<>();

    public ImportReport(String sourceFile) {
        this.sourceFile = sourceFile == null ? "" : sourceFile;
    }

    public void incrementTotalRows() {
        totalRows++;
    }

    public void incrementSuccessCount() {
        successCount++;
    }

    public void addError(int rowNumber, String rawData, String reason) {
        errors.add(new ImportError(rowNumber, rawData, reason));
    }

    public String getSourceFile() {
        return sourceFile;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public int getErrorCount() {
        return errors.size();
    }

    public List<ImportError> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public String formatReport() {
        StringBuilder sb = new StringBuilder();
        sb.append("========== BAO CAO IMPORT: ").append(sourceFile).append(" ==========\n");
        sb.append("Tong so dong du lieu : ").append(totalRows).append('\n');
        sb.append("Import thanh cong    : ").append(successCount).append('\n');
        sb.append("So dong bi loi (bo qua): ").append(errors.size()).append('\n');
        if (!errors.isEmpty()) {
            sb.append("------------------------------------------------------------\n");
            sb.append("CHI TIET CAC DONG LOI:\n");
            for (ImportError err : errors) {
                sb.append("  - Dong ").append(err.getRowNumber())
                        .append(": ").append(err.getReason())
                        .append(" | Du lieu: [").append(err.getRawData()).append("]\n");
            }
        }
        sb.append("============================================================");
        return sb.toString();
    }
}
