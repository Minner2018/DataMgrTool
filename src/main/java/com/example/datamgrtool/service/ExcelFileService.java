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
import java.util.LinkedHashMap;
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

    // 上传时先解析整个 Excel，再按工作表生成默认配置并返回当前活动工作表的前端编辑态。
    public ExcelFileDetailResponse uploadFile(MultipartFile file) {
        validateUpload(file);
        Path tempFile = null;
        try {
            tempFile = java.nio.file.Files.createTempFile("excel-upload-", ".tmp");
            file.transferTo(tempFile);
            ExcelParser.ParsedWorkbook parsedWorkbook = excelParser.parse(tempFile);
            ExcelFileMetadata metadata = fileStorageService.saveUpload(file, parsedWorkbook);
            metadata.setDefaultSheetName(parsedWorkbook.sheets().get(0).sheetName());
            // 每个工作表都保留一份独立配置，避免不同 sheet 之间互相污染映射规则。
            metadata.setSheets(parsedWorkbook.sheets().stream().map(parsedSheet -> {
                ExcelSheetConfig sheetConfig = new ExcelSheetConfig();
                sheetConfig.setSheetName(parsedSheet.sheetName());
                sheetConfig.setTotalRows(parsedSheet.rows().size());
                sheetConfig.setColumns(parsedSheet.headers());
                sheetConfig.setMappings(buildDefaultMappings(parsedSheet.headers()));
                sheetConfig.setCustomTypes(new ArrayList<>());
                sheetConfig.setOutputMode("ARRAY");
                sheetConfig.setObjectKeySourceColumn(null);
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

    // 以工作表为粒度整体替换映射配置，保证保存时映射、自定义类型和输出模式始终同步。
    public ExcelFileDetailResponse updateMappings(String fileId, UpdateMappingsRequest request) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, request.sheetName());
        // 工作表级保存一次性覆盖：映射、自定义类型、输出模式和对象 key 列一起落盘。
        activeSheet.setMappings(request.mappings() == null ? List.of() : request.mappings().stream()
                .map(this::toMapping)
                .toList());
        activeSheet.setCustomTypes(request.customTypes() == null ? List.of() : request.customTypes().stream()
                .map(this::toCustomType)
                .toList());
        activeSheet.setOutputMode(normalizeOutputMode(request.outputMode()));
        activeSheet.setObjectKeySourceColumn(StringUtils.hasText(request.objectKeySourceColumn())
                ? request.objectKeySourceColumn().trim()
                : null);
        fileStorageService.saveMetadata(metadata);
        return toDetailResponse(metadata, activeSheet, readRows(metadata, activeSheet.getSheetName()));
    }

    // 预览接口复用正式转换逻辑，只在返回前对结果规模做裁剪，避免前后端行为漂移。
    public JsonPreviewResponse previewJson(String fileId, String sheetName) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, sheetName);
        List<Map<String, String>> rows = readRows(metadata, activeSheet.getSheetName());
        // 预览与导出共用同一套转换逻辑，只是这里会额外裁剪预览数量。
        Object converted = jsonConverter.convertRows(
                rows,
                activeSheet.getMappings(),
                activeSheet.getCustomTypes(),
                normalizeOutputMode(activeSheet.getOutputMode()),
                activeSheet.getObjectKeySourceColumn()
        );
        return new JsonPreviewResponse(
                fileId,
                activeSheet.getSheetName(),
                resolveTotalRecords(converted),
                createPreviewPayload(converted)
        );
    }

    // 导出接口直接生成完整 JSON 并落盘，供浏览器以文件方式下载。
    public Path exportJson(String fileId, String sheetName) {
        ExcelFileMetadata metadata = fileStorageService.readMetadataById(fileId);
        ExcelSheetConfig activeSheet = resolveSheet(metadata, sheetName);
        // 导出使用完整结果，不做 preview 时的条数截断。
        Object converted = jsonConverter.convertRows(
                readRows(metadata, activeSheet.getSheetName()),
                activeSheet.getMappings(),
                activeSheet.getCustomTypes(),
                normalizeOutputMode(activeSheet.getOutputMode()),
                activeSheet.getObjectKeySourceColumn()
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

    // 把前端请求中的自定义类型定义规范化为后端模型，顺带补齐字段级默认类型。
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

    // 组装单个工作表的完整编辑态响应，既包含配置，也带少量样例行供页面直接渲染。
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
                normalizeOutputMode(activeSheet.getOutputMode()),
                activeSheet.getObjectKeySourceColumn(),
                activeSheet.getMappings().stream().map(this::toMappingResponse).toList(),
                activeSheet.getCustomTypes().stream().map(this::toCustomTypeResponse).toList(),
                rows.stream().limit(10).toList()
        );
    }

    private String normalizeOutputMode(String outputMode) {
        // 非 OBJECT 的值统一回退成 ARRAY，前后端都只维护这两个稳定选项。
        return "OBJECT".equalsIgnoreCase(outputMode) ? "OBJECT" : "ARRAY";
    }

    private int resolveTotalRecords(Object converted) {
        if (converted instanceof List<?> list) {
            return list.size();
        }
        if (converted instanceof Map<?, ?> map) {
            return map.size();
        }
        return 0;
    }

    // 预览内容按输出模式裁剪前若干条记录，避免大数组或大对象直接压垮前端面板。
    private Object createPreviewPayload(Object converted) {
        if (converted instanceof List<?> list) {
            return list.stream().limit(20).toList();
        }
        if (converted instanceof Map<?, ?> map) {
            // 对象模式下预览也只截前 20 个 key，避免大对象直接把页面撑爆。
            LinkedHashMap<Object, Object> preview = new LinkedHashMap<>();
            int count = 0;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (count >= 20) {
                    break;
                }
                preview.put(entry.getKey(), entry.getValue());
                count++;
            }
            return preview;
        }
        return converted;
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
        // 未显式传 sheetName 时回退到默认工作表，保证导出和预览入口行为一致。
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
