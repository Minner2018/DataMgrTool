package com.example.datamgrtool.model;

public class CustomTypeField {

    private String fieldName;
    private String fieldType;
    private String parseExample;
    private String arraySeparator;
    private String arrayElementParseExample;
    private String arrayElementType;

    public CustomTypeField() {
    }

    public CustomTypeField(String fieldName, String fieldType) {
        this.fieldName = fieldName;
        this.fieldType = fieldType;
    }

    public String getFieldName() {
        return fieldName;
    }

    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    public String getFieldType() {
        return fieldType;
    }

    public void setFieldType(String fieldType) {
        this.fieldType = fieldType;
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
