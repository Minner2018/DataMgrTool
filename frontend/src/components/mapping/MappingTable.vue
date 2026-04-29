<script setup lang="ts">
import type { ColumnMapping, FieldType, JsonOutputMode } from '../../types'

defineProps<{
  arrayElementTypeOptions: FieldType[]
  columns: string[]
  fieldTypeOptions: FieldType[]
  mappings: ColumnMapping[]
  objectKeySourceColumn?: string
  outputMode: JsonOutputMode
}>()

const emit = defineEmits<{
  updateObjectKeySourceColumn: [value: string]
  updateMapping: [index: number, patch: Partial<ColumnMapping>]
  updateOutputMode: [value: JsonOutputMode]
}>()

function updateEnabled(index: number, value: ColumnMapping['enabled']) {
  emit('updateMapping', index, { enabled: value })
}

function updateCustomTypeName(index: number, value: ColumnMapping['customTypeName']) {
  emit('updateMapping', index, { customTypeName: value })
}

function updateTargetField(index: number, value: ColumnMapping['targetField']) {
  emit('updateMapping', index, { targetField: value })
}

function updateTargetType(index: number, value: ColumnMapping['targetType']) {
  emit('updateMapping', index, { targetType: value })
}

function updateStripNewlines(index: number, value: ColumnMapping['stripNewlines']) {
  emit('updateMapping', index, { stripNewlines: value })
}

function updateArrayElementType(index: number, value: ColumnMapping['arrayElementType']) {
  emit('updateMapping', index, { arrayElementType: value })
}

function updateArraySeparator(index: number, value: ColumnMapping['arraySeparator']) {
  emit('updateMapping', index, { arraySeparator: value })
}

function updateArrayElementParseExample(index: number, value: ColumnMapping['arrayElementParseExample']) {
  emit('updateMapping', index, { arrayElementParseExample: value })
}

function updateParseExample(index: number, value: ColumnMapping['parseExample']) {
  emit('updateMapping', index, { parseExample: value })
}

function updateOutputMode(value: JsonOutputMode) {
  emit('updateOutputMode', value)
}

function updateObjectKeySourceColumn(value: string | undefined) {
  emit('updateObjectKeySourceColumn', value ?? '')
}
</script>

<template>
  <el-card class="panel panel-wide" shadow="never">
    <div class="card-header">
      <h3>列映射配置</h3>
      <span>{{ mappings.length }} 列</span>
    </div>
    <div class="mapping-config-bar">
      <div class="mapping-config-item">
        <label>输出模式</label>
        <el-select :model-value="outputMode" @update:model-value="updateOutputMode">
          <el-option label="数组：每行一个元素" value="ARRAY" />
          <el-option label="对象：多行作为多个属性" value="OBJECT" />
        </el-select>
      </div>
      <div v-if="outputMode === 'OBJECT'" class="mapping-config-item">
        <label>Key 列</label>
        <!-- 对象模式下，这里决定每一行最终挂到外层对象的哪个 key 上。 -->
        <el-select
          :model-value="objectKeySourceColumn ?? ''"
          clearable
          placeholder="选择作为对象 key 的列"
          @update:model-value="updateObjectKeySourceColumn"
        >
          <el-option v-for="column in columns" :key="column" :label="column" :value="column" />
        </el-select>
        <span class="path-cell-hint">启用状态决定这列是否同时保留在 value 中。</span>
      </div>
    </div>
    <el-table :data="mappings" border class="mapping-grid">
      <el-table-column label="启用" width="88" fixed="left">
        <template #default="{ $index, row }">
          <div class="check-cell">
            <el-checkbox
              :model-value="row.enabled"
              @update:model-value="updateEnabled($index, $event)"
            />
          </div>
        </template>
      </el-table-column>

      <el-table-column label="Excel 列" prop="sourceColumn" min-width="180" fixed="left">
        <template #default="{ row }">
          <span class="source-name">{{ row.sourceColumn }}</span>
        </template>
      </el-table-column>

      <el-table-column min-width="260">
        <template #header>
          <div class="column-header-with-hint">
            <span>对象层级</span>
            <!-- 这里配置的是目标对象路径，不是字段名本身。 -->
            <span class="column-header-hint">留空为根层，`aa.bb` 表示挂在 `aa` 下的 `bb`。</span>
          </div>
        </template>
        <template #default="{ $index, row }">
          <el-input
            :model-value="row.customTypeName"
            clearable
            placeholder="根层 / aa.bb"
            @update:model-value="updateCustomTypeName($index, $event)"
          />
        </template>
      </el-table-column>

      <el-table-column label="JSON 字段" min-width="180">
        <template #default="{ $index, row }">
          <el-input
            :model-value="row.targetField"
            @update:model-value="updateTargetField($index, $event)"
          />
        </template>
      </el-table-column>

      <el-table-column label="字段类型" min-width="160">
        <template #default="{ $index, row }">
          <el-select
            :model-value="row.targetType"
            @update:model-value="updateTargetType($index, $event)"
          >
            <el-option v-for="type in fieldTypeOptions" :key="type" :label="type" :value="type" />
          </el-select>
        </template>
      </el-table-column>

      <el-table-column label="删换行" width="100">
        <template #default="{ $index, row }">
          <div class="check-cell">
            <el-checkbox
              :model-value="row.stripNewlines"
              @update:model-value="updateStripNewlines($index, $event)"
            />
          </div>
        </template>
      </el-table-column>

      <el-table-column label="元素字段类型" min-width="180">
        <template #default="{ $index, row }">
          <!-- 只有 ARRAY 才需要继续指定数组元素本身是什么类型。 -->
          <el-select
            v-if="row.targetType === 'ARRAY'"
            :model-value="row.arrayElementType"
            placeholder="未指定"
            @update:model-value="updateArrayElementType($index, $event)"
          >
            <el-option label="未指定" value="" />
            <el-option v-for="type in arrayElementTypeOptions" :key="type" :label="type" :value="type" />
          </el-select>
          <span v-else class="empty-copy">-</span>
        </template>
      </el-table-column>

      <el-table-column label="数组分隔符" min-width="160">
        <template #default="{ $index, row }">
          <el-input
            v-if="row.targetType === 'ARRAY'"
            :model-value="row.arraySeparator"
            placeholder="数组分隔符 ,"
            @update:model-value="updateArraySeparator($index, $event)"
          />
          <span v-else class="empty-copy">-</span>
        </template>
      </el-table-column>

      <el-table-column label="元素解析范例" min-width="200">
        <template #default="{ $index, row }">
          <!-- ARRAY<KEY_VALUE> 这种组合才需要额外告诉系统如何拆每个元素。 -->
          <el-input
            v-if="row.targetType === 'ARRAY' && row.arrayElementType === 'KEY_VALUE'"
            :model-value="row.arrayElementParseExample"
            placeholder="元素解析范例 key=value"
            @update:model-value="updateArrayElementParseExample($index, $event)"
          />
          <span v-else class="empty-copy">-</span>
        </template>
      </el-table-column>

      <el-table-column label="解析范例" min-width="180">
        <template #default="{ $index, row }">
          <!-- KEY_VALUE 类型直接作用在单元格值本身，因此单独保留一个解析提示。 -->
          <el-input
            v-if="row.targetType === 'KEY_VALUE'"
            :model-value="row.parseExample"
            placeholder="key=value"
            @update:model-value="updateParseExample($index, $event)"
          />
          <span v-else class="empty-copy">-</span>
        </template>
      </el-table-column>
    </el-table>
  </el-card>
</template>
