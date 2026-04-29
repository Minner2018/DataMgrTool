<script setup lang="ts">
defineProps<{
  sampleRows: Array<Record<string, string>>
  stringifyContent: (content: unknown) => string
}>()
</script>

<template>
  <el-card class="panel" shadow="never">
    <div class="card-header">
      <h3>样例数据</h3>
      <span>前 {{ sampleRows.length }} 行</span>
    </div>
    <div class="preview-list">
      <pre v-for="(row, index) in sampleRows" :key="index">{{ stringifyContent(row) }}</pre>
    </div>
  </el-card>
</template>
