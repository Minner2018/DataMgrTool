<script setup lang="ts">
import { ref } from 'vue'
import type { CustomTypeField, CustomTypeTemplate, FieldType } from '../../types'

defineProps<{
  buildCustomFieldTypeOptions: (currentTypeName: string) => FieldType[]
  customTypes: CustomTypeTemplate[]
}>()

const emit = defineEmits<{
  addCustomField: [typeIndex: number]
  addCustomType: []
  removeCustomField: [typeIndex: number, fieldIndex: number]
  removeCustomType: [typeIndex: number]
  updateCustomField: [typeIndex: number, fieldIndex: number, patch: Partial<CustomTypeField>]
  updateCustomType: [typeIndex: number, patch: Partial<CustomTypeTemplate>]
}>()

const expandedTypeNames = ref<string[]>([])

function updateTypeName(typeIndex: number, value: CustomTypeTemplate['typeName']) {
  emit('updateCustomType', typeIndex, { typeName: value })
}

function updateTypeParseExample(typeIndex: number, value: CustomTypeTemplate['parseExample']) {
  emit('updateCustomType', typeIndex, { parseExample: value })
}

function updateFieldName(typeIndex: number, fieldIndex: number, value: CustomTypeField['fieldName']) {
  emit('updateCustomField', typeIndex, fieldIndex, { fieldName: value })
}

function updateFieldType(typeIndex: number, fieldIndex: number, value: CustomTypeField['fieldType']) {
  emit('updateCustomField', typeIndex, fieldIndex, { fieldType: value })
}

function updateArrayElementType(typeIndex: number, fieldIndex: number, value: CustomTypeField['arrayElementType']) {
  emit('updateCustomField', typeIndex, fieldIndex, { arrayElementType: value })
}

function updateArraySeparator(typeIndex: number, fieldIndex: number, value: CustomTypeField['arraySeparator']) {
  emit('updateCustomField', typeIndex, fieldIndex, { arraySeparator: value })
}

function updateArrayElementParseExample(
  typeIndex: number,
  fieldIndex: number,
  value: CustomTypeField['arrayElementParseExample'],
) {
  emit('updateCustomField', typeIndex, fieldIndex, { arrayElementParseExample: value })
}

function updateFieldParseExample(typeIndex: number, fieldIndex: number, value: CustomTypeField['parseExample']) {
  emit('updateCustomField', typeIndex, fieldIndex, { parseExample: value })
}

function getTypePanelName(typeIndex: number): string {
  return `type-${typeIndex}`
}

function getTypeTitle(customType: CustomTypeTemplate, typeIndex: number): string {
  return customType.typeName.trim() || `未命名类型 ${typeIndex + 1}`
}

function handleAddCustomType() {
  emit('addCustomType')
}

function handleRemoveCustomType(typeIndex: number) {
  const panelName = getTypePanelName(typeIndex)
  expandedTypeNames.value = expandedTypeNames.value.filter((name) => name !== panelName)
  emit('removeCustomType', typeIndex)
}

function handleAddCustomField(typeIndex: number) {
  const panelName = getTypePanelName(typeIndex)
  // 新增字段时自动展开对应类型，避免字段已经加上但用户没看到的错觉。
  if (!expandedTypeNames.value.includes(panelName)) {
    expandedTypeNames.value = [...expandedTypeNames.value, panelName]
  }
  emit('addCustomField', typeIndex)
}
</script>

<template>
  <el-card class="panel" shadow="never">
    <div class="card-header">
      <h3>自定义类型模板</h3>
      <el-button text @click="handleAddCustomType">新增类型</el-button>
    </div>
    <div class="type-list">
      <el-collapse v-model="expandedTypeNames" class="type-collapse">
        <el-collapse-item
          v-for="(customType, typeIndex) in customTypes"
          :key="getTypePanelName(typeIndex)"
          :name="getTypePanelName(typeIndex)"
          class="type-card type-collapse-item"
        >
          <template #title>
            <!-- 折叠头只展示摘要，编辑细节放到展开区里，减少长表单的视觉压力。 -->
            <div class="type-summary">
              <div class="type-summary-main">
                <strong>{{ getTypeTitle(customType, typeIndex) }}</strong>
                <span class="type-summary-copy">
                  {{ customType.fields.length }} 个字段
                  <template v-if="customType.parseExample">
                    / {{ customType.parseExample }}
                  </template>
                </span>
              </div>
              <el-tag size="small" effect="plain" round>
                {{ customType.fields.length }} fields
              </el-tag>
            </div>
          </template>

          <div class="type-editor-body">
            <div class="type-meta-grid">
              <div class="type-meta-item">
                <label>类型名</label>
                <el-input
                  :model-value="customType.typeName"
                  placeholder="类型名"
                  @update:model-value="updateTypeName(typeIndex, $event)"
                />
              </div>
              <div class="type-meta-item">
                <label>整体解析范例</label>
                <el-input
                  :model-value="customType.parseExample"
                  placeholder="整体解析范例，如 id:list"
                  @update:model-value="updateTypeParseExample(typeIndex, $event)"
                />
              </div>
            </div>

            <div class="type-fields-section">
              <div class="type-section-head">
                <span>字段列表</span>
                <el-button text @click="handleAddCustomField(typeIndex)">新增字段</el-button>
              </div>

              <div class="field-stack">
                <div v-for="(field, fieldIndex) in customType.fields" :key="fieldIndex" class="field-card">
                  <div class="field-card-head">
                    <div class="field-card-title">
                      <strong>{{ field.fieldName || `字段 ${fieldIndex + 1}` }}</strong>
                      <span>{{ field.fieldType }}</span>
                    </div>
                    <el-button class="danger" text @click="emit('removeCustomField', typeIndex, fieldIndex)">删除字段</el-button>
                  </div>

                  <div class="field-grid">
                    <div class="field-item">
                      <label>字段名</label>
                      <el-input
                        :model-value="field.fieldName"
                        placeholder="字段名"
                        @update:model-value="updateFieldName(typeIndex, fieldIndex, $event)"
                      />
                    </div>

                    <div class="field-item">
                      <label>字段类型</label>
                      <!-- 字段类型决定后续是否需要展开数组元素类型、解析范例等附加配置。 -->
                      <el-select
                        :model-value="field.fieldType"
                        @update:model-value="updateFieldType(typeIndex, fieldIndex, $event)"
                      >
                        <el-option
                          v-for="type in buildCustomFieldTypeOptions(customType.typeName)"
                          :key="type"
                          :label="type"
                          :value="type"
                        />
                      </el-select>
                    </div>

                    <div v-if="field.fieldType === 'ARRAY'" class="field-item">
                      <label>元素类型</label>
                      <el-select
                        :model-value="field.arrayElementType"
                        placeholder="未指定"
                        @update:model-value="updateArrayElementType(typeIndex, fieldIndex, $event)"
                      >
                        <el-option label="未指定" value="" />
                        <el-option
                          v-for="type in buildCustomFieldTypeOptions(customType.typeName)"
                          :key="type"
                          :label="type"
                          :value="type"
                        />
                      </el-select>
                    </div>

                    <div v-if="field.fieldType === 'ARRAY'" class="field-item">
                      <label>数组分隔符</label>
                      <el-input
                        :model-value="field.arraySeparator"
                        placeholder="数组分隔符 ,"
                        @update:model-value="updateArraySeparator(typeIndex, fieldIndex, $event)"
                      />
                    </div>

                    <div v-if="field.fieldType === 'ARRAY' && field.arrayElementType === 'KEY_VALUE'" class="field-item field-item-wide">
                      <label>元素解析范例</label>
                      <el-input
                        :model-value="field.arrayElementParseExample"
                        placeholder="元素解析范例 key=value"
                        @update:model-value="updateArrayElementParseExample(typeIndex, fieldIndex, $event)"
                      />
                    </div>

                    <div v-if="field.fieldType === 'KEY_VALUE'" class="field-item field-item-wide">
                      <label>解析范例</label>
                      <el-input
                        :model-value="field.parseExample"
                        placeholder="key=value"
                        @update:model-value="updateFieldParseExample(typeIndex, fieldIndex, $event)"
                      />
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <div class="type-actions">
              <el-button class="danger" text @click="handleRemoveCustomType(typeIndex)">删除类型</el-button>
            </div>
          </div>
        </el-collapse-item>
      </el-collapse>
      <p v-if="!customTypes.length" class="empty-copy">当前工作表还没有自定义类型模板。</p>
    </div>
  </el-card>
</template>
