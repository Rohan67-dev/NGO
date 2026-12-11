package com.ngo.impact.service;

import com.ngo.impact.exception.BadRequestException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Dependency-free OOXML (.xlsx) worksheet reader that extracts the primary sheet
 * into the same dense row/column grid produced by {@code CsvParser.parse}.
 */
public final class XlsxSheetReader {

    private XlsxSheetReader() {
    }

    public static List<List<String>> parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Uploaded Excel workbook is empty");
        }
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = zis.read(buf)) > 0) {
                    total += n;
                    if (total > 25 * 1024 * 1024) {
                        throw new BadRequestException("Worksheet XML exceeds maximum supported size (25 MB)");
                    }
                    bos.write(buf, 0, n);
                }
                entries.put(name, bos.toByteArray());
            }
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Could not read .xlsx workbook: " + e.getMessage());
        }

        String sheetPath = resolveFirstSheetPath(entries);
        byte[] sheetBytes = entries.get(sheetPath);
        if (sheetBytes == null) {
            throw new BadRequestException("No readable worksheet found inside .xlsx workbook");
        }

        List<String> sharedStrings = parseSharedStrings(entries.get("xl/sharedStrings.xml"));
        return parseWorksheet(sheetBytes, sharedStrings);
    }

    private static String resolveFirstSheetPath(Map<String, byte[]> entries) {
        byte[] workbookBytes = entries.get("xl/workbook.xml");
        byte[] relsBytes = entries.get("xl/_rels/workbook.xml.rels");
        if (workbookBytes != null && relsBytes != null) {
            try {
                Document wbDoc = parseXml(workbookBytes);
                NodeList sheets = wbDoc.getElementsByTagNameNS("*", "sheet");
                if (sheets.getLength() == 0) sheets = wbDoc.getElementsByTagName("sheet");
                if (sheets.getLength() > 0 && sheets.item(0) instanceof Element sheetEl) {
                    String rId = sheetEl.getAttributeNS(
                            "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
                    if (rId.isEmpty()) rId = sheetEl.getAttribute("r:id");

                    Document relsDoc = parseXml(relsBytes);
                    NodeList rels = relsDoc.getElementsByTagNameNS("*", "Relationship");
                    if (rels.getLength() == 0) rels = relsDoc.getElementsByTagName("Relationship");
                    for (int i = 0; i < rels.getLength(); i++) {
                        if (rels.item(i) instanceof Element relEl && rId.equals(relEl.getAttribute("Id"))) {
                            String target = relEl.getAttribute("Target").replace('\\', '/');
                            while (target.startsWith("/")) target = target.substring(1);
                            return target.startsWith("xl/") ? target : "xl/" + target;
                        }
                    }
                }
            } catch (Exception ignored) {
                // Fall back to standard sheet1.xml lookup below
            }
        }
        if (entries.containsKey("xl/worksheets/sheet1.xml")) {
            return "xl/worksheets/sheet1.xml";
        }
        return entries.keySet().stream()
                .filter(k -> k.startsWith("xl/worksheets/sheet") && k.endsWith(".xml"))
                .sorted()
                .findFirst()
                .orElse("xl/worksheets/sheet1.xml");
    }

    private static List<String> parseSharedStrings(byte[] bytes) {
        if (bytes == null) return List.of();
        try {
            Document doc = parseXml(bytes);
            NodeList siNodes = doc.getElementsByTagNameNS("*", "si");
            if (siNodes.getLength() == 0) siNodes = doc.getElementsByTagName("si");
            List<String> out = new ArrayList<>(siNodes.getLength());
            for (int i = 0; i < siNodes.getLength(); i++) {
                Node si = siNodes.item(i);
                StringBuilder sb = new StringBuilder();
                collectTextNodes(si, sb);
                out.add(sb.toString());
            }
            return out;
        } catch (Exception e) {
            throw new BadRequestException("Invalid sharedStrings table in .xlsx workbook");
        }
    }

    private static List<List<String>> parseWorksheet(byte[] bytes, List<String> sharedStrings) {
        try {
            Document doc = parseXml(bytes);
            NodeList rowNodes = doc.getElementsByTagNameNS("*", "row");
            if (rowNodes.getLength() == 0) rowNodes = doc.getElementsByTagName("row");

            Map<Integer, Map<Integer, String>> sparseGrid = new TreeMap<>();
            int maxCol = 0;
            int sequentialRow = 0;

            for (int i = 0; i < rowNodes.getLength(); i++) {
                if (!(rowNodes.item(i) instanceof Element rowEl)) continue;
                int rowIdx = parseRowAttr(rowEl.getAttribute("r"), sequentialRow);
                sequentialRow = Math.max(sequentialRow + 1, rowIdx + 1);

                Map<Integer, String> rowCells = sparseGrid.computeIfAbsent(rowIdx, k -> new HashMap<>());
                NodeList children = rowEl.getChildNodes();
                int sequentialCol = 0;
                for (int c = 0; c < children.getLength(); c++) {
                    if (!(children.item(c) instanceof Element cellEl)) continue;
                    String local = localName(cellEl);
                    if (!"c".equals(local)) continue;

                    String ref = cellEl.getAttribute("r");
                    int colIdx = ref != null && !ref.isEmpty() ? colIndexFromRef(ref) : sequentialCol;
                    sequentialCol = Math.max(sequentialCol + 1, colIdx + 1);
                    maxCol = Math.max(maxCol, colIdx + 1);

                    String val = readCellValue(cellEl, sharedStrings);
                    rowCells.put(colIdx, val != null ? val : "");
                }
            }

            if (sparseGrid.isEmpty()) return List.of();
            int maxRow = ((TreeMap<Integer, ?>) sparseGrid).lastKey();
            List<List<String>> dense = new ArrayList<>(maxRow + 1);
            for (int r = 0; r <= maxRow; r++) {
                Map<Integer, String> rowCells = sparseGrid.get(r);
                List<String> rowList = new ArrayList<>(maxCol);
                for (int c = 0; c < maxCol; c++) {
                    rowList.add(rowCells != null ? rowCells.getOrDefault(c, "") : "");
                }
                dense.add(rowList);
            }
            return dense;
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw new BadRequestException("Could not parse .xlsx worksheet XML: " + e.getMessage());
        }
    }

    private static String readCellValue(Element cellEl, List<String> sharedStrings) {
        String type = cellEl.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList isNodes = cellEl.getElementsByTagNameNS("*", "is");
            if (isNodes.getLength() == 0) isNodes = cellEl.getElementsByTagName("is");
            if (isNodes.getLength() > 0) {
                StringBuilder sb = new StringBuilder();
                collectTextNodes(isNodes.item(0), sb);
                return sb.toString();
            }
        }
        String rawV = firstChildText(cellEl, "v");
        if (rawV == null) return "";
        if ("s".equals(type)) {
            try {
                int idx = Integer.parseInt(rawV.trim());
                return idx >= 0 && idx < sharedStrings.size() ? sharedStrings.get(idx) : "";
            } catch (NumberFormatException e) {
                return rawV;
            }
        }
        if ("b".equals(type)) {
            return "1".equals(rawV.trim()) ? "true" : "false";
        }
        String trimmed = rawV.trim();
        if (trimmed.matches("^-?\\d+\\.0+$")) {
            return trimmed.substring(0, trimmed.indexOf('.'));
        }
        return rawV;
    }

    private static void collectTextNodes(Node node, StringBuilder sb) {
        if (node instanceof Element el && "t".equals(localName(el))) {
            sb.append(el.getTextContent());
            return;
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            collectTextNodes(children.item(i), sb);
        }
    }

    private static String firstChildText(Element parent, String tagLocalName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element el && tagLocalName.equals(localName(el))) {
                return el.getTextContent();
            }
        }
        return null;
    }

    private static Document parseXml(byte[] xmlBytes) throws Exception {
        DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
        dbf.setNamespaceAware(true);
        dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
        dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        DocumentBuilder builder = dbf.newDocumentBuilder();
        try (InputStream is = new ByteArrayInputStream(xmlBytes)) {
            return builder.parse(is);
        }
    }

    private static int parseRowAttr(String raw, int fallbackZeroBased) {
        if (raw == null || raw.isBlank()) return fallbackZeroBased;
        try {
            return Math.max(0, Integer.parseInt(raw.trim()) - 1);
        } catch (NumberFormatException e) {
            return fallbackZeroBased;
        }
    }

    private static int colIndexFromRef(String cellRef) {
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

    private static String localName(Element el) {
        return el.getLocalName() != null ? el.getLocalName() : el.getTagName();
    }
}
