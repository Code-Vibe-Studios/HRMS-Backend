package com.hrms.modules.attendance.service;

import com.hrms.modules.attendance.dto.AttendanceDaywiseExportRow;
import com.hrms.modules.attendance.dto.AttendanceExportRow;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.util.stream.Stream;

@Service
public class AttendanceExcelExportService {

    private static final String DAYWISE_SHEET_NAME = "Daywise";
    private static final String MONTHWISE_SHEET_NAME = "Monthwise";
    private static final int ROW_WINDOW_SIZE = 100;

    public void writeReport(
            OutputStream outputStream,
            Stream<AttendanceDaywiseExportRow> daywiseRows,
            Stream<AttendanceExportRow> monthwiseRows
    ) {
        SXSSFWorkbook workbook = new SXSSFWorkbook(ROW_WINDOW_SIZE);
        workbook.setCompressTempFiles(true);

        try (workbook) {
            CellStyle headerStyle = createHeaderStyle(workbook);
            writeDaywiseSheet(workbook.createSheet(DAYWISE_SHEET_NAME), headerStyle, daywiseRows);
            writeMonthwiseSheet(workbook.createSheet(MONTHWISE_SHEET_NAME), headerStyle, monthwiseRows);
            workbook.write(outputStream);
            outputStream.flush();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to export attendance report", exception);
        } finally {
            workbook.dispose();
        }
    }

    private CellStyle createHeaderStyle(SXSSFWorkbook workbook) {
        CellStyle headerStyle = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        headerStyle.setFont(font);
        return headerStyle;
    }

    private void writeDaywiseSheet(Sheet sheet, CellStyle headerStyle, Stream<AttendanceDaywiseExportRow> rows) {
        writeHeaderRow(sheet, headerStyle, new String[]{
                "Date",
                "Employee Name",
                "Email",
                "Present",
                "Absent",
                "Half Day",
                "Total"
        });

        int[] rowIndex = {1};
        rows.forEach(exportRow -> writeDaywiseDataRow(sheet.createRow(rowIndex[0]++), exportRow));

        applyColumnWidths(sheet);
    }

    private void writeMonthwiseSheet(Sheet sheet, CellStyle headerStyle, Stream<AttendanceExportRow> rows) {
        writeHeaderRow(sheet, headerStyle, new String[]{
                "Employee Name",
                "Email",
                "Month",
                "Present",
                "Absent",
                "Half Day",
                "Total"
        });

        int[] rowIndex = {1};
        rows.forEach(exportRow -> writeMonthwiseDataRow(sheet.createRow(rowIndex[0]++), exportRow));

        applyColumnWidths(sheet);
    }

    private void writeHeaderRow(Sheet sheet, CellStyle headerStyle, String[] headers) {
        Row headerRow = sheet.createRow(0);
        for (int index = 0; index < headers.length; index++) {
            var cell = headerRow.createCell(index);
            cell.setCellValue(headers[index]);
            cell.setCellStyle(headerStyle);
        }
    }

    private void writeMonthwiseDataRow(Row row, AttendanceExportRow exportRow) {
        row.createCell(0).setCellValue(exportRow.employeeName());
        row.createCell(1).setCellValue(exportRow.email());
        row.createCell(2).setCellValue(exportRow.month());
        row.createCell(3).setCellValue(exportRow.present());
        row.createCell(4).setCellValue(exportRow.absent());
        row.createCell(5).setCellValue(exportRow.halfDay());
        row.createCell(6).setCellValue(exportRow.total());
    }

    private void writeDaywiseDataRow(Row row, AttendanceDaywiseExportRow exportRow) {
        row.createCell(0).setCellValue(exportRow.date());
        row.createCell(1).setCellValue(exportRow.employeeName());
        row.createCell(2).setCellValue(exportRow.email());
        row.createCell(3).setCellValue(exportRow.present());
        row.createCell(4).setCellValue(exportRow.absent());
        row.createCell(5).setCellValue(exportRow.halfDay());
        row.createCell(6).setCellValue(exportRow.total());
    }

    private void applyColumnWidths(Sheet sheet) {
        sheet.setColumnWidth(0, 16 * 256);
        sheet.setColumnWidth(1, 24 * 256);
        sheet.setColumnWidth(2, 30 * 256);
        sheet.setColumnWidth(3, 12 * 256);
        sheet.setColumnWidth(4, 12 * 256);
        sheet.setColumnWidth(5, 12 * 256);
        sheet.setColumnWidth(6, 12 * 256);
    }
}
