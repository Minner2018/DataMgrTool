package com.example.datamgrtool.model;

import java.util.ArrayList;
import java.util.List;

public class ExcelFileMetadata {

    private String id;
    private String originalFilename;
    private String storedFilename;
    private String uploadedAt;
    private String defaultSheetName;
    private List<ExcelSheetConfig> sheets = new ArrayList<>();

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getStoredFilename() {
        return storedFilename;
    }

    public void setStoredFilename(String storedFilename) {
        this.storedFilename = storedFilename;
    }

    public String getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(String uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public String getDefaultSheetName() {
        return defaultSheetName;
    }

    public void setDefaultSheetName(String defaultSheetName) {
        this.defaultSheetName = defaultSheetName;
    }

    public List<ExcelSheetConfig> getSheets() {
        return sheets;
    }

    public void setSheets(List<ExcelSheetConfig> sheets) {
        this.sheets = sheets;
    }
}
