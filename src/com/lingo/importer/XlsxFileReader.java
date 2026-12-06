package com.lingo.importer;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure-JDK reader for OOXML .xlsx spreadsheets using ZipFile and hardened XML DOM parsing.
 * Supports shared strings, inline strings, sparse columns, date/time serial formatting, and clean integer strings.
 */
public class XlsxFileReader implements TabularFileReader {
    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);
    private static final DateTimeFormatter DATE_OUT = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter TIME_OUT = DateTimeFormatter.ofPattern("HH:mm");

    @Override
    public boolean supports(String fileExtension) {
        return "xlsx".equalsIgnoreCase(fileExtension);
    }

    @Override
    public List<RawRow> readRows(Path filePath) throws IOException {
        try (ZipFile zip = new ZipFile(filePath.toFile())) {
            List<String> sharedStrings = readSharedStrings(zip);
            StyleCategories styles = readStyles(zip);
            String sheetEntry = findFirstWorksheetEntry(zip);
            Document sheetDoc = parseXmlEntry(zip, sheetEntry);
            if (sheetDoc == null) {
                throw new IOException("Khong tim thay du lieu sheet trong file Excel: " + filePath);
            }
            return extractRows(sheetDoc, sharedStrings, styles);
        } catch (ParserConfigurationException | SAXException ex) {
            throw new IOException("Loi cau truc XML trong file .xlsx: " + ex.getMessage(), ex);
        }
    }

    private static String findFirstWorksheetEntry(ZipFile zip) {
        if (zip.getEntry("xl/worksheets/sheet1.xml") != null) {
            return "xl/worksheets/sheet1.xml";
        }
        return zip.stream()
                .map(ZipEntry::getName)
                .filter(name -> name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                .sorted()
                .findFirst()
                .orElse("xl/worksheets/sheet1.xml");
    }

    private static List<String> readSharedStrings(ZipFile zip)
            throws IOException, ParserConfigurationException, SAXException {
        Document doc = parseXmlEntry(zip, "xl/sharedStrings.xml");
        if (doc == null) {
            return Collections.emptyList();
        }
        NodeList siNodes = doc.getElementsByTagName("si");
        List<String> strings = new ArrayList<>(siNodes.getLength());
        for (int i = 0; i < siNodes.getLength(); i++) {
            Element si = (Element) siNodes.item(i);
            strings.add(collectTextFromElement(si));
        }
        return strings;
    }

    private static String collectTextFromElement(Element parent) {
        NodeList tNodes = parent.getElementsByTagName("t");
        if (tNodes.getLength() == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tNodes.getLength(); i++) {
            sb.append(tNodes.item(i).getTextContent());
        }
        return sb.toString();
    }

    private static StyleCategories readStyles(ZipFile zip)
            throws IOException, ParserConfigurationException, SAXException {
        Document doc = parseXmlEntry(zip, "xl/styles.xml");
        if (doc == null) {
            return StyleCategories.empty();
        }
        Map<Integer, String> customFormats = new HashMap<>();
        NodeList numFmtNodes = doc.getElementsByTagName("numFmt");
        for (int i = 0; i < numFmtNodes.getLength(); i++) {
            Element el = (Element) numFmtNodes.item(i);
            int id = parseIntSafe(el.getAttribute("numFmtId"), -1);
            String code = el.getAttribute("formatCode");
            if (id >= 0 && code != null) {
                customFormats.put(id, code.toLowerCase(Locale.ROOT));
            }
        }

        Set<Integer> dateStyles = new HashSet<>();
        Set<Integer> timeStyles = new HashSet<>();
        NodeList cellXfsList = doc.getElementsByTagName("cellXfs");
        if (cellXfsList.getLength() > 0) {
            Element cellXfs = (Element) cellXfsList.item(0);
            NodeList children = cellXfs.getChildNodes();
            int xfIndex = 0;
            for (int i = 0; i < children.getLength(); i++) {
                Node node = children.item(i);
                if (node.getNodeType() == Node.ELEMENT_NODE && "xf".equals(node.getNodeName())) {
                    int numFmtId = parseIntSafe(((Element) node).getAttribute("numFmtId"), 0);
                    if (isDateFormat(numFmtId, customFormats.get(numFmtId))) {
                        dateStyles.add(xfIndex);
                    } else if (isTimeFormat(numFmtId, customFormats.get(numFmtId))) {
                        timeStyles.add(xfIndex);
                    }
                    xfIndex++;
                }
            }
        }
        return new StyleCategories(dateStyles, timeStyles);
    }

    private static boolean isDateFormat(int numFmtId, String formatCode) {
        if ((numFmtId >= 14 && numFmtId <= 17) || numFmtId == 22) {
            return true;
        }
        if (formatCode == null) {
            return false;
        }
        String stripped = formatCode.replaceAll("\"[^\"]*\"", "").replaceAll("\\[[^\\]]*\\]", "");
        return stripped.contains("y") || stripped.contains("d");
    }

    private static boolean isTimeFormat(int numFmtId, String formatCode) {
        if (numFmtId >= 18 && numFmtId <= 21) {
            return true;
        }
        if (formatCode == null) {
            return false;
        }
        String stripped = formatCode.replaceAll("\"[^\"]*\"", "").replaceAll("\\[[^\\]]*\\]", "");
        return (stripped.contains("h") || stripped.contains("s")) && !stripped.contains("y") && !stripped.contains("d");
    }

    private static List<RawRow> extractRows(
            Document sheetDoc,
            List<String> sharedStrings,
            StyleCategories styles) {
        NodeList rowNodes = sheetDoc.getElementsByTagName("row");
        List<RawRow> rows = new ArrayList<>();
        int fallbackRowNum = 1;

        for (int i = 0; i < rowNodes.getLength(); i++) {
            Element rowEl = (Element) rowNodes.item(i);
            int rowNum = parseIntSafe(rowEl.getAttribute("r"), fallbackRowNum);
            fallbackRowNum = rowNum + 1;

            List<String> cells = new ArrayList<>();
            int nextColIndex = 0;
            NodeList cellNodes = rowEl.getChildNodes();
            for (int c = 0; c < cellNodes.getLength(); c++) {
                Node cellNode = cellNodes.item(c);
                if (cellNode.getNodeType() != Node.ELEMENT_NODE || !"c".equals(cellNode.getNodeName())) {
                    continue;
                }
                Element cellEl = (Element) cellNode;
                String ref = cellEl.getAttribute("r");
                int colIndex = (ref != null && !ref.isEmpty()) ? parseColumnIndex(ref) : nextColIndex;
                nextColIndex = colIndex + 1;

                while (cells.size() <= colIndex) {
                    cells.add("");
                }
                cells.set(colIndex, readCellValue(cellEl, sharedStrings, styles));
            }

            if (!isRowEmpty(cells)) {
                rows.add(new RawRow(rowNum, cells));
            }
        }
        return rows;
    }

    private static String readCellValue(
            Element cellEl,
            List<String> sharedStrings,
            StyleCategories styles) {
        String type = cellEl.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList isNodes = cellEl.getElementsByTagName("is");
            if (isNodes.getLength() > 0) {
                return collectTextFromElement((Element) isNodes.item(0));
            }
            return "";
        }

        String rawValue = getFirstChildText(cellEl, "v");
        if (rawValue == null || rawValue.isEmpty()) {
            return "";
        }

        switch (type) {
            case "s":
                int ssIndex = parseIntSafe(rawValue, -1);
                return (ssIndex >= 0 && ssIndex < sharedStrings.size()) ? sharedStrings.get(ssIndex) : "";
            case "str":
            case "e":
                return rawValue;
            case "b":
                return "1".equals(rawValue.trim()) ? "TRUE" : "FALSE";
            default:
                int styleIndex = parseIntSafe(cellEl.getAttribute("s"), -1);
                return formatNumericOrTemporal(rawValue, styleIndex, styles);
        }
    }

    private static String formatNumericOrTemporal(String rawValue, int styleIndex, StyleCategories styles) {
        try {
            BigDecimal bd = new BigDecimal(rawValue.trim());
            if (styles.dateStyles.contains(styleIndex)) {
                long days = bd.longValue();
                if (days > 0 && days < 100_000) {
                    return EXCEL_EPOCH.plusDays(days).format(DATE_OUT);
                }
            }
            if (styles.timeStyles.contains(styleIndex)) {
                double frac = bd.doubleValue();
                double dayFraction = frac - Math.floor(frac);
                long totalSeconds = Math.round(dayFraction * 86_400.0);
                if (totalSeconds >= 0 && totalSeconds < 86_400) {
                    return LocalTime.ofSecondOfDay(totalSeconds).format(TIME_OUT);
                }
            }
            BigDecimal stripped = bd.stripTrailingZeros();
            return stripped.scale() <= 0
                    ? stripped.toBigInteger().toString()
                    : stripped.toPlainString();
        } catch (NumberFormatException ex) {
            return rawValue.trim();
        }
    }

    private static String getFirstChildText(Element parent, String tagName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node.getNodeType() == Node.ELEMENT_NODE && tagName.equals(node.getNodeName())) {
                return node.getTextContent();
            }
        }
        return null;
    }

    private static int parseColumnIndex(String cellRef) {
        int col = 0;
        for (int i = 0; i < cellRef.length(); i++) {
            char ch = cellRef.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                col = col * 26 + (ch - 'A' + 1);
            } else if (ch >= 'a' && ch <= 'z') {
                col = col * 26 + (ch - 'a' + 1);
            } else {
                break;
            }
        }
        return Math.max(0, col - 1);
    }

    private static boolean isRowEmpty(List<String> cells) {
        for (String cell : cells) {
            if (cell != null && !cell.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int parseIntSafe(String raw, int fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static Document parseXmlEntry(ZipFile zip, String entryName)
            throws IOException, ParserConfigurationException, SAXException {
        ZipEntry entry = zip.getEntry(entryName);
        if (entry == null) {
            return null;
        }
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        DocumentBuilder builder = factory.newDocumentBuilder();
        try (InputStream stream = zip.getInputStream(entry)) {
            return builder.parse(stream);
        }
    }

    private static final class StyleCategories {
        private final Set<Integer> dateStyles;
        private final Set<Integer> timeStyles;

        private StyleCategories(Set<Integer> dateStyles, Set<Integer> timeStyles) {
            this.dateStyles = dateStyles;
            this.timeStyles = timeStyles;
        }

        private static StyleCategories empty() {
            return new StyleCategories(Collections.emptySet(), Collections.emptySet());
        }
    }
}
