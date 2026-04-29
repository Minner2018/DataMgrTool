package com.example.datamgrtool.dto;

public record ColumnMappingRequest(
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
