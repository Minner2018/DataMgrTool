<script setup lang="ts">
import type { ExcelFileDetail, ExcelFileSummary } from '../../types'

defineProps<{
  fileDetail: ExcelFileDetail | null
  message: string
  saving: boolean
  selectedFileId: string
  selectedSummary: ExcelFileSummary | null
}>()

const emit = defineEmits<{
  persistMappings: []
  openExport: []
}>()
</script>

<template>
  <el-card class="hero-panel" shadow="never">
    <div>
      <p class="eyebrow">当前状态</p>
      <h2>{{ selectedSummary?.originalFilename ?? '尚未选择文件' }}</h2>
      <p>{{ message }}</p>
    </div>
    <div class="hero-actions">
      <el-button type="primary" :disabled="!fileDetail || saving" @click="emit('persistMappings')">
        {{ saving ? '保存中...' : '保存当前工作表配置' }}
      </el-button>
      <el-button :disabled="!selectedFileId" @click="emit('openExport')">
        导出当前工作表 JSON
      </el-button>
    </div>
  </el-card>
</template>
