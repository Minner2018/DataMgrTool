<script setup lang="ts">
import type { UploadFile } from 'element-plus'
import type { ExcelFileSummary } from '../../types'

defineProps<{
  files: ExcelFileSummary[]
  loading: boolean
  selectedFileId: string
}>()

const emit = defineEmits<{
  selectFile: [fileId: string]
  removeFile: [fileId: string]
  removeAllFiles: []
  upload: [file: File]
}>()

function handleFileChange(file: UploadFile) {
  if (file.raw) {
    emit('upload', file.raw)
  }
}
</script>

<template>
  <aside class="sidebar">
    <el-card class="brand-card" shadow="never">
      <p class="eyebrow">DataMgrTool</p>
      <h1>Excel 转 JSON 管理台</h1>
      <p class="brand-copy">
        支持多工作表切换、自定义类型模板，以及单列 key=value 解析。
      </p>
    </el-card>

    <el-card class="upload-card" shadow="never">
      <span>上传新的 Excel</span>
      <el-upload
        :auto-upload="false"
        :show-file-list="false"
        accept=".xls,.xlsx"
        @change="handleFileChange"
      >
        <el-button type="primary" plain>选择 Excel 文件</el-button>
      </el-upload>
    </el-card>

    <el-card class="file-list-card" shadow="never">
      <div class="card-header">
        <h2>文件列表</h2>
        <span>{{ files.length }}</span>
      </div>
      <el-button class="text-button danger" text :disabled="loading" @click="emit('removeAllFiles')">
        清除所有数据
      </el-button>
      <div
        v-for="item in files"
        :key="item.id"
        class="file-item"
        :class="{ active: item.id === selectedFileId }"
      >
        <button class="file-item-main" type="button" @click="emit('selectFile', item.id)">
          <strong>{{ item.originalFilename }}</strong>
          <span>{{ item.sheetCount }} 个工作表 / 默认 {{ item.sheetName }}</span>
        </button>
        <el-button class="text-button danger" text @click="emit('removeFile', item.id)">删除</el-button>
      </div>
      <p v-if="!files.length" class="empty-copy">还没有上传 Excel 文件。</p>
    </el-card>
  </aside>
</template>
