package com.lingo.importer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Strategy interface for reading tabular rows from external files (e.g., .csv, .xlsx).
 */
public interface TabularFileReader {
    boolean supports(String fileExtension);

    List<RawRow> readRows(Path filePath) throws IOException;
}
