package com.example.datamgrtool.dto;

public record CustomTypeFieldRequest(
        String fieldName,
        String fieldType,
        String parseExample,
        String arraySeparator,
        String arrayElementParseExample,
        String arrayElementType
) {
}
