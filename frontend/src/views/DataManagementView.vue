<script setup lang="ts">
import { onMounted } from 'vue'
import CsvImportPanel from '../CsvImportPanel.vue'
import DataVersionTable from '../components/DataVersionTable.vue'
import { useDatasets } from '../stores/datasets'

const { datasets, loading, error, refreshDatasets } = useDatasets()

onMounted(refreshDatasets)
</script>

<template>
  <div class="view">
    <CsvImportPanel @imported="refreshDatasets" />
    <DataVersionTable :datasets="datasets" :loading="loading" :error="error" />
  </div>
</template>

<style scoped>
.view {
  display: grid;
  gap: 16px;
}
</style>
