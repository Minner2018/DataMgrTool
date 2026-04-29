<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { deleteAllExcels, deleteExcel, fetchExcelDetail, fetchExcelList, fetchJsonPreview, saveMappings, uploadExcel } from '../api'
import FileSidebar from '../components/file/FileSidebar.vue'
import WorkbenchHeader from '../components/layout/WorkbenchHeader.vue'
import MappingTable from '../components/mapping/MappingTable.vue'
import JsonPreviewPanel from '../components/preview/JsonPreviewPanel.vue'
import SampleRowsPanel from '../components/preview/SampleRowsPanel.vue'
import SheetSwitcher from '../components/sheet/SheetSwitcher.vue'
import CustomTypeEditor from '../components/type/CustomTypeEditor.vue'
import type {
  ColumnMapping,
  CustomTypeField,
  CustomTypeTemplate,
  ExcelFileDetail,
  ExcelFileSummary,
  FieldType,
  JsonFieldType,
  JsonOutputMode,
  JsonPreviewResponse,
} from '../types'

const files = ref<ExcelFileSummary[]>([])
const selectedFileId = ref('')
const fileDetail = ref<ExcelFileDetail | null>(null)
const jsonPreview = ref<JsonPreviewResponse | null>(null)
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

function stringifyContent(content: unknown): string {
  return JSON.stringify(content, null, 2)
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
    outputMode: detail.outputMode || 'ARRAY',
    objectKeySourceColumn: detail.objectKeySourceColumn || '',
    // 服务端可能返回历史配置或缺省字段，这里统一补齐前端编辑态所需默认值。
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

// 初始化文件侧边栏，并在首次进入时自动选中第一份文件加载工作区。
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

// 切换文件或工作表时同时刷新详情和 JSON 预览，避免页面出现配置与结果错位。
async function selectFile(fileId: string, sheetName?: string) {
  selectedFileId.value = fileId
  loading.value = true
  try {
    // 详情与预览始终成对刷新，避免用户看到的结构和当前编辑配置不一致。
    const detail = await fetchExcelDetail(fileId, sheetName)
    const preview = await fetchJsonPreview(fileId, detail.activeSheetName)
    applyServerState(detail, preview)
    message.value = `已载入 ${detail.originalFilename} / ${detail.activeSheetName}`
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '读取文件详情失败')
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

// 上传成功后重新刷新文件列表，并把当前视图切到新文件的默认工作表。
async function handleUpload(file: File) {
  loading.value = true
  try {
    const detail = await uploadExcel(file)
    ElMessage.success(`已上传 ${detail.originalFilename}`)
    message.value = `已上传 ${detail.originalFilename}`
    await loadFiles()
    await selectFile(detail.id, detail.activeSheetName)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '上传失败')
    message.value = error instanceof Error ? error.message : '上传失败'
  } finally {
    loading.value = false
  }
}

// 删除文件后顺带修正当前选中态，保证工作区不会引用已失效的数据。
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

    ElMessage.success('文件已删除。')
    message.value = '文件已删除。'
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
    message.value = error instanceof Error ? error.message : '删除失败'
  } finally {
    loading.value = false
  }
}

// 清空全部数据前先走确认弹窗，确认后再统一重置本地工作区状态。
async function removeAllFiles() {
  try {
    await ElMessageBox.confirm(
      '这会删除全部上传文件、配置和导出结果。',
      '确定要清除所有数据吗？',
      {
        confirmButtonText: '清除',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  loading.value = true
  try {
    await deleteAllExcels()
    files.value = []
    selectedFileId.value = ''
    fileDetail.value = null
    jsonPreview.value = null
    ElMessage.success('全部数据已清除。')
    message.value = '全部数据已清除。'
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '清除全部数据失败')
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

// 更新单列映射时顺带清理旧类型残留的附属配置，避免切类型后带脏数据保存。
function updateMapping(index: number, patch: Partial<ColumnMapping>) {
  if (!fileDetail.value) {
    return
  }
  const current = fileDetail.value.mappings[index]
  const nextPatch = { ...patch }
  // 字段类型切换时顺手重置相关附属配置，避免旧配置残留污染新类型。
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

// 切换输出模式时同步维护对象模式专用配置，保证表单语义始终一致。
function updateOutputMode(outputMode: JsonOutputMode) {
  if (!fileDetail.value) {
    return
  }
  fileDetail.value = {
    ...fileDetail.value,
    outputMode,
    // 切回数组模式时清掉对象 key 列，避免用户误以为该配置仍会生效。
    objectKeySourceColumn: outputMode === 'OBJECT' ? fileDetail.value.objectKeySourceColumn || '' : '',
  }
}

function updateObjectKeySourceColumn(objectKeySourceColumn: string) {
  if (!fileDetail.value) {
    return
  }
  fileDetail.value = {
    ...fileDetail.value,
    objectKeySourceColumn,
  }
}

// 新增自定义类型时直接给出一组可编辑的最小骨架，降低首次配置成本。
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

// 删除类型时要同步清理映射里对该类型名的引用，避免留下失效配置。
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

// 自定义字段类型变更时和列映射一样，需要重置数组等附属配置。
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

// 保存时提交的是整个工作表配置快照，成功后再用服务端结果回填本地状态。
async function persistMappings() {
  if (!fileDetail.value) {
    return
  }
  if (saving.value) {
    return
  }
  saving.value = true
  try {
    // 这里保存的是整个工作表配置快照，不只是映射表本身。
    const detail = await saveMappings(
      fileDetail.value.id,
      fileDetail.value.activeSheetName,
      fileDetail.value.outputMode,
      fileDetail.value.objectKeySourceColumn || '',
      fileDetail.value.mappings,
      fileDetail.value.customTypes,
    )
    const preview = await fetchJsonPreview(detail.id, detail.activeSheetName)
    // 保存后重新吃一遍服务端返回值，保证本地状态和最终持久化结果完全一致。
    applyServerState(detail, preview)
    ElMessage.success('工作表配置已保存。')
    message.value = '工作表配置已保存，JSON 预览已更新。'
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存配置失败')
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
    <FileSidebar
      :files="files"
      :loading="loading"
      :selected-file-id="selectedFileId"
      @upload="handleUpload"
      @select-file="selectFile"
      @remove-file="removeFile"
      @remove-all-files="removeAllFiles"
    />

    <main class="content">
      <WorkbenchHeader
        :file-detail="fileDetail"
        :message="message"
        :saving="saving"
        :selected-file-id="selectedFileId"
        :selected-summary="selectedSummary"
        @persist-mappings="persistMappings"
        @open-export="openExport"
      />

      <section v-if="fileDetail" class="grid-layout">
        <SheetSwitcher
          class="panel panel-wide"
          :active-sheet-name="fileDetail.activeSheetName"
          :available-sheets="fileDetail.availableSheets"
          @switch-sheet="switchSheet"
        />

        <CustomTypeEditor
          :build-custom-field-type-options="buildCustomFieldTypeOptions"
          :custom-types="fileDetail.customTypes"
          @add-custom-field="addCustomField"
          @add-custom-type="addCustomType"
          @remove-custom-field="removeCustomField"
          @remove-custom-type="removeCustomType"
          @update-custom-field="updateCustomField"
          @update-custom-type="updateCustomType"
        />

        <SampleRowsPanel :sample-rows="fileDetail.sampleRows" :stringify-content="stringifyContent" />

        <MappingTable
          :array-element-type-options="arrayElementTypeOptions"
          :columns="fileDetail.columns"
          :field-type-options="fieldTypeOptions"
          :mappings="fileDetail.mappings"
          :object-key-source-column="fileDetail.objectKeySourceColumn"
          :output-mode="fileDetail.outputMode"
          @update-object-key-source-column="updateObjectKeySourceColumn"
          @update-mapping="updateMapping"
          @update-output-mode="updateOutputMode"
        />

        <JsonPreviewPanel
          :active-sheet-name="fileDetail.activeSheetName"
          :json-preview="jsonPreview"
          :truncate-preview-arrays="truncatePreviewArrays"
        />
      </section>

      <section v-else class="empty-panel">
        <p>上传一个 Excel 文件后，这里会展示工作表切换、类型模板、列映射和 JSON 预览。</p>
      </section>
    </main>
  </div>
</template>
