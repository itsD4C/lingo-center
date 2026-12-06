package com.lingo.importer;

import com.lingo.repository.CsvCodec;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Tabular reader for UTF-8 CSV files reusing CsvCodec.
 */
public class CsvFileReader implements TabularFileReader {
    @Override
    public boolean supports(String fileExtension) {
        return "csv".equalsIgnoreCase(fileExtension);
    }

    @Override
    public List<RawRow> readRows(Path filePath) throws IOException {
        try (BufferedReader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            List<CsvCodec.ParsedCsvRecord> records = CsvCodec.readRecords(reader);
            List<RawRow> rows = new ArrayList<>(records.size());
            for (CsvCodec.ParsedCsvRecord record : records) {
                rows.add(new RawRow(record.getLineNumber(), record.getCells()));
            }
            return rows;
        }
    }
}
