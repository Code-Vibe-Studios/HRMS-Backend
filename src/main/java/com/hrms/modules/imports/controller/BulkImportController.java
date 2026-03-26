package com.hrms.modules.imports.controller;

import com.hrms.modules.imports.dto.ImportBatchStatusResponse;
import com.hrms.modules.imports.service.BulkImportPipelineService;
import com.hrms.modules.imports.service.BulkImportTemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/import")
@RequiredArgsConstructor
public class BulkImportController {

    private static final MediaType EXCEL_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final BulkImportPipelineService bulkImportPipelineService;
    private final BulkImportTemplateService bulkImportTemplateService;

    @PostMapping(value = "/bulk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ImportBatchStatusResponse> importBulk(@RequestParam("file") MultipartFile file) {
        ImportBatchStatusResponse response = bulkImportPipelineService.importFile(file);
        HttpStatus status = response.status() == com.hrms.modules.imports.model.ImportBatchStatus.FAILED
                ? HttpStatus.BAD_REQUEST
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(response);
    }

    @GetMapping("/template")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] workbook = bulkImportTemplateService.generateTemplate();
        return ResponseEntity.ok()
                .contentType(EXCEL_MEDIA_TYPE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=bulk-import-template.xlsx")
                .body(workbook);
    }

    @GetMapping("/status/{batchId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ImportBatchStatusResponse> getStatus(@PathVariable UUID batchId) {
        return ResponseEntity.ok(bulkImportPipelineService.getStatus(batchId));
    }
}
