package com.lingo.repository;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared RFC 4180 CSV parser and encoder supporting UTF-8 BOM and quoted fields.
 */
public final class CsvCodec {
    public static final char UTF8_BOM = '\uFEFF';

    private CsvCodec() {
    }

    /**
     * Reads all CSV records from a character reader, tracking the starting 1-based line number of each record.
     */
    public static List<ParsedCsvRecord> readRecords(Reader reader) throws IOException {
        List<ParsedCsvRecord> records = new ArrayList<>();
        List<String> currentRow = new ArrayList<>();
        StringBuilder currentField = new StringBuilder();

        boolean inQuotes = false;
        boolean atRecordStart = true;
        boolean sawBomChecked = false;
        int currentLine = 1;
        int recordStartLine = 1;

        int ch;
        while ((ch = reader.read()) != -1) {
            if (!sawBomChecked) {
                sawBomChecked = true;
                if (ch == UTF8_BOM) {
                    continue;
                }
            }

            if (atRecordStart) {
                recordStartLine = currentLine;
                atRecordStart = false;
            }

            if (inQuotes) {
                if (ch == '"') {
                    reader.mark(1);
                    int next = reader.read();
                    if (next == '"') {
                        currentField.append('"');
                    } else {
                        inQuotes = false;
                        if (next != -1) {
                            reader.reset();
                        }
                    }
                } else {
                    if (ch == '\r') {
                        reader.mark(1);
                        int next = reader.read();
                        if (next != '\n' && next != -1) {
                            reader.reset();
                        }
                        currentField.append('\n');
                        currentLine++;
                    } else {
                        if (ch == '\n') {
                            currentLine++;
                        }
                        currentField.append((char) ch);
                    }
                }
            } else {
                if (ch == '"') {
                    inQuotes = true;
                } else if (ch == ',') {
                    currentRow.add(currentField.toString());
                    currentField.setLength(0);
                } else if (ch == '\r' || ch == '\n') {
                    if (ch == '\r') {
                        reader.mark(1);
                        int next = reader.read();
                        if (next != '\n' && next != -1) {
                            reader.reset();
                        }
                    }
                    currentRow.add(currentField.toString());
                    currentField.setLength(0);
                    if (!isCompletelyEmpty(currentRow)) {
                        records.add(new ParsedCsvRecord(recordStartLine, currentRow));
                    }
                    currentRow = new ArrayList<>();
                    currentLine++;
                    atRecordStart = true;
                } else {
                    currentField.append((char) ch);
                }
            }
        }

        if (!atRecordStart || currentField.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(currentField.toString());
            if (!isCompletelyEmpty(currentRow)) {
                records.add(new ParsedCsvRecord(recordStartLine, currentRow));
            }
        }
        return records;
    }

    private static boolean isCompletelyEmpty(List<String> row) {
        if (row.size() == 1 && row.get(0).trim().isEmpty()) {
            return true;
        }
        for (String cell : row) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static String encodeRow(List<String> fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeField(fields.get(i)));
        }
        return sb.toString();
    }

    public static String escapeField(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    public static final class ParsedCsvRecord {
        private final int lineNumber;
        private final List<String> cells;

        public ParsedCsvRecord(int lineNumber, List<String> cells) {
            this.lineNumber = lineNumber;
            this.cells = cells;
        }

        public int getLineNumber() {
            return lineNumber;
        }

        public List<String> getCells() {
            return cells;
        }
    }
}
