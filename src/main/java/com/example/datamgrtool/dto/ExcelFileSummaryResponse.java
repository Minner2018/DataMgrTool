package com.example.datamgrtool.dto;

public record ExcelFileSummaryResponse(
        String id,
        String originalFilename,
        String uploadedAt,
        String sheetName,
        int totalRows,
        int sheetCount
) {
}
