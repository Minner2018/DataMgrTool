package com.example.datamgrtool.dto;

import java.util.List;
import java.util.Map;

public record ExcelFileDetailResponse(
        String id,
        String originalFilename,
        String uploadedAt,
        String activeSheetName,
        int totalRows,
        List<SheetSummaryResponse> availableSheets,
        List<String> columns,
        String outputMode,
        String objectKeySourceColumn,
        List<ColumnMappingResponse> mappings,
        List<CustomTypeTemplateResponse> customTypes,
        List<Map<String, String>> sampleRows
) {
}
