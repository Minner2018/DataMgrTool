package com.example.datamgrtool.service;

import com.example.datamgrtool.exception.BadRequestException;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class ExcelParser {

    private final DataFormatter dataFormatter = new DataFormatter();

    // 按工作表读取 Excel，首行作为表头，后续非空行转成列名到单元格值的映射。
    public ParsedWorkbook parse(Path filePath) {
        try (InputStream inputStream = Files.newInputStream(filePath);
             Workbook workbook = WorkbookFactory.create(inputStream)) {
            List<ParsedSheet> sheets = new ArrayList<>();
            for (int sheetIndex = 0; sheetIndex < workbook.getNumberOfSheets(); sheetIndex++) {
                Sheet sheet = workbook.getSheetAt(sheetIndex);
                Row headerRow = sheet.getRow(sheet.getFirstRowNum());
                if (headerRow == null) {
                    continue;
                }

                List<String> headers = extractHeaders(headerRow);
                List<Map<String, String>> rows = extractRows(sheet, headers);
                sheets.add(new ParsedSheet(sheet.getSheetName(), headers, rows));
            }
            if (sheets.isEmpty()) {
                throw new BadRequestException("Excel 中没有可读取的工作表。");
            }
            return new ParsedWorkbook(sheets);
        } catch (IOException ex) {
            throw new BadRequestException("读取 Excel 失败: " + ex.getMessage());
        }
    }

    private List<String> extractHeaders(Row headerRow) {
        List<String> headers = new ArrayList<>();
        int lastCellNum = Math.max(headerRow.getLastCellNum(), 0);
        for (int cellIndex = 0; cellIndex < lastCellNum; cellIndex++) {
            String header = dataFormatter.formatCellValue(headerRow.getCell(cellIndex)).trim();
            headers.add(header.isBlank() ? "column_" + (cellIndex + 1) : header);
        }
        return headers;
    }

    // 跳过完全空白的行，只保留至少有一个非空单元格的数据行。
    private List<Map<String, String>> extractRows(Sheet sheet, List<String> headers) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (int rowIndex = sheet.getFirstRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            boolean hasValue = false;
            for (int cellIndex = 0; cellIndex < headers.size(); cellIndex++) {
                String value = dataFormatter.formatCellValue(row.getCell(cellIndex)).trim();
                if (!value.isBlank()) {
                    hasValue = true;
                }
                values.put(headers.get(cellIndex), value);
            }
            if (hasValue) {
                rows.add(values);
            }
        }
        return rows;
    }

    public record ParsedWorkbook(List<ParsedSheet> sheets) {
    }

    public record ParsedSheet(String sheetName, List<String> headers, List<Map<String, String>> rows) {
    }
}
