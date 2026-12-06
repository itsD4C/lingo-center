package com.lingo.importer;

/**
 * Records a single failed row during file import without aborting remaining rows.
 */
public final class ImportError {
    private final int rowNumber;
    private final String rawData;
    private final String reason;

    public ImportError(int rowNumber, String rawData, String reason) {
        this.rowNumber = rowNumber;
        this.rawData = rawData == null ? "" : rawData;
        this.reason = reason == null ? "Loi khong xac dinh" : reason;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public String getRawData() {
        return rawData;
    }

    public String getReason() {
        return reason;
    }
}
