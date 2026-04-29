package com.example.datamgrtool.dto;

public record SheetSummaryResponse(
        String sheetName,
        int totalRows,
        int columnCount
) {
}
