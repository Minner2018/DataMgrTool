package com.example.datamgrtool.model;

public class ColumnMapping {

    private String sourceColumn;
    private String customTypeName;
    private String targetField;
    private String targetType;
    private boolean enabled;
    private Boolean stripNewlines;
    private String parseExample;
    private String arraySeparator;
    private String arrayElementParseExample;
    private String arrayElementType;

    public ColumnMapping() {
    }

    public ColumnMapping(String sourceColumn, String customTypeName, String targetField, String targetType,
                         boolean enabled, boolean stripNewlines, String parseExample, String arraySeparator,
                         String arrayElementParseExample, String arrayElementType) {
        this.sourceColumn = sourceColumn;
        this.customTypeName = customTypeName;
        this.targetField = targetField;
        this.targetType = targetType;
        this.enabled = enabled;
        this.stripNewlines = stripNewlines;
        this.parseExample = parseExample;
        this.arraySeparator = arraySeparator;
        this.arrayElementParseExample = arrayElementParseExample;
        this.arrayElementType = arrayElementType;
    }

    public String getSourceColumn() {
        return sourceColumn;
    }

    public void setSourceColumn(String sourceColumn) {
        this.sourceColumn = sourceColumn;
    }

    public String getCustomTypeName() {
        return customTypeName;
    }

    public void setCustomTypeName(String customTypeName) {
        this.customTypeName = customTypeName;
    }

    public String getTargetField() {
        return targetField;
    }

    public void setTargetField(String targetField) {
        this.targetField = targetField;
    }

    public String getTargetType() {
        return targetType;
    }

    public void setTargetType(String targetType) {
        this.targetType = targetType;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isStripNewlines() {
        return Boolean.TRUE.equals(stripNewlines);
    }

    public void setStripNewlines(Boolean stripNewlines) {
        this.stripNewlines = stripNewlines;
    }

    public String getParseExample() {
        return parseExample;
    }

    public void setParseExample(String parseExample) {
        this.parseExample = parseExample;
    }

    public String getArraySeparator() {
        return arraySeparator;
    }

    public void setArraySeparator(String arraySeparator) {
        this.arraySeparator = arraySeparator;
    }

    public String getArrayElementParseExample() {
        return arrayElementParseExample;
    }

    public void setArrayElementParseExample(String arrayElementParseExample) {
        this.arrayElementParseExample = arrayElementParseExample;
    }

    public String getArrayElementType() {
        return arrayElementType;
    }

    public void setArrayElementType(String arrayElementType) {
        this.arrayElementType = arrayElementType;
    }
}
