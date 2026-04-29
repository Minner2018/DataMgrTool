package com.example.datamgrtool.service;

import com.example.datamgrtool.model.ColumnMapping;
import com.example.datamgrtool.model.CustomTypeField;
import com.example.datamgrtool.model.CustomTypeTemplate;
import com.example.datamgrtool.model.JsonFieldType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class JsonConverter {

    private static final Pattern ENTRY_SPLITTER = Pattern.compile("[\\r\\n;,；，]+");

    private final ObjectMapper objectMapper;

    public JsonConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    // 把工作表原始行集转换成最终 JSON 结构，入口只负责选择数组或对象两种输出模式。
    public Object convertRows(List<Map<String, String>> rows,
                              List<ColumnMapping> mappings,
                              List<CustomTypeTemplate> customTypes,
                              String outputMode,
                              String objectKeySourceColumn) {
        Map<String, CustomTypeTemplate> customTypeMap = buildCustomTypeMap(customTypes);
        // 工作表级配置决定最终是输出数组，还是按某一列聚合为对象。
        if ("OBJECT".equalsIgnoreCase(outputMode)) {
            return convertRowsAsObject(rows, mappings, customTypeMap, objectKeySourceColumn);
        }

        List<Map<String, Object>> results = new ArrayList<>();
        for (Map<String, String> row : rows) {
            results.add(convertSingleRow(row, mappings, customTypeMap));
        }
        return results;
    }

    public String toPrettyJson(Object content) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(content);
        } catch (JacksonException ex) {
            throw new IllegalStateException("序列化 JSON 失败: " + ex.getMessage(), ex);
        }
    }

    // 将单行 Excel 数据按映射逐列写入目标对象，并处理对象层级路径和类型转换。
    private Map<String, Object> convertSingleRow(Map<String, String> row,
                                                 List<ColumnMapping> mappings,
                                                 Map<String, CustomTypeTemplate> customTypeMap) {
        Map<String, Object> converted = new LinkedHashMap<>();
        for (ColumnMapping mapping : mappings) {
            if (!mapping.isEnabled() || !StringUtils.hasText(mapping.getTargetField())) {
                continue;
            }
            String rawValue = row.getOrDefault(mapping.getSourceColumn(), "");
            if (mapping.isStripNewlines()) {
                rawValue = rawValue.replace("\r", "").replace("\n", "");
            }
            Object value = convertValue(rawValue, mapping.getTargetType(), mapping.getParseExample(),
                    mapping.getArraySeparator(), mapping.getArrayElementParseExample(),
                    mapping.getArrayElementType(), customTypeMap);
            // customTypeName 现在承载的是对象路径，留空表示直接挂到根层。
            if (StringUtils.hasText(mapping.getCustomTypeName())) {
                putValueByPath(converted, mapping.getCustomTypeName(), mapping.getTargetField(), value);
            } else {
                converted.put(mapping.getTargetField(), value);
            }
        }
        return converted;
    }

    // 对象输出模式会把每一行先转成普通对象，再用指定列的值作为外层 key 聚合。
    private Map<String, Object> convertRowsAsObject(List<Map<String, String>> rows,
                                                    List<ColumnMapping> mappings,
                                                    Map<String, CustomTypeTemplate> customTypeMap,
                                                    String objectKeySourceColumn) {
        LinkedHashMap<String, Object> results = new LinkedHashMap<>();
        // 未指定 key 列时直接返回空对象，避免误导出不可预测的结构。
        if (!StringUtils.hasText(objectKeySourceColumn)) {
            return results;
        }

        for (Map<String, String> row : rows) {
            String key = row.getOrDefault(objectKeySourceColumn, "");
            if (!StringUtils.hasText(key)) {
                continue;
            }
            // 同 key 的后续行会覆盖前面的结果，这与当前 README 中记录的规则保持一致。
            results.put(key.trim(), convertSingleRow(row, mappings, customTypeMap));
        }
        return results;
    }

    // 统一分发各种目标类型的解析逻辑，自定义类型优先，内置类型作为兜底分支。
    private Object convertValue(String rawValue,
                                String targetType,
                                String parseExample,
                                String arraySeparator,
                                String arrayElementParseExample,
                                String arrayElementType,
                                Map<String, CustomTypeTemplate> customTypeMap) {
        // 先判断是否命中自定义类型；否则再退回内置基础类型分支。
        String actualTargetType = StringUtils.hasText(targetType) ? targetType.trim() : JsonFieldType.STRING.name();
        if (isCustomType(actualTargetType, customTypeMap)) {
            return toCustomTypeValue(rawValue, customTypeMap.get(actualTargetType), customTypeMap);
        }

        JsonFieldType builtinType = resolveBuiltinType(actualTargetType);
        return switch (builtinType) {
            case STRING -> StringUtils.hasText(rawValue) ? rawValue : "";
            case NUMBER -> toNumber(rawValue);
            case BOOLEAN -> toBoolean(rawValue);
            case ARRAY -> toArray(rawValue, arraySeparator, arrayElementParseExample, arrayElementType, customTypeMap);
            case KEY_VALUE -> toKeyValueMap(rawValue, parseExample);
        };
    }

    private Object toNumber(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return "";
        }
        try {
            return new BigDecimal(rawValue);
        } catch (NumberFormatException ex) {
            return rawValue;
        }
    }

    private boolean toBoolean(String rawValue) {
        String normalized = rawValue == null ? "" : rawValue.trim().toLowerCase(Locale.ROOT);
        return List.of("true", "1", "yes", "y", "是").contains(normalized);
    }

    // 数组字段同时兼容 JSON 数组文本和分隔符文本两种输入形式。
    private List<Object> toArray(String rawValue,
                                 String arraySeparator,
                                 String arrayElementParseExample,
                                 String elementType,
                                 Map<String, CustomTypeTemplate> customTypeMap) {
        if (!StringUtils.hasText(rawValue)) {
            return Collections.emptyList();
        }
        // 优先把看起来像 JSON 数组的内容按结构解析；失败后再退回分隔符拆分。
        if (rawValue.trim().startsWith("[")) {
            try {
                List<Object> parsed = objectMapper.readValue(rawValue, new TypeReference<List<Object>>() {
                });
                return parsed.stream()
                        .map(item -> convertArrayElement(item, elementType, arrayElementParseExample, customTypeMap))
                        .toList();
            } catch (JacksonException ignored) {
            }
        }
        return splitArrayItems(rawValue, arraySeparator).stream()
                .map(item -> convertArrayElement(item, elementType, arrayElementParseExample, customTypeMap))
                .toList();
    }

    private Object convertArrayElement(Object rawElement,
                                       String elementType,
                                       String elementParseExample,
                                       Map<String, CustomTypeTemplate> customTypeMap) {
        if (rawElement instanceof Map<?, ?> mapElement) {
            return convertParsedObject(mapElement, elementType, customTypeMap);
        }
        return convertValue(rawElement == null ? "" : String.valueOf(rawElement),
                elementType, elementParseExample, ",", "", null, customTypeMap);
    }

    // 自定义类型既能直接吃结构化 JSON，也能根据模板示例从普通文本里拆字段。
    private Object toCustomTypeValue(String rawValue,
                                     CustomTypeTemplate template,
                                     Map<String, CustomTypeTemplate> customTypeMap) {
        if (!StringUtils.hasText(rawValue)) {
            return Collections.emptyMap();
        }
        // 自定义类型既支持直接喂 JSON 对象，也支持通过模板示例把纯文本拆成字段。
        if (rawValue.trim().startsWith("{")) {
            try {
                Map<String, Object> parsed = objectMapper.readValue(rawValue, new TypeReference<Map<String, Object>>() {
                });
                return convertTypedObject(parsed, template, customTypeMap);
            } catch (JacksonException ignored) {
            }
        }
        Map<String, Object> parsedByExample = parseByTemplateExample(rawValue, template);
        return convertTypedObject(parsedByExample, template, customTypeMap);
    }

    // 按模板字段定义递归转换一个对象，确保字段类型、自定义类型和数组规则都生效。
    private Map<String, Object> convertTypedObject(Map<?, ?> rawObject,
                                                   CustomTypeTemplate template,
                                                   Map<String, CustomTypeTemplate> customTypeMap) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (CustomTypeField field : template.getFields()) {
            if (!StringUtils.hasText(field.getFieldName())) {
                continue;
            }
            Object rawFieldValue = rawObject.get(field.getFieldName());
            if (rawFieldValue instanceof Map<?, ?> nestedObject) {
                result.put(field.getFieldName(), convertParsedObject(nestedObject, field.getFieldType(), customTypeMap));
                continue;
            }
            result.put(field.getFieldName(), convertValue(rawFieldValue == null ? "" : String.valueOf(rawFieldValue),
                    field.getFieldType(), field.getParseExample(), field.getArraySeparator(),
                    field.getArrayElementParseExample(), field.getArrayElementType(), customTypeMap));
        }
        return result;
    }

    // 处理已经被 JSON 解析成对象的值，自定义类型继续细化，普通对象则原样转成字符串键映射。
    private Object convertParsedObject(Map<?, ?> rawObject,
                                       String targetType,
                                       Map<String, CustomTypeTemplate> customTypeMap) {
        String actualTargetType = StringUtils.hasText(targetType) ? targetType.trim() : JsonFieldType.KEY_VALUE.name();
        if (isCustomType(actualTargetType, customTypeMap)) {
            return convertTypedObject(rawObject, customTypeMap.get(actualTargetType), customTypeMap);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : rawObject.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    // KEY_VALUE 类型支持 JSON 对象和 key=value 文本两类来源，并自动拆成有序映射。
    private Map<String, Object> toKeyValueMap(String rawValue, String parseExample) {
        if (!StringUtils.hasText(rawValue)) {
            return Collections.emptyMap();
        }
        if (rawValue.trim().startsWith("{")) {
            try {
                return objectMapper.readValue(rawValue, new TypeReference<Map<String, Object>>() {
                });
            } catch (JacksonException ignored) {
            }
        }
        String pairSeparator = resolveKeyValueSeparator(parseExample);
        Map<String, Object> result = new LinkedHashMap<>();
        for (String entry : ENTRY_SPLITTER.split(rawValue)) {
            String trimmed = entry.trim();
            if (!StringUtils.hasText(trimmed)) {
                continue;
            }
            int index = trimmed.indexOf(pairSeparator);
            if (index < 0) {
                result.put(trimmed, "");
                continue;
            }
            String key = trimmed.substring(0, index).trim();
            String value = trimmed.substring(index + pairSeparator.length()).trim();
            if (StringUtils.hasText(key)) {
                result.put(key, value);
            }
        }
        return result;
    }

    private String resolveKeyValueSeparator(String parseExample) {
        if (!StringUtils.hasText(parseExample)) {
            return "=";
        }
        int keyIndex = parseExample.indexOf("key");
        int valueIndex = parseExample.indexOf("value");
        if (keyIndex >= 0 && valueIndex > keyIndex + 3) {
            return parseExample.substring(keyIndex + 3, valueIndex);
        }
        return "=";
    }

    // 根据模板示例中的字段占位顺序拼装正则，从一段原始文本中提取各字段值。
    private Map<String, Object> parseByTemplateExample(String rawValue, CustomTypeTemplate template) {
        List<String> fieldNames = template.getFields().stream()
                .map(CustomTypeField::getFieldName)
                .filter(StringUtils::hasText)
                .toList();
        if (fieldNames.isEmpty()) {
            return Collections.emptyMap();
        }
        if (fieldNames.size() == 1) {
            return Collections.singletonMap(fieldNames.get(0), rawValue);
        }

        // 解析范例的本质是把字段名当占位符，再据此拼出一个提取各字段值的正则。
        String actualExample = StringUtils.hasText(template.getParseExample())
                ? template.getParseExample()
                : String.join(":", fieldNames);
        List<FieldMarker> markers = locateFieldMarkers(actualExample, fieldNames);
        if (markers.isEmpty()) {
            return Collections.singletonMap(fieldNames.get(0), rawValue);
        }

        StringBuilder regex = new StringBuilder("^");
        int cursor = 0;
        for (int index = 0; index < markers.size(); index++) {
            FieldMarker marker = markers.get(index);
            regex.append(Pattern.quote(actualExample.substring(cursor, marker.start())));
            regex.append(index == markers.size() - 1 ? "(.*)" : "(.*?)");
            cursor = marker.end();
        }
        regex.append(Pattern.quote(actualExample.substring(cursor)));
        regex.append("$");

        Matcher matcher = Pattern.compile(regex.toString()).matcher(rawValue);
        if (!matcher.matches()) {
            return Collections.singletonMap(fieldNames.get(0), rawValue);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (int index = 0; index < markers.size(); index++) {
            result.put(markers.get(index).fieldName(), matcher.group(index + 1).trim());
        }
        return result;
    }

    private List<FieldMarker> locateFieldMarkers(String example, List<String> fieldNames) {
        List<FieldMarker> markers = new ArrayList<>();
        for (String fieldName : fieldNames) {
            int index = example.indexOf(fieldName);
            if (index >= 0) {
                markers.add(new FieldMarker(fieldName, index, index + fieldName.length()));
            }
        }
        markers.sort(Comparator.comparingInt(FieldMarker::start));
        return markers;
    }

    private List<String> splitArrayItems(String rawValue, String arraySeparator) {
        String actualSeparator = StringUtils.hasText(arraySeparator) ? arraySeparator : ",";
        if (rawValue.contains(actualSeparator)) {
            List<String> values = new ArrayList<>();
            for (String part : rawValue.split(Pattern.quote(actualSeparator))) {
                String trimmed = part.trim();
                if (StringUtils.hasText(trimmed)) {
                    values.add(trimmed);
                }
            }
            if (!values.isEmpty()) {
                return values;
            }
        }
        List<String> values = new ArrayList<>();
        for (String part : ENTRY_SPLITTER.split(rawValue)) {
            String trimmed = part.trim();
            if (StringUtils.hasText(trimmed)) {
                values.add(trimmed);
            }
        }
        return values.isEmpty() ? List.of(rawValue.trim()) : values;
    }

    private boolean isCustomType(String targetType, Map<String, CustomTypeTemplate> customTypeMap) {
        return StringUtils.hasText(targetType) && customTypeMap.containsKey(targetType.trim());
    }

    private JsonFieldType resolveBuiltinType(String targetType) {
        try {
            return JsonFieldType.valueOf(targetType.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return JsonFieldType.STRING;
        }
    }

    private Map<String, CustomTypeTemplate> buildCustomTypeMap(List<CustomTypeTemplate> customTypes) {
        Map<String, CustomTypeTemplate> result = new LinkedHashMap<>();
        for (CustomTypeTemplate customType : customTypes) {
            if (StringUtils.hasText(customType.getTypeName())) {
                result.put(customType.getTypeName().trim(), customType);
            }
        }
        return result;
    }

    // 按 aa.bb.cc 这样的路径逐层创建嵌套对象，把字段挂到目标层级下。
    private void putValueByPath(Map<String, Object> root, String objectPath, String targetField, Object value) {
        Map<String, Object> current = root;
        // 允许通过 aa.bb.cc 这种路径把同一行的值逐层挂进嵌套对象里。
        for (String segment : objectPath.split("\\.")) {
            if (!StringUtils.hasText(segment)) {
                continue;
            }
            String actualSegment = segment.trim();
            Object nextNode = current.get(actualSegment);
            if (!(nextNode instanceof Map<?, ?>)) {
                Map<String, Object> nested = new LinkedHashMap<>();
                current.put(actualSegment, nested);
                current = nested;
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> nested = (Map<String, Object>) nextNode;
            current = nested;
        }
        current.put(targetField, value);
    }

    private record FieldMarker(String fieldName, int start, int end) {
    }
}
