<script setup lang="ts">
import type { SheetSummary } from '../../types'

defineProps<{
  activeSheetName: string
  availableSheets: SheetSummary[]
}>()

const emit = defineEmits<{
  switchSheet: [sheetName: string]
}>()
</script>

<template>
  <article>
    <div class="card-header">
      <h3>工作表切换</h3>
      <span>{{ availableSheets.length }} 个</span>
    </div>
    <div class="sheet-switcher">
      <el-button
        v-for="sheet in availableSheets"
        :key="sheet.sheetName"
        class="chip-button"
        :type="sheet.sheetName === activeSheetName ? 'primary' : 'default'"
        plain
        @click="emit('switchSheet', sheet.sheetName)"
      >
        {{ sheet.sheetName }} / {{ sheet.totalRows }} 行
      </el-button>
    </div>
  </article>
</template>
