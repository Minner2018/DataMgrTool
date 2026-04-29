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

    public List<Map<String, Object>> convertRows(List<Map<String, String>> rows,
                                                 List<ColumnMapping> mappings,
                                                 List<CustomTypeTemplate> customTypes) {
        Map<String, CustomTypeTemplate> customTypeMap = buildCustomTypeMap(customTypes);
        List<Map<String, Object>> results = new ArrayList<>();
        for (Map<String, String> row : rows) {
            Map<String, Object> converted = new LinkedHashMap<>();
            Map<String, Map<String, Object>> nestedTypes = initializeNestedTypes(customTypes);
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
                if (StringUtils.hasText(mapping.getCustomTypeName())) {
                    nestedTypes.computeIfAbsent(mapping.getCustomTypeName(), key -> new LinkedHashMap<>())
                            .put(mapping.getTargetField(), value);
                } else {
                    converted.put(mapping.getTargetField(), value);
                }
            }
            for (Map.Entry<String, Map<String, Object>> entry : nestedTypes.entrySet()) {
                if (!entry.getValue().isEmpty()) {
                    converted.put(entry.getKey(), entry.getValue());
                }
            }
            results.add(converted);
        }
        return results;
    }

    public String toPrettyJson(List<Map<String, Object>> content) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(content);
        } catch (JacksonException ex) {
            throw new IllegalStateException("序列化 JSON 失败: " + ex.getMessage(), ex);
        }
    }

    private Object convertValue(String rawValue,
                                String targetType,
                                String parseExample,
                                String arraySeparator,
                                String arrayElementParseExample,
                                String arrayElementType,
                                Map<String, CustomTypeTemplate> customTypeMap) {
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

    private List<Object> toArray(String rawValue,
                                 String arraySeparator,
                                 String arrayElementParseExample,
                                 String elementType,
                                 Map<String, CustomTypeTemplate> customTypeMap) {
        if (!StringUtils.hasText(rawValue)) {
            return Collections.emptyList();
        }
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

    private Object toCustomTypeValue(String rawValue,
                                     CustomTypeTemplate template,
                                     Map<String, CustomTypeTemplate> customTypeMap) {
        if (!StringUtils.hasText(rawValue)) {
            return Collections.emptyMap();
        }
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

    private Map<String, Map<String, Object>> initializeNestedTypes(List<CustomTypeTemplate> customTypes) {
        Map<String, Map<String, Object>> nestedTypes = new LinkedHashMap<>();
        for (CustomTypeTemplate customType : customTypes) {
            if (StringUtils.hasText(customType.getTypeName())) {
                nestedTypes.put(customType.getTypeName(), new LinkedHashMap<>());
            }
        }
        return nestedTypes;
    }

    private record FieldMarker(String fieldName, int start, int end) {
    }
}
