package com.example.datamgrtool.model;

import java.util.ArrayList;
import java.util.List;

public class ExcelSheetConfig {

    private String sheetName;
    private int totalRows;
    private List<String> columns = new ArrayList<>();
    private List<ColumnMapping> mappings = new ArrayList<>();
    private List<CustomTypeTemplate> customTypes = new ArrayList<>();
    private String outputMode = "ARRAY";
    private String objectKeySourceColumn;

    public String getSheetName() {
        return sheetName;
    }

    public void setSheetName(String sheetName) {
        this.sheetName = sheetName;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public void setTotalRows(int totalRows) {
        this.totalRows = totalRows;
    }

    public List<String> getColumns() {
        return columns;
    }

    public void setColumns(List<String> columns) {
        this.columns = columns;
    }

    public List<ColumnMapping> getMappings() {
        return mappings;
    }

    public void setMappings(List<ColumnMapping> mappings) {
        this.mappings = mappings;
    }

    public List<CustomTypeTemplate> getCustomTypes() {
        return customTypes;
    }

    public void setCustomTypes(List<CustomTypeTemplate> customTypes) {
        this.customTypes = customTypes;
    }

    public String getOutputMode() {
        return outputMode;
    }

    public void setOutputMode(String outputMode) {
        this.outputMode = outputMode;
    }

    public String getObjectKeySourceColumn() {
        return objectKeySourceColumn;
    }

    public void setObjectKeySourceColumn(String objectKeySourceColumn) {
        this.objectKeySourceColumn = objectKeySourceColumn;
    }
}
