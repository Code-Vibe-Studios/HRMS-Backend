package com.hrms.modules.imports.parser;

import com.hrms.modules.imports.model.RawImportRow;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ooxml.util.SAXHelper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

@Component
public class BulkImportExcelParser {

    private static final List<String> REQUIRED_HEADERS = List.of(
            "fullName",
            "email",
            "joiningDate",
            "role",
            "designation",
            "month",
            "present",
            "absent",
            "halfDay",
            "total"
    );

    public void parse(Path filePath, Consumer<RawImportRow> rowConsumer) {
        try (OPCPackage opcPackage = OPCPackage.open(filePath.toFile())) {
            ReadOnlySharedStringsTable sharedStrings = new ReadOnlySharedStringsTable(opcPackage);
            XSSFReader reader = new XSSFReader(opcPackage);
            StylesTable stylesTable = reader.getStylesTable();
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            if (!sheets.hasNext()) {
                throw new IllegalArgumentException("The Excel file does not contain any worksheets");
            }

            try (InputStream sheetStream = sheets.next()) {
                XMLReader xmlReader = SAXHelper.newXMLReader();
                xmlReader.setContentHandler(new XSSFSheetXMLHandler(
                        stylesTable,
                        null,
                        sharedStrings,
                        new SheetHandler(rowConsumer),
                        new DataFormatter(Locale.ROOT),
                        false
                ));
                xmlReader.parse(new InputSource(sheetStream));
            }
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Failed to parse Excel file", exception);
        }
    }

    private static final class SheetHandler implements XSSFSheetXMLHandler.SheetContentsHandler {

        private final Consumer<RawImportRow> rowConsumer;
        private final Map<Integer, String> currentRowValues = new LinkedHashMap<>();
        private final Map<Integer, String> headerByIndex = new LinkedHashMap<>();

        private SheetHandler(Consumer<RawImportRow> rowConsumer) {
            this.rowConsumer = rowConsumer;
        }

        @Override
        public void startRow(int rowNum) {
            currentRowValues.clear();
        }

        @Override
        public void endRow(int rowNum) {
            if (rowNum == 0) {
                initializeHeader();
                return;
            }

            if (isBlankRow()) {
                return;
            }

            Map<String, String> values = new LinkedHashMap<>();
            for (Map.Entry<Integer, String> entry : headerByIndex.entrySet()) {
                values.put(entry.getValue(), currentRowValues.getOrDefault(entry.getKey(), "").trim());
            }
            rowConsumer.accept(new RawImportRow(rowNum + 1, values));
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            if (cellReference == null) {
                return;
            }
            int columnIndex = new CellReference(cellReference).getCol();
            currentRowValues.put(columnIndex, formattedValue == null ? "" : formattedValue);
        }

        @Override
        public void headerFooter(String text, boolean isHeader, String tagName) {
            // No-op
        }

        private void initializeHeader() {
            if (currentRowValues.isEmpty()) {
                throw new IllegalArgumentException("The header row is empty");
            }

            Set<String> normalizedHeaders = currentRowValues.values().stream()
                    .map(SheetHandler::normalizeHeader)
                    .collect(java.util.stream.Collectors.toSet());

            List<String> missingHeaders = REQUIRED_HEADERS.stream()
                    .filter(required -> !normalizedHeaders.contains(normalizeHeader(required)))
                    .toList();
            if (!missingHeaders.isEmpty()) {
                throw new IllegalArgumentException("Missing required columns: " + String.join(", ", missingHeaders));
            }

            headerByIndex.clear();
            for (Map.Entry<Integer, String> entry : currentRowValues.entrySet()) {
                String normalizedHeader = normalizeHeader(entry.getValue());
                REQUIRED_HEADERS.stream()
                        .filter(required -> normalizeHeader(required).equals(normalizedHeader))
                        .findFirst()
                        .ifPresent(requiredHeader -> headerByIndex.put(entry.getKey(), requiredHeader));
            }
        }

        private boolean isBlankRow() {
            return currentRowValues.values().stream().allMatch(value -> value == null || value.trim().isEmpty());
        }

        private static String normalizeHeader(String header) {
            if (header == null) {
                return "";
            }
            String trimmed = header.trim();
            if (trimmed.isEmpty()) {
                return "";
            }

            List<String> parts = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (char character : trimmed.toCharArray()) {
                if (character == '_' || character == '-' || Character.isWhitespace(character)) {
                    if (current.length() > 0) {
                        parts.add(current.toString().toLowerCase(Locale.ROOT));
                        current.setLength(0);
                    }
                    continue;
                }
                if (Character.isUpperCase(character) && current.length() > 0) {
                    parts.add(current.toString().toLowerCase(Locale.ROOT));
                    current.setLength(0);
                }
                current.append(character);
            }
            if (current.length() > 0) {
                parts.add(current.toString().toLowerCase(Locale.ROOT));
            }

            if (parts.isEmpty()) {
                return trimmed.toLowerCase(Locale.ROOT);
            }

            StringBuilder normalized = new StringBuilder(parts.get(0));
            for (int index = 1; index < parts.size(); index++) {
                String part = parts.get(index);
                normalized.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
            return normalized.toString();
        }
    }
}
