package com.example.datamgrtool.dto;

public record JsonPreviewResponse(
        String fileId,
        String sheetName,
        int totalRecords,
        Object previewRecords
) {
}
