package com.example.datamgrtool.dto;

public record ColumnMappingResponse(
        String sourceColumn,
        String customTypeName,
        String targetField,
        String targetType,
        boolean enabled,
        boolean stripNewlines,
        String parseExample,
        String arraySeparator,
        String arrayElementParseExample,
        String arrayElementType
) {
}
