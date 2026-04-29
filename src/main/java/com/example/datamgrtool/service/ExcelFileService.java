package com.example.datamgrtool.service;

import com.example.datamgrtool.dto.ColumnMappingRequest;
import com.example.datamgrtool.dto.ColumnMappingResponse;
import com.example.datamgrtool.dto.CustomTypeFieldResponse;
import com.example.datamgrtool.dto.CustomTypeTemplateRequest;
import com.example.datamgrtool.dto.CustomTypeTemplateResponse;
import com.example.datamgrtool.dto.ExcelFileDetailResponse;
import com.example.datamgrtool.dto.ExcelFileSummaryResponse;
import com.example.datamgrtool.dto.JsonPreviewResponse;
import com.example.datamgrtool.dto.SheetSummaryResponse;
import com.example.datamgrtool.dto.UpdateMappingsRequest;
import com.example.datamgrtool.exception.BadRequestException;
import com.example.datamgrtool.model.ColumnMapping;
import com.example.datamgrtool.model.CustomTypeField;
import com.example.datamgrtool.model.CustomTypeTemplate;
import com.example.datamgrtool.model.ExcelFileMetadata;
import com.example.datamgrtool.model.ExcelSheetConfig;
import com.example.datamgrtool.model.JsonFieldType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ExcelFileService {

    private final FileStorageService fileStorageService;
    private final ExcelParser excelParser;
    private final JsonConverter jsonConverter;

    public ExcelFileService(FileStorageService fileStorageService,
                            ExcelParser excelParser,
                            JsonConverter jsonConverter) {
        this.fileStorageService = fileStorageService;
        this.excelParser = excelParser;
        this.jsonConverter = jsonConverter;
    }

    public List<ExcelFileSummaryResponse> listFiles() {
        return fileStorageService.readAllMetadata().stream()
                .map(this::toSummaryResponse)
                .toList();
    }

    public void deleteFile(String fileId) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        fileStorageService.deleteFile(metadata);
    }

    public void deleteAllData() {
        fileStorageService.deleteAllData();
    }

    public ExcelFileDetailResponse uploadFile(MultipartFile file) {
        validateUpload(file);
        Path tempFile = null;
        try {
            tempFile = java.nio.file.Files.createTempFile("excel-upload-", ".tmp");
            file.transferTo(tempFile);
            ExcelParser.ParsedWorkbook parsedWorkbook = excelParser.parse(tempFile);
            ExcelFileMetadata metadata = fileStorageService.saveUpload(file, parsedWorkbook);
            metadata.setDefaultSheetName(parsedWorkbook.sheets().get(0).sheetName());
            metadata.setSheets(parsedWorkbook.sheets().stream().map(parsedSheet -> {
                ExcelSheetConfig sheetConfig = new ExcelSheetConfig();
                sheetConfig.setSheetName(parsedSheet.sheetName());
                sheetConfig.setTotalRows(parsedSheet.rows().size());
                sheetConfig.setColumns(parsedSheet.headers());
                sheetConfig.setMappings(buildDefaultMappings(parsedSheet.headers()));
                sheetConfig.setCustomTypes(new ArrayList<>());
                return sheetConfig;
            }).toList());
            fileStorageService.saveMetadata(metadata);
            ExcelSheetConfig activeSheet = resolveSheet(metadata, null);
            return toDetailResponse(metadata, activeSheet, findRows(parsedWorkbook, activeSheet.getSheetName()));
        } catch (java.io.IOException ex) {
            throw new BadRequestException("暂存上传文件失败: " + ex.getMessage());
        } finally {
            if (tempFile != null) {
                try {
                    java.nio.file.Files.deleteIfExists(tempFile);
                } catch (java.io.IOException ignored) {
                }
            }
        }
    }

    public ExcelFileDetailResponse getFileDetail(String fileId, String sheetName) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, sheetName);
        List<Map<String, String>> rows = readRows(metadata, activeSheet.getSheetName());
        return toDetailResponse(metadata, activeSheet, rows);
    }

    public ExcelFileDetailResponse updateMappings(String fileId, UpdateMappingsRequest request) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, request.sheetName());
        activeSheet.setMappings(request.mappings() == null ? List.of() : request.mappings().stream()
                .map(this::toMapping)
                .toList());
        activeSheet.setCustomTypes(request.customTypes() == null ? List.of() : request.customTypes().stream()
                .map(this::toCustomType)
                .toList());
        fileStorageService.saveMetadata(metadata);
        return toDetailResponse(metadata, activeSheet, readRows(metadata, activeSheet.getSheetName()));
    }

    public JsonPreviewResponse previewJson(String fileId, String sheetName) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, sheetName);
        List<Map<String, String>> rows = readRows(metadata, activeSheet.getSheetName());
        List<Map<String, Object>> converted = jsonConverter.convertRows(rows, activeSheet.getMappings(), activeSheet.getCustomTypes());
        return new JsonPreviewResponse(fileId, activeSheet.getSheetName(), converted.size(), converted.stream().limit(20).toList());
    }

    public Path exportJson(String fileId, String sheetName) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, sheetName);
        List<Map<String, Object>> converted = jsonConverter.convertRows(
                readRows(metadata, activeSheet.getSheetName()),
                activeSheet.getMappings(),
                activeSheet.getCustomTypes()
        );
        String content = jsonConverter.toPrettyJson(converted);
        return fileStorageService.writeExport(fileId + "-" + activeSheet.getSheetName(), content);
    }

    private List<ColumnMapping> buildDefaultMappings(List<String> headers) {
        List<ColumnMapping> mappings = new ArrayList<>();
        for (String header : headers) {
            mappings.add(new ColumnMapping(header, "", header,
                    JsonFieldType.STRING.name(), true, false, "", ",", "", null));
        }
        return mappings;
    }

    private List<Map<String, String>> readRows(ExcelFileMetadata metadata, String sheetName) {
        Path storedFile = fileStorageService.resolveUploadPath(metadata.getStoredFilename());
        return findRows(excelParser.parse(storedFile), sheetName);
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("请上传 Excel 文件。");
        }
        String filename = file.getOriginalFilename();
        if (!StringUtils.hasText(filename) || !(filename.endsWith(".xlsx") || filename.endsWith(".xls"))) {
            throw new BadRequestException("仅支持 .xlsx 或 .xls 文件。");
        }
    }

    private ColumnMapping toMapping(ColumnMappingRequest request) {
        String fieldType = StringUtils.hasText(request.targetType())
                ? request.targetType().trim()
                : JsonFieldType.STRING.name();
        return new ColumnMapping(
                request.sourceColumn(),
                request.customTypeName(),
                request.targetField(),
                fieldType,
                request.enabled(),
                request.stripNewlines(),
                request.parseExample(),
                request.arraySeparator(),
                request.arrayElementParseExample(),
                request.arrayElementType()
        );
    }

    private CustomTypeTemplate toCustomType(CustomTypeTemplateRequest request) {
        return new CustomTypeTemplate(
                request.typeName(),
                request.parseExample(),
                request.fields() == null ? List.of() : request.fields().stream()
                        .map(field -> {
                            CustomTypeField customField = new CustomTypeField(
                                    field.fieldName(),
                                    StringUtils.hasText(field.fieldType())
                                            ? field.fieldType().trim()
                                            : JsonFieldType.STRING.name()
                            );
                            customField.setParseExample(field.parseExample());
                            customField.setArraySeparator(field.arraySeparator());
                            customField.setArrayElementParseExample(field.arrayElementParseExample());
                            customField.setArrayElementType(field.arrayElementType());
                            return customField;
                        })
                        .toList()
        );
    }

    private ExcelFileSummaryResponse toSummaryResponse(ExcelFileMetadata metadata) {
        return new ExcelFileSummaryResponse(
                metadata.getId(),
                metadata.getOriginalFilename(),
                metadata.getUploadedAt(),
                metadata.getDefaultSheetName(),
                metadata.getSheets().stream()
                        .filter(sheet -> sheet.getSheetName().equals(metadata.getDefaultSheetName()))
                        .findFirst()
                        .map(ExcelSheetConfig::getTotalRows)
                        .orElse(0),
                metadata.getSheets().size()
        );
    }

    private ExcelFileDetailResponse toDetailResponse(ExcelFileMetadata metadata,
                                                     ExcelSheetConfig activeSheet,
                                                     List<Map<String, String>> rows) {
        return new ExcelFileDetailResponse(
                metadata.getId(),
                metadata.getOriginalFilename(),
                metadata.getUploadedAt(),
                activeSheet.getSheetName(),
                activeSheet.getTotalRows(),
                metadata.getSheets().stream()
                        .map(sheet -> new SheetSummaryResponse(sheet.getSheetName(), sheet.getTotalRows(), sheet.getColumns().size()))
                        .toList(),
                activeSheet.getColumns(),
                activeSheet.getMappings().stream().map(this::toMappingResponse).toList(),
                activeSheet.getCustomTypes().stream().map(this::toCustomTypeResponse).toList(),
                rows.stream().limit(10).toList()
        );
    }

    private ColumnMappingResponse toMappingResponse(ColumnMapping mapping) {
        return new ColumnMappingResponse(
                mapping.getSourceColumn(),
                mapping.getCustomTypeName(),
                mapping.getTargetField(),
                StringUtils.hasText(mapping.getTargetType()) ? mapping.getTargetType() : JsonFieldType.STRING.name(),
                mapping.isEnabled(),
                mapping.isStripNewlines(),
                mapping.getParseExample(),
                mapping.getArraySeparator(),
                mapping.getArrayElementParseExample(),
                mapping.getArrayElementType()
        );
    }

    private CustomTypeTemplateResponse toCustomTypeResponse(CustomTypeTemplate customType) {
        return new CustomTypeTemplateResponse(
                customType.getTypeName(),
                customType.getParseExample(),
                customType.getFields().stream()
                        .map(field -> new CustomTypeFieldResponse(
                                field.getFieldName(),
                                StringUtils.hasText(field.getFieldType()) ? field.getFieldType() : JsonFieldType.STRING.name(),
                                field.getParseExample(),
                                field.getArraySeparator(),
                                field.getArrayElementParseExample(),
                                field.getArrayElementType()
                        ))
                        .toList()
        );
    }

    private ExcelSheetConfig resolveSheet(ExcelFileMetadata metadata, String sheetName) {
        String actualSheetName = StringUtils.hasText(sheetName) ? sheetName : metadata.getDefaultSheetName();
        return metadata.getSheets().stream()
                .filter(sheet -> sheet.getSheetName().equals(actualSheetName))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("未找到工作表: " + actualSheetName));
    }

    private List<Map<String, String>> findRows(ExcelParser.ParsedWorkbook workbook, String sheetName) {
        return workbook.sheets().stream()
                .filter(sheet -> sheet.sheetName().equals(sheetName))
                .findFirst()
                .map(ExcelParser.ParsedSheet::rows)
                .orElseThrow(() -> new BadRequestException("未找到工作表数据: " + sheetName));
    }
}
