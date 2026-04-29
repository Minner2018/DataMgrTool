package com.example.datamgrtool.dto;

public record CustomTypeFieldResponse(
        String fieldName,
        String fieldType,
        String parseExample,
        String arraySeparator,
        String arrayElementParseExample,
        String arrayElementType
) {
}
