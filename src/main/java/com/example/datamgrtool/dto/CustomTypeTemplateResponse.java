package com.example.datamgrtool.dto;

import java.util.List;

public record CustomTypeTemplateResponse(
        String typeName,
        String parseExample,
        List<CustomTypeFieldResponse> fields
) {
}
