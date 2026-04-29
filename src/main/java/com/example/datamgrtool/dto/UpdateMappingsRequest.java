package com.example.datamgrtool.dto;

import java.util.List;

public record UpdateMappingsRequest(
        String sheetName,
        List<ColumnMappingRequest> mappings,
        List<CustomTypeTemplateRequest> customTypes
) {
}
