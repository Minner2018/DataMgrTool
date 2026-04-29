<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { deleteAllExcels, deleteExcel, fetchExcelDetail, fetchExcelList, fetchJsonPreview, saveMappings, uploadExcel } from './api'
import type {
  ColumnMapping,
  CustomTypeField,
  CustomTypeTemplate,
  ExcelFileDetail,
  ExcelFileSummary,
  FieldType,
  JsonFieldType,
  JsonPreviewResponse,
} from './types'

const files = ref<ExcelFileSummary[]>([])
const selectedFileId = ref('')
const fileDetail = ref<ExcelFileDetail | null>(null)
const jsonPreview = ref<JsonPreviewResponse | null>(null)
const uploadRef = ref<HTMLInputElement | null>(null)
const loading = ref(false)
const saving = ref(false)
const message = ref('可上传 Excel，切换工作表，并维护类型模板与列映射。')

const typeOptions: JsonFieldType[] = ['STRING', 'NUMBER', 'BOOLEAN', 'ARRAY', 'KEY_VALUE']

const selectedSummary = computed(() =>
  files.value.find((item) => item.id === selectedFileId.value) ?? null,
)

const customTypeOptions = computed(() => fileDetail.value?.customTypes.map((item) => item.typeName).filter(Boolean) ?? [])
const fieldTypeOptions = computed<FieldType[]>(() => [...typeOptions, ...customTypeOptions.value])
const arrayElementTypeOptions = computed<FieldType[]>(() => [...typeOptions, ...customTypeOptions.value])

function readChecked(event: Event): boolean {
  return (event.target as HTMLInputElement).checked
}

function readInputValue(event: Event): string {
  return (event.target as HTMLInputElement).value
}

function readFieldType(event: Event): FieldType {
  return (event.target as HTMLSelectElement).value
}

function stringifyContent(content: unknown): string {
  return JSON.stringify(content, null, 2)
}

function stringifyPreviewContent(content: unknown): string {
  return JSON.stringify(truncatePreviewArrays(content), null, 2)
}

function truncatePreviewArrays(content: unknown): unknown {
  if (Array.isArray(content)) {
    const truncatedItems = content.slice(0, 2).map(truncatePreviewArrays)
    return content.length > 2 ? [...truncatedItems, '......'] : truncatedItems
  }
  if (content && typeof content === 'object') {
    return Object.fromEntries(
      Object.entries(content as Record<string, unknown>).map(([key, value]) => [key, truncatePreviewArrays(value)]),
    )
  }
  return content
}

function defaultParseExample(fieldType: FieldType): string {
  return fieldType === 'KEY_VALUE' ? 'key=value' : ''
}

function defaultTemplateParseExample(fields: CustomTypeField[]): string {
  const names = fields.map((field) => field.fieldName).filter(Boolean)
  return names.length > 0 ? names.join(':') : 'field1'
}

function buildCustomFieldTypeOptions(currentTypeName: string): FieldType[] {
  return [...typeOptions, ...customTypeOptions.value.filter((typeName) => typeName !== currentTypeName)]
}

function normalizeCustomField(field: CustomTypeField): CustomTypeField {
  return {
    ...field,
    fieldType: field.fieldType || 'STRING',
    parseExample: field.parseExample || defaultParseExample(field.fieldType || 'STRING'),
    arraySeparator: field.arraySeparator || ',',
    arrayElementParseExample: field.arrayElementParseExample || '',
  }
}

function normalizeDetail(detail: ExcelFileDetail): ExcelFileDetail {
  return {
    ...detail,
    mappings: detail.mappings.map((mapping) => ({
      ...mapping,
      targetType: mapping.targetType || 'STRING',
      stripNewlines: mapping.stripNewlines ?? false,
      parseExample: mapping.parseExample || defaultParseExample(mapping.targetType || 'STRING'),
      arraySeparator: mapping.arraySeparator || ',',
      arrayElementParseExample: mapping.arrayElementParseExample || '',
    })),
    customTypes: detail.customTypes.map((customType) => ({
      ...customType,
      parseExample: customType.parseExample || defaultTemplateParseExample(customType.fields.map(normalizeCustomField)),
      fields: customType.fields.map(normalizeCustomField),
    })),
  }
}

async function loadFiles() {
  loading.value = true
  try {
    files.value = await fetchExcelList()
    if (!selectedFileId.value && files.value.length > 0) {
      await selectFile(files.value[0].id)
    }
  } catch (error) {
    message.value = error instanceof Error ? error.message : '读取文件列表失败'
  } finally {
    loading.value = false
  }
}

async function selectFile(fileId: string, sheetName?: string) {
  selectedFileId.value = fileId
  loading.value = true
  try {
    const detail = await fetchExcelDetail(fileId, sheetName)
    const preview = await fetchJsonPreview(fileId, detail.activeSheetName)
    applyServerState(detail, preview)
    message.value = `已载入 ${detail.originalFilename} / ${detail.activeSheetName}`
  } catch (error) {
    message.value = error instanceof Error ? error.message : '读取文件详情失败'
  } finally {
    loading.value = false
  }
}

async function switchSheet(sheetName: string) {
  if (!selectedFileId.value) {
    return
  }
  await selectFile(selectedFileId.value, sheetName)
}

async function handleUpload(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  if (!file) {
    return
  }

  loading.value = true
  try {
    const detail = await uploadExcel(file)
    message.value = `已上传 ${detail.originalFilename}`
    await loadFiles()
    await selectFile(detail.id, detail.activeSheetName)
  } catch (error) {
    message.value = error instanceof Error ? error.message : '上传失败'
  } finally {
    if (uploadRef.value) {
      uploadRef.value.value = ''
    }
    loading.value = false
  }
}

async function removeFile(fileId: string) {
  loading.value = true
  try {
    await deleteExcel(fileId)
    const wasSelected = selectedFileId.value === fileId
    files.value = files.value.filter((item) => item.id !== fileId)

    if (wasSelected) {
      selectedFileId.value = ''
      fileDetail.value = null
      jsonPreview.value = null
      if (files.value.length > 0) {
        await selectFile(files.value[0].id)
      }
    }

    message.value = '文件已删除。'
  } catch (error) {
    message.value = error instanceof Error ? error.message : '删除失败'
  } finally {
    loading.value = false
  }
}

async function removeAllFiles() {
  const confirmed = window.confirm('确定要清除所有数据吗？这会删除全部上传文件、配置和导出结果。')
  if (!confirmed) {
    return
  }

  loading.value = true
  try {
    await deleteAllExcels()
    files.value = []
    selectedFileId.value = ''
    fileDetail.value = null
    jsonPreview.value = null
    message.value = '全部数据已清除。'
  } catch (error) {
    message.value = error instanceof Error ? error.message : '清除全部数据失败'
  } finally {
    loading.value = false
  }
}

function applyServerState(detail: ExcelFileDetail, preview?: JsonPreviewResponse) {
  fileDetail.value = normalizeDetail(detail)
  if (preview) {
    jsonPreview.value = preview
  }
}

function updateMapping(index: number, patch: Partial<ColumnMapping>) {
  if (!fileDetail.value) {
    return
  }
  const current = fileDetail.value.mappings[index]
  const nextPatch = { ...patch }
  if (patch.targetType && patch.targetType !== current.targetType) {
    nextPatch.arrayElementType = patch.targetType === 'ARRAY' ? current.arrayElementType || 'STRING' : undefined
    nextPatch.arraySeparator = patch.targetType === 'ARRAY' ? current.arraySeparator || ',' : ''
    nextPatch.arrayElementParseExample = patch.targetType === 'ARRAY' ? current.arrayElementParseExample || '' : ''
    nextPatch.parseExample = defaultParseExample(patch.targetType)
  }
  fileDetail.value = {
    ...fileDetail.value,
    mappings: fileDetail.value.mappings.map((mapping, currentIndex) =>
      currentIndex === index ? { ...mapping, ...nextPatch } : mapping,
    ),
  }
}

function addCustomType() {
  if (!fileDetail.value) {
    return
  }
  const nextType: CustomTypeTemplate = {
    typeName: `Type${fileDetail.value.customTypes.length + 1}`,
    parseExample: 'field1',
    fields: [{
      fieldName: 'field1',
      fieldType: 'STRING',
      parseExample: '',
      arraySeparator: ',',
      arrayElementParseExample: '',
    }],
  }
  fileDetail.value = {
    ...fileDetail.value,
    customTypes: [...fileDetail.value.customTypes, nextType],
  }
}

function updateCustomType(index: number, patch: Partial<CustomTypeTemplate>) {
  if (!fileDetail.value) {
    return
  }
  fileDetail.value = {
    ...fileDetail.value,
    customTypes: fileDetail.value.customTypes.map((item, currentIndex) =>
      currentIndex === index ? { ...item, ...patch } : item,
    ),
  }
}

function removeCustomType(index: number) {
  if (!fileDetail.value) {
    return
  }
  const removed = fileDetail.value.customTypes[index]?.typeName
  fileDetail.value = {
    ...fileDetail.value,
    customTypes: fileDetail.value.customTypes.filter((_, currentIndex) => currentIndex !== index),
    mappings: fileDetail.value.mappings.map((mapping) =>
      mapping.customTypeName === removed ? { ...mapping, customTypeName: '' } : mapping,
    ),
  }
}

function addCustomField(typeIndex: number) {
  if (!fileDetail.value) {
    return
  }
  const current = fileDetail.value.customTypes[typeIndex]
  const nextField: CustomTypeField = {
    fieldName: `field${current.fields.length + 1}`,
    fieldType: 'STRING',
    parseExample: '',
    arraySeparator: ',',
    arrayElementParseExample: '',
  }
  updateCustomType(typeIndex, {
    fields: [...current.fields, nextField],
    parseExample: current.parseExample || defaultTemplateParseExample([...current.fields, nextField]),
  })
}

function updateCustomField(typeIndex: number, fieldIndex: number, patch: Partial<CustomTypeField>) {
  if (!fileDetail.value) {
    return
  }
  const currentType = fileDetail.value.customTypes[typeIndex]
  const currentField = currentType.fields[fieldIndex]
  const nextPatch = { ...patch }
  if (patch.fieldType && patch.fieldType !== currentField.fieldType) {
    nextPatch.arrayElementType = patch.fieldType === 'ARRAY' ? currentField.arrayElementType || 'STRING' : undefined
    nextPatch.arraySeparator = patch.fieldType === 'ARRAY' ? currentField.arraySeparator || ',' : ''
    nextPatch.arrayElementParseExample = patch.fieldType === 'ARRAY' ? currentField.arrayElementParseExample || '' : ''
    nextPatch.parseExample = defaultParseExample(patch.fieldType)
  }
  const nextFields = currentType.fields.map((field, currentIndex) =>
    currentIndex === fieldIndex ? { ...field, ...nextPatch } : field,
  )
  updateCustomType(typeIndex, {
    fields: nextFields,
    parseExample: currentType.parseExample || defaultTemplateParseExample(nextFields),
  })
}

function removeCustomField(typeIndex: number, fieldIndex: number) {
  if (!fileDetail.value) {
    return
  }
  const currentType = fileDetail.value.customTypes[typeIndex]
  const nextFields = currentType.fields.filter((_, currentIndex) => currentIndex !== fieldIndex)
  updateCustomType(typeIndex, {
    fields: nextFields,
    parseExample: nextFields.length > 0 ? defaultTemplateParseExample(nextFields) : '',
  })
}

async function persistMappings() {
  if (!fileDetail.value) {
    return
  }
  if (saving.value) {
    return
  }
  saving.value = true
  try {
    const detail = await saveMappings(
      fileDetail.value.id,
      fileDetail.value.activeSheetName,
      fileDetail.value.mappings,
      fileDetail.value.customTypes,
    )
    const preview = await fetchJsonPreview(detail.id, detail.activeSheetName)
    applyServerState(detail, preview)
    message.value = '工作表配置已保存，JSON 预览已更新。'
  } catch (error) {
    message.value = error instanceof Error ? error.message : '保存配置失败'
  } finally {
    saving.value = false
  }
}

function openExport() {
  if (!fileDetail.value) {
    return
  }
  const params = new URLSearchParams({ sheetName: fileDetail.value.activeSheetName })
  window.open(`/api/excels/${fileDetail.value.id}/export?${params.toString()}`, '_blank')
}

onMounted(loadFiles)
</script>

<template>
  <div class="page-shell">
    <aside class="sidebar">
      <div class="brand-card">
        <p class="eyebrow">DataMgrTool</p>
        <h1>Excel 转 JSON 管理台</h1>
        <p class="brand-copy">
          支持多工作表切换、自定义类型模板，以及单列 key=value 解析。
        </p>
      </div>

      <label class="upload-card">
        <span>上传新的 Excel</span>
        <input ref="uploadRef" type="file" accept=".xls,.xlsx" @change="handleUpload" />
      </label>

      <div class="file-list-card">
        <div class="card-header">
          <h2>文件列表</h2>
          <span>{{ files.length }}</span>
        </div>
        <button class="text-button danger" :disabled="loading" @click="removeAllFiles">
          清除所有数据
        </button>
        <div
          v-for="item in files"
          :key="item.id"
          class="file-item"
          :class="{ active: item.id === selectedFileId }"
        >
          <button class="file-item-main" @click="selectFile(item.id)">
            <strong>{{ item.originalFilename }}</strong>
            <span>{{ item.sheetCount }} 个工作表 / 默认 {{ item.sheetName }}</span>
          </button>
          <button class="text-button danger" @click="removeFile(item.id)">删除</button>
        </div>
        <p v-if="!files.length" class="empty-copy">还没有上传 Excel 文件。</p>
      </div>
    </aside>

    <main class="content">
      <section class="hero-panel">
        <div>
          <p class="eyebrow">当前状态</p>
          <h2>{{ selectedSummary?.originalFilename ?? '尚未选择文件' }}</h2>
          <p>{{ message }}</p>
        </div>
        <div class="hero-actions">
          <button class="primary" :disabled="!fileDetail || saving" @click="persistMappings()">
            {{ saving ? '保存中...' : '保存当前工作表配置' }}
          </button>
          <button class="secondary" :disabled="!selectedFileId" @click="openExport">
            导出当前工作表 JSON
          </button>
        </div>
      </section>

      <section v-if="fileDetail" class="grid-layout">
        <article class="panel panel-wide">
          <div class="card-header">
            <h3>工作表切换</h3>
            <span>{{ fileDetail.availableSheets.length }} 个</span>
          </div>
          <div class="sheet-switcher">
            <button
              v-for="sheet in fileDetail.availableSheets"
              :key="sheet.sheetName"
              class="chip-button"
              :class="{ active: sheet.sheetName === fileDetail.activeSheetName }"
              @click="switchSheet(sheet.sheetName)"
            >
              {{ sheet.sheetName }} / {{ sheet.totalRows }} 行
            </button>
          </div>
        </article>

        <article class="panel">
          <div class="card-header">
            <h3>自定义类型模板</h3>
            <button class="text-button" @click="addCustomType">新增类型</button>
          </div>
          <div class="type-list">
            <div v-for="(customType, typeIndex) in fileDetail.customTypes" :key="typeIndex" class="type-card">
              <div class="type-head">
                <input
                  :value="customType.typeName"
                  placeholder="类型名"
                  @input="updateCustomType(typeIndex, { typeName: readInputValue($event) })"
                />
                <button class="text-button danger" @click="removeCustomType(typeIndex)">删除</button>
              </div>
              <input
                :value="customType.parseExample"
                placeholder="整体解析范例，如 id:list"
                @input="updateCustomType(typeIndex, { parseExample: readInputValue($event) })"
              />
              <div v-for="(field, fieldIndex) in customType.fields" :key="fieldIndex" class="type-field-row">
                <input
                  :value="field.fieldName"
                  placeholder="字段名"
                  @input="updateCustomField(typeIndex, fieldIndex, { fieldName: readInputValue($event) })"
                />
                <select
                  :value="field.fieldType"
                  @change="updateCustomField(typeIndex, fieldIndex, { fieldType: readFieldType($event) })"
                >
                  <option v-for="type in buildCustomFieldTypeOptions(customType.typeName)" :key="type" :value="type">
                    {{ type }}
                  </option>
                </select>
                <select
                  v-if="field.fieldType === 'ARRAY'"
                  :value="field.arrayElementType"
                  @change="updateCustomField(typeIndex, fieldIndex, { arrayElementType: readInputValue($event) })"
                >
                  <option value="">未指定</option>
                  <option v-for="type in buildCustomFieldTypeOptions(customType.typeName)" :key="type" :value="type">
                    {{ type }}
                  </option>
                </select>
                <input
                  v-if="field.fieldType === 'ARRAY'"
                  :value="field.arraySeparator"
                  placeholder="数组分隔符 ,"
                  @input="updateCustomField(typeIndex, fieldIndex, { arraySeparator: readInputValue($event) })"
                />
                <input
                  v-if="field.fieldType === 'ARRAY' && field.arrayElementType === 'KEY_VALUE'"
                  :value="field.arrayElementParseExample"
                  placeholder="元素解析范例 key=value"
                  @input="updateCustomField(typeIndex, fieldIndex, { arrayElementParseExample: readInputValue($event) })"
                />
                <input
                  v-if="field.fieldType === 'KEY_VALUE'"
                  :value="field.parseExample"
                  placeholder="key=value"
                  @input="updateCustomField(typeIndex, fieldIndex, { parseExample: readInputValue($event) })"
                />
                <button class="text-button danger" @click="removeCustomField(typeIndex, fieldIndex)">删字段</button>
              </div>
              <button class="text-button" @click="addCustomField(typeIndex)">新增字段</button>
            </div>
            <p v-if="!fileDetail.customTypes.length" class="empty-copy">当前工作表还没有自定义类型模板。</p>
          </div>
        </article>

        <article class="panel">
          <div class="card-header">
            <h3>样例数据</h3>
            <span>前 {{ fileDetail.sampleRows.length }} 行</span>
          </div>
          <div class="preview-list">
            <pre v-for="(row, index) in fileDetail.sampleRows" :key="index">{{ stringifyContent(row) }}</pre>
          </div>
        </article>

        <article class="panel panel-wide">
          <div class="card-header">
            <h3>列映射配置</h3>
            <span>{{ fileDetail.mappings.length }} 列</span>
          </div>
          <div class="mapping-table mapping-table-advanced">
            <div class="mapping-row mapping-head mapping-row-advanced">
              <span>启用</span>
              <span>Excel 列</span>
              <span>归属类型</span>
              <span>JSON 字段</span>
              <span>字段类型</span>
              <span>删换行</span>
              <span>元素字段类型</span>
              <span>数组分隔符</span>
              <span>元素解析范例</span>
              <span>解析范例</span>
            </div>
            <div
              v-for="(mapping, index) in fileDetail.mappings"
              :key="mapping.sourceColumn"
              class="mapping-row mapping-row-advanced"
            >
              <label class="check-cell">
                <input
                  type="checkbox"
                  :checked="mapping.enabled"
                  @change="updateMapping(index, { enabled: readChecked($event) })"
                />
              </label>
              <span class="source-name">{{ mapping.sourceColumn }}</span>
              <select
                :value="mapping.customTypeName"
                @change="updateMapping(index, { customTypeName: readInputValue($event) })"
              >
                <option value="">ROOT</option>
                <option v-for="typeName in customTypeOptions" :key="typeName" :value="typeName">
                  {{ typeName }}
                </option>
              </select>
              <input
                :value="mapping.targetField"
                @input="updateMapping(index, { targetField: readInputValue($event) })"
              />
              <select
                :value="mapping.targetType"
                @change="updateMapping(index, { targetType: readFieldType($event) })"
              >
                <option v-for="type in fieldTypeOptions" :key="type" :value="type">
                  {{ type }}
                </option>
              </select>
              <label class="check-cell">
                <input
                  type="checkbox"
                  :checked="mapping.stripNewlines"
                  @change="updateMapping(index, { stripNewlines: readChecked($event) })"
                />
              </label>
              <select
                v-if="mapping.targetType === 'ARRAY'"
                :value="mapping.arrayElementType"
                @change="updateMapping(index, { arrayElementType: readInputValue($event) })"
              >
                <option value="">未指定</option>
                <option v-for="type in arrayElementTypeOptions" :key="type" :value="type">
                  {{ type }}
                </option>
              </select>
              <input
                v-if="mapping.targetType === 'ARRAY'"
                :value="mapping.arraySeparator"
                placeholder="数组分隔符 ,"
                @input="updateMapping(index, { arraySeparator: readInputValue($event) })"
              />
              <input
                v-if="mapping.targetType === 'ARRAY' && mapping.arrayElementType === 'KEY_VALUE'"
                :value="mapping.arrayElementParseExample"
                placeholder="元素解析范例 key=value"
                @input="updateMapping(index, { arrayElementParseExample: readInputValue($event) })"
              />
              <input
                v-if="mapping.targetType === 'KEY_VALUE'"
                :value="mapping.parseExample"
                placeholder="key=value"
                @input="updateMapping(index, { parseExample: readInputValue($event) })"
              />
            </div>
          </div>
        </article>

        <article class="panel panel-wide">
          <div class="card-header">
            <h3>JSON 预览</h3>
            <span>{{ jsonPreview?.sheetName ?? fileDetail.activeSheetName }} / {{ jsonPreview?.totalRecords ?? 0 }} 条</span>
          </div>
          <pre class="json-box">{{ stringifyPreviewContent(jsonPreview?.previewRecords ?? []) }}</pre>
        </article>
      </section>

      <section v-else class="empty-panel">
        <p>上传一个 Excel 文件后，这里会展示工作表切换、类型模板、列映射和 JSON 预览。</p>
      </section>
    </main>
  </div>
</template>
