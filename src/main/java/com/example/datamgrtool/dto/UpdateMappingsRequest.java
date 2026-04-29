package com.example.datamgrtool.dto;

import java.util.List;

public record UpdateMappingsRequest(
        String sheetName,
        String outputMode,
        String objectKeySourceColumn,
        List<ColumnMappingRequest> mappings,
        List<CustomTypeTemplateRequest> customTypes
) {
}
