package com.example.datamgrtool.model;

import java.util.ArrayList;
import java.util.List;

public class CustomTypeTemplate {

    private String typeName;
    private String parseExample;
    private List<CustomTypeField> fields = new ArrayList<>();

    public CustomTypeTemplate() {
    }

    public CustomTypeTemplate(String typeName, String parseExample, List<CustomTypeField> fields) {
        this.typeName = typeName;
        this.parseExample = parseExample;
        this.fields = fields;
    }

    public String getTypeName() {
        return typeName;
    }

    public void setTypeName(String typeName) {
        this.typeName = typeName;
    }

    public String getParseExample() {
        return parseExample;
    }

    public void setParseExample(String parseExample) {
        this.parseExample = parseExample;
    }

    public List<CustomTypeField> getFields() {
        return fields;
    }

    public void setFields(List<CustomTypeField> fields) {
        this.fields = fields;
    }
}
