package com.hrms.modules.imports.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Service
public class BulkImportTemplateService {

    public byte[] generateTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("bulk-import");

            Row headerRow = sheet.createRow(0);
            String[] headers = {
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
            };

            for (int index = 0; index < headers.length; index++) {
                headerRow.createCell(index).setCellValue(headers[index]);
            }

            Row sampleRow = sheet.createRow(1);
            sampleRow.createCell(0).setCellValue("Asha Kumar");
            sampleRow.createCell(1).setCellValue("asha.kumar@example.com");
            sampleRow.createCell(2).setCellValue("2025-04-10");
            sampleRow.createCell(3).setCellValue("EMPLOYEE");
            sampleRow.createCell(4).setCellValue("Software Engineer");
            sampleRow.createCell(5).setCellValue("2026-03");
            sampleRow.createCell(6).setCellValue(20);
            sampleRow.createCell(7).setCellValue(1);
            sampleRow.createCell(8).setCellValue(2);
            sampleRow.createCell(9).setCellValue(23);

            for (int index = 0; index < headers.length; index++) {
                sheet.autoSizeColumn(index);
            }

            workbook.write(outputStream);
            return outputStream.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to generate import template", exception);
        }
    }
}
