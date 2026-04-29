package com.example.datamgrtool.dto;

import java.util.List;
import java.util.Map;

public record JsonPreviewResponse(
        String fileId,
        String sheetName,
        int totalRecords,
        List<Map<String, Object>> previewRecords
) {
}
