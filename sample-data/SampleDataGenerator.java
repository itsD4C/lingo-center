package com.lingo;

import com.lingo.repository.CsvCodec;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Generates sample .csv and real OOXML .xlsx files in sample-data/ containing both valid rows
 * and deliberate errors (negative tuition, 31/04/2026, 29/02/2025, 25:30, T9, duplicate ID, etc.).
 */
public class SampleDataGenerator {
    public static void main(String[] args) throws IOException {
        Path outDir = Paths.get("sample-data");
        Files.createDirectories(outDir);

        List<List<String>> courses = buildCourseSampleRows();
        writeCsv(outDir.resolve("courses_sample.csv"), courses);
        writeMinimalXlsx(outDir.resolve("courses_sample.xlsx"), courses);

        List<List<String>> students = buildStudentSampleRows();
        writeCsv(outDir.resolve("students_sample.csv"), students);
        writeMinimalXlsx(outDir.resolve("students_sample.xlsx"), students);

        System.out.println("Generated sample CSV and XLSX files in: " + outDir.toAbsolutePath());
    }

    public static List<List<String>> buildCourseSampleRows() {
        return Arrays.asList(
                Arrays.asList("MaKhoa", "TenKhoa", "NgonNgu", "TrinhDo", "SoBuoi",
                        "SoPhutMoiBuoi", "HocPhi", "SiSoToiDa", "ThuHoc", "NgayKhaiGiang", "GioHoc"),
                // 4 valid courses (including boundary values and same name/lang/level with different code)
                Arrays.asList("EN101", "Giao tiep co ban", "Tieng Anh", "1", "24", "90", "3500000", "20", "T2, T4, T6", "15/05/2026", "18:30"),
                Arrays.asList("EN102", "Giao tiep co ban", "Tieng Anh", "1", "30", "120", "6500000", "25", "T3, T5, T7", "20/05/2026", "19:00"),
                Arrays.asList("JP201", "Tieng Nhat N4 cap toc", "Tieng Nhat", "2", "40", "180", "30000000", "30", "T2, T4, T6", "01/06/2026", "08:00"),
                Arrays.asList("KR000", "Hoi thao Tieng Han mien phi", "Tieng Han", "1", "1", "45", "0", "1", "CN", "29/02/2024", "09:00"),
                // 12 deliberate dirty rows
                Arrays.asList("EN901", "Khoa hoc phi am", "Tieng Anh", "1", "10", "90", "-1500000", "20", "T2, T4", "15/05/2026", "18:00"),
                Arrays.asList("EN902", "Khoa hoc phi vuot 30tr", "Tieng Anh", "2", "20", "90", "35000000", "20", "T2, T4", "15/05/2026", "18:00"),
                Arrays.asList("EN903", "Khoa sai ngay 31 thang 4", "Tieng Anh", "1", "12", "90", "2500000", "15", "T3, T5", "31/04/2026", "18:00"),
                Arrays.asList("EN904", "Khoa sai ngay 29/02 khong nhuan", "Tieng Nhat", "1", "12", "90", "2500000", "15", "T3, T5", "29/02/2025", "18:00"),
                Arrays.asList("EN905", "Khoa sai gio hoc 25:30", "Tieng Han", "1", "12", "90", "2500000", "15", "T2, T6", "10/06/2026", "25:30"),
                Arrays.asList("EN906", "Khoa sai thu T9", "Tieng Anh", "1", "12", "90", "2500000", "15", "T9", "10/06/2026", "18:00"),
                Arrays.asList("EN907", "Khoa thoi luong 30 phut", "Tieng Anh", "1", "12", "30", "2500000", "15", "T2, T4", "10/06/2026", "18:00"),
                Arrays.asList("EN908", "Khoa thoi luong 200 phut", "Tieng Anh", "1", "12", "200", "2500000", "15", "T2, T4", "10/06/2026", "18:00"),
                Arrays.asList("EN909", "Khoa si so 0", "Tieng Anh", "1", "12", "90", "2500000", "0", "T2, T4", "10/06/2026", "18:00"),
                Arrays.asList("EN910", "Khoa si so 35", "Tieng Anh", "1", "12", "90", "2500000", "35", "T2, T4", "10/06/2026", "18:00"),
                Arrays.asList("EN101", "Khoa trung ma EN101", "Tieng Anh", "1", "12", "90", "2500000", "15", "T2, T4", "10/06/2026", "18:00"),
                Arrays.asList("ENGLISH1", "Khoa ma dai hon 6 ky tu", "Tieng Anh", "1", "12", "90", "2500000", "15", "T2, T4", "10/06/2026", "18:00")
        );
    }

    public static List<List<String>> buildStudentSampleRows() {
        String note200 = repeat('a', 200);
        String note201 = repeat('b', 201);
        return Arrays.asList(
                Arrays.asList("MaHocVien", "HoTen", "NamSinh", "SoDienThoai", "DoiTuong", "GhiChu"),
                // 4 valid students
                Arrays.asList("HV0001", "Nguyen Van An", "2002", "0912345678", "Sinh vien", "Muc tieu IELTS 6.5"),
                Arrays.asList("HV0002", "Tran Thi Binh", "1995", "0387654321", "Nguoi di lam", "Hoc lop toi"),
                Arrays.asList("HV0005", "Le Minh Chau", "2015", "0771234567", "Thieu nhi", ""),
                Arrays.asList("HV0010", "Pham Gia Huy", "1999", "0569876543", "Sinh vien", note200),
                // 7 deliberate dirty rows
                Arrays.asList("HV0001", "Trung ID HV0001", "2001", "0988776655", "Sinh vien", "Bi trung ma"),
                Arrays.asList("SV0001", "Sai dinh dang ma SV", "2001", "0988776655", "Sinh vien", "Khong bat dau bang HV"),
                Arrays.asList("HV0020", "Sai dau so SDT 01", "2001", "0123456789", "Sinh vien", "SDT khong hop le"),
                Arrays.asList("HV0021", "SDT chua chu cai", "2001", "09123abc99", "Sinh vien", "SDT chua ky tu la"),
                Arrays.asList("HV0022", "Nam sinh tuong lai", "2027", "0988776655", "Thieu nhi", "Tuoi khong hop le"),
                Arrays.asList("HV0023", "Ghi chu vuot 200 ky tu", "2000", "0988776655", "Nguoi di lam", note201),
                Arrays.asList("HV0024", "Doi tuong khong hop le", "2000", "0988776655", "Khach vang lai", "Sai doi tuong")
        );
    }

    public static void writeCsv(Path path, List<List<String>> rows) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(CsvCodec.UTF8_BOM);
            for (List<String> row : rows) {
                writer.write(CsvCodec.encodeRow(row));
                writer.newLine();
            }
        }
    }

    /**
     * Writes a valid OOXML .xlsx file using sharedStrings.xml and ZipOutputStream with zero external libraries.
     */
    public static void writeMinimalXlsx(Path path, List<List<String>> rows) throws IOException {
        Map<String, Integer> sharedIndex = new LinkedHashMap<>();
        List<String> sharedList = new ArrayList<>();
        for (List<String> row : rows) {
            for (String cell : row) {
                String safe = cell == null ? "" : cell;
                if (!safe.isEmpty() && !sharedIndex.containsKey(safe)) {
                    sharedIndex.put(safe, sharedList.size());
                    sharedList.add(safe);
                }
            }
        }

        String contentTypes = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/xl/sharedStrings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml\"/>"
                + "</Types>";

        String rootRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "</Relationships>";

        String workbook = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";

        String workbookRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings\" Target=\"sharedStrings.xml\"/>"
                + "</Relationships>";

        StringBuilder ssXml = new StringBuilder();
        ssXml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" count=\"")
                .append(sharedList.size()).append("\" uniqueCount=\"").append(sharedList.size()).append("\">");
        for (String str : sharedList) {
            ssXml.append("<si><t xml:space=\"preserve\">").append(escapeXml(str)).append("</t></si>");
        }
        ssXml.append("</sst>");

        StringBuilder sheetXml = new StringBuilder();
        sheetXml.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        for (int r = 0; r < rows.size(); r++) {
            int rowNum = r + 1;
            sheetXml.append("<row r=\"").append(rowNum).append("\">");
            List<String> row = rows.get(r);
            for (int c = 0; c < row.size(); c++) {
                String value = row.get(c) == null ? "" : row.get(c);
                if (value.isEmpty()) {
                    continue;
                }
                String colRef = columnLetters(c) + rowNum;
                int idx = sharedIndex.get(value);
                sheetXml.append("<c r=\"").append(colRef).append("\" t=\"s\"><v>")
                        .append(idx).append("</v></c>");
            }
            sheetXml.append("</row>");
        }
        sheetXml.append("</sheetData></worksheet>");

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(path), StandardCharsets.UTF_8)) {
            writeZipEntry(zos, "[Content_Types].xml", contentTypes);
            writeZipEntry(zos, "_rels/.rels", rootRels);
            writeZipEntry(zos, "xl/workbook.xml", workbook);
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", workbookRels);
            writeZipEntry(zos, "xl/sharedStrings.xml", ssXml.toString());
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml.toString());
        }
    }

    private static void writeZipEntry(ZipOutputStream zos, String name, String xml) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(xml.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private static String columnLetters(int zeroBasedIndex) {
        StringBuilder sb = new StringBuilder();
        int col = zeroBasedIndex;
        while (col >= 0) {
            sb.insert(0, (char) ('A' + (col % 26)));
            col = (col / 26) - 1;
        }
        return sb.toString();
    }

    private static String escapeXml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    public static String repeat(char ch, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, ch);
        return new String(chars);
    }
}
