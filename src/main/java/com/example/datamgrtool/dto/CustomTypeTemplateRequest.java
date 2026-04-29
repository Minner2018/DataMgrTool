package com.example.datamgrtool.dto;

import java.util.List;

public record CustomTypeTemplateRequest(
        String typeName,
        String parseExample,
        List<CustomTypeFieldRequest> fields
) {
}
