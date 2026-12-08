<script setup lang="ts">
import { onMounted, ref } from 'vue'
import CsvImportPanel from './CsvImportPanel.vue'

interface Health {
  status: string
  service: string
  version: string
}

interface Dataset {
  dataVersion: string
  source: string
  studentCount: number
  highSchoolCount: number
  planCount: number
  createdAt: string
}

const health = ref<Health | null>(null)
const datasets = ref<Dataset[]>([])
const healthMessage = ref('正在检查后端…')
const loadingDatasets = ref(false)
const datasetError = ref('')
let datasetFetch = 0

async function refreshDatasets() {
  const fetchId = ++datasetFetch
  loadingDatasets.value = true
  datasetError.value = ''
  try {
    const response = await fetch('/api/v1/datasets')
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const result: Dataset[] = await response.json()
    if (!Array.isArray(result)) throw new Error('返回的数据版本格式异常')
    if (fetchId === datasetFetch) datasets.value = result
  } catch (error) {
    if (fetchId !== datasetFetch) return
    const detail = error instanceof Error ? error.message : String(error)
    datasetError.value = `数据版本刷新失败。 ${detail}`
  } finally {
    if (fetchId === datasetFetch) loadingDatasets.value = false
  }
}

async function checkHealth() {
  healthMessage.value = '正在检查后端…'
  try {
    const response = await fetch('/api/v1/health')
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    health.value = await response.json() as Health
    healthMessage.value = health.value.status === 'UP' ? '后端已连接' : `后端状态 ${health.value.status}`
  } catch (error) {
    health.value = null
    healthMessage.value = `后端未连接。 ${error instanceof Error ? error.message : String(error)}`
  }
}

function refresh() {
  return Promise.all([checkHealth(), refreshDatasets()])
}

onMounted(refresh)
</script>

<template>
  <main class="page">
    <header class="hero">
      <div>
        <h1>简化广州中考公办高中录取模拟系统</h1>
        <p class="status" :class="{ ok: health?.status === 'UP' }" role="status">
          {{ healthMessage }}<template v-if="health?.version"> · {{ health.version }}</template>
        </p>
      </div>
      <button type="button" :disabled="loadingDatasets" @click="refresh">刷新状态</button>
    </header>

    <CsvImportPanel @imported="refreshDatasets" />

    <section class="card" aria-labelledby="dataset-title">
      <h2 id="dataset-title">数据版本</h2>
      <p v-if="loadingDatasets" class="muted" role="status">正在读取数据版本…</p>
      <p v-if="datasetError" class="error" role="alert">{{ datasetError }}</p>
      <p v-if="!datasets.length && !loadingDatasets && !datasetError" class="muted">
        暂无数据版本。正式导入后将在此显示。
      </p>
      <div v-if="datasets.length" class="table-container">
        <table>
          <thead>
            <tr><th scope="col">版本</th><th scope="col">来源</th><th scope="col">考生</th><th scope="col">高中</th><th scope="col">计划</th></tr>
          </thead>
          <tbody>
            <tr v-for="dataset in datasets" :key="dataset.dataVersion">
              <td><code class="version">{{ dataset.dataVersion }}</code></td>
              <td>{{ dataset.source }}</td>
              <td>{{ dataset.studentCount }}</td>
              <td>{{ dataset.highSchoolCount }}</td>
              <td>{{ dataset.planCount }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>

    <details class="card">
      <summary>接口速查</summary>
      <ul>
        <li><code>POST /api/v1/imports/validate</code> 只校验</li>
        <li><code>POST /api/v1/imports</code> 正式导入</li>
        <li><code>POST /api/v1/runs</code> 创建运行</li>
        <li><code>POST /api/v1/runs/{runCode}/execute</code> 执行 <code>{"batch":"all"}</code></li>
        <li><code>GET /api/v1/runs/{runCode}/balances</code> 余额</li>
        <li><code>GET /api/v1/runs/{runCode}/transfers</code> 结转流水</li>
        <li><code>GET /api/v1/runs/{runCode}/reconcile</code> 对账</li>
      </ul>
    </details>
  </main>
</template>

<style scoped>
.page {
  max-width: 1040px;
  margin: 0 auto;
  padding: 36px 24px 64px;
  display: grid;
  gap: 16px;
}

.hero {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding-bottom: 4px;
}

h1 {
  margin: 0;
  font-size: clamp(22px, 3vw, 32px);
  line-height: 1.25;
}

h2 {
  margin: 0 0 14px;
  font-size: 18px;
}

.status {
  margin: 8px 0 0;
  color: #475569;
}

.status.ok {
  color: #15803d;
}

.error {
  color: #991b1b;
}

.muted {
  color: #475569;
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

summary {
  cursor: pointer;
  font-weight: 600;
}

@media (max-width: 640px) {
  .page {
    padding: 20px 14px 48px;
  }

  .hero {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
