package com.example.datamgrtool.controller;

import com.example.datamgrtool.dto.ExcelFileDetailResponse;
import com.example.datamgrtool.dto.ExcelFileSummaryResponse;
import com.example.datamgrtool.dto.JsonPreviewResponse;
import com.example.datamgrtool.dto.UpdateMappingsRequest;
import com.example.datamgrtool.service.ExcelFileService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

@RestController
@RequestMapping("/api/excels")
public class ExcelFileController {

    private final ExcelFileService excelFileService;

    public ExcelFileController(ExcelFileService excelFileService) {
        this.excelFileService = excelFileService;
    }

    @GetMapping
    public List<ExcelFileSummaryResponse> listFiles() {
        return excelFileService.listFiles();
    }

    @DeleteMapping("/{fileId}")
    public void deleteFile(@PathVariable String fileId) {
        excelFileService.deleteFile(fileId);
    }

    @DeleteMapping
    public void deleteAllData() {
        excelFileService.deleteAllData();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ExcelFileDetailResponse uploadFile(@RequestPart("file") MultipartFile file) {
        return excelFileService.uploadFile(file);
    }

    @GetMapping("/{fileId}")
    public ExcelFileDetailResponse getFileDetail(@PathVariable String fileId,
                                                 @RequestParam(required = false) String sheetName) {
        return excelFileService.getFileDetail(fileId, sheetName);
    }

    @PutMapping("/{fileId}/mappings")
    public ExcelFileDetailResponse updateMappings(@PathVariable String fileId,
                                                  @RequestBody UpdateMappingsRequest request) {
        return excelFileService.updateMappings(fileId, request);
    }

    @GetMapping("/{fileId}/json-preview")
    public JsonPreviewResponse previewJson(@PathVariable String fileId,
                                           @RequestParam(required = false) String sheetName) {
        return excelFileService.previewJson(fileId, sheetName);
    }

    @GetMapping("/{fileId}/export")
    public ResponseEntity<Resource> exportJson(@PathVariable String fileId,
                                               @RequestParam(required = false) String sheetName) {
        Path exportFile = excelFileService.exportJson(fileId, sheetName);
        Resource resource = new FileSystemResource(exportFile);
        String filename = exportFile.getFileName().toString();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(filename, StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(resource);
    }
}
