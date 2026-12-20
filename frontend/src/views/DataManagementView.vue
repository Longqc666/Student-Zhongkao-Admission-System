<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CsvImportPanel from '../CsvImportPanel.vue'
import DataVersionTable from '../components/DataVersionTable.vue'
import ManualDataPanel from '../components/ManualDataPanel.vue'
import { useDatasets } from '../stores/datasets'

const { datasets, loading, error, refreshDatasets } = useDatasets()
const mode = ref<'csv' | 'manual'>('csv')

onMounted(refreshDatasets)
</script>

<template>
  <div class="view">
    <nav class="mode" aria-label="数据准备方式">
      <button type="button" :aria-pressed="mode === 'csv'" :class="{ secondary: mode !== 'csv' }" @click="mode = 'csv'">
        CSV 导入
      </button>
      <button type="button" :aria-pressed="mode === 'manual'" :class="{ secondary: mode !== 'manual' }" @click="mode = 'manual'">
        手工录入与修改
      </button>
    </nav>
    <KeepAlive>
      <CsvImportPanel v-if="mode === 'csv'" @imported="refreshDatasets" />
      <ManualDataPanel v-else :datasets="datasets" @imported="refreshDatasets" />
    </KeepAlive>
    <DataVersionTable :datasets="datasets" :loading="loading" :error="error" />
  </div>
</template>

<style scoped>
.view {
  display: grid;
  gap: 16px;
}
.mode {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.secondary {
  background: #e0eaff;
  color: #1e3a8a;
}
</style>
