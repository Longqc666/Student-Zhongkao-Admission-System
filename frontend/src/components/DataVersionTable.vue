<script setup lang="ts">
import { computed } from 'vue'
import type { Dataset } from '../types/api'

const props = defineProps<{
  datasets: readonly Dataset[]
  loading?: boolean
  error?: string
}>()

const sorted = computed(() =>
  [...props.datasets].sort((a, b) => (b.createdAt ?? '').localeCompare(a.createdAt ?? '')),
)

function formatTime(value: string): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} `
    + `${pad(date.getHours())}:${pad(date.getMinutes())}`
}
</script>

<template>
  <section class="card" aria-labelledby="dataset-title">
    <h2 id="dataset-title">数据版本</h2>

    <p v-if="loading" class="muted" role="status">正在读取数据版本…</p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="!sorted.length && !loading && !error" class="muted">
      暂无数据版本。正式导入后将在此显示。
    </p>

    <div v-if="sorted.length" class="table-container">
      <table>
        <caption class="visually-hidden">已导入的数据版本，按导入时间倒序</caption>
        <thead>
          <tr>
            <th scope="col">版本</th>
            <th scope="col">来源</th>
            <th scope="col">考生</th>
            <th scope="col">高中</th>
            <th scope="col">计划</th>
            <th scope="col">导入时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="dataset in sorted" :key="dataset.dataVersion">
            <td><code class="version">{{ dataset.dataVersion }}</code></td>
            <td>{{ dataset.source }}</td>
            <td>{{ dataset.studentCount }}</td>
            <td>{{ dataset.highSchoolCount }}</td>
            <td>{{ dataset.planCount }}</td>
            <td>{{ formatTime(dataset.createdAt) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
h2 {
  margin: 0 0 14px;
  font-size: 18px;
}

.table-container {
  overflow: auto;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

th,
td {
  padding: 8px 6px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
}

th {
  white-space: nowrap;
}

.version {
  overflow-wrap: anywhere;
}

.error {
  color: #991b1b;
}

.muted {
  color: #475569;
}

.visually-hidden {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0 0 0 0);
  white-space: nowrap;
}
</style>
