package com.lingo.importer;

import com.lingo.model.TextSupport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a single data row extracted from a CSV or XLSX file along with its 1-based row number.
 */
public final class RawRow {
    private final int rowNumber;
    private final List<String> cells;

    public RawRow(int rowNumber, List<String> cells) {
        this.rowNumber = rowNumber;
        this.cells = cells == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(cells));
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public List<String> getCells() {
        return cells;
    }

    public String getCell(int index) {
        if (index < 0 || index >= cells.size()) {
            return "";
        }
        String value = cells.get(index);
        return value == null ? "" : value;
    }

    public String getTrimmedCell(int index) {
        return TextSupport.safeTrim(getCell(index));
    }

    public int size() {
        return cells.size();
    }

    public String rawSummary() {
        String joined = String.join(" | ", cells);
        if (joined.length() > 140) {
            return joined.substring(0, 137) + "...";
        }
        return joined;
    }
}
