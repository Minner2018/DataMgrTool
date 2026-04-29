<script setup lang="ts">
import type { JsonPreviewResponse } from '../../types'

const props = defineProps<{
  activeSheetName: string
  jsonPreview: JsonPreviewResponse | null
  truncatePreviewArrays: (content: unknown) => unknown
}>()

function stringifyPreviewContent(content: unknown): string {
  return JSON.stringify(props.truncatePreviewArrays(content), null, 2)
}
</script>

<template>
  <el-card class="panel panel-wide" shadow="never">
    <div class="card-header">
      <h3>JSON 预览</h3>
      <span>{{ jsonPreview?.sheetName ?? activeSheetName }} / {{ jsonPreview?.totalRecords ?? 0 }} 条</span>
    </div>
    <pre class="json-box">{{ stringifyPreviewContent(jsonPreview?.previewRecords ?? []) }}</pre>
  </el-card>
</template>
