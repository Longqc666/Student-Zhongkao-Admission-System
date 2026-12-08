<script setup lang="ts">
import { onMounted, ref } from 'vue'

interface Health {
  status: string
  service: string
  version: string
}

interface Dataset {
  dataVersion: number
  versionNo: number
  source: string
  studentCount: number
  highSchoolCount: number
  planCount: number
  createdAt: string
}

const health = ref<Health | null>(null)
const datasets = ref<Dataset[]>([])
const message = ref('正在检查后端…')

async function refresh() {
  message.value = '正在检查后端…'
  try {
    const healthResponse = await fetch('/api/v1/health')
    health.value = await healthResponse.json()
    const dataResponse = await fetch('/api/v1/datasets')
    datasets.value = await dataResponse.json()
    message.value = '后端已连接'
  } catch (error) {
    health.value = null
    message.value = `后端未连接：${error instanceof Error ? error.message : String(error)}`
  }
}

onMounted(refresh)
</script>

<template>
  <main class="page">
    <header class="hero">
      <div>
        <p class="eyebrow">软件系统开发实践 · 第 3 周</p>
        <h1>简化广州中考公办高中录取模拟系统</h1>
        <p class="subtitle">
          当前版本提供“导入 → 第一/二批投档 → 结转 → 对账”的最小竖切，第三、四批与完整页面按计划在第 4—5 周实现。
        </p>
      </div>
      <button @click="refresh">刷新状态</button>
    </header>

    <section class="grid">
      <article class="card">
        <h2>后端状态</h2>
        <p class="status" :class="{ ok: health, bad: !health }">{{ message }}</p>
        <pre v-if="health">{{ JSON.stringify(health, null, 2) }}</pre>
      </article>

      <article class="card">
        <h2>数据版本</h2>
        <p v-if="datasets.length === 0" class="muted">暂无数据。先用 S1 JSON 调用导入接口。</p>
        <table v-else>
          <thead>
            <tr><th>版本</th><th>来源</th><th>考生</th><th>高中</th><th>计划</th></tr>
          </thead>
          <tbody>
            <tr v-for="dataset in datasets" :key="dataset.dataVersion">
              <td>{{ dataset.versionNo }}</td>
              <td>{{ dataset.source }}</td>
              <td>{{ dataset.studentCount }}</td>
              <td>{{ dataset.highSchoolCount }}</td>
              <td>{{ dataset.planCount }}</td>
            </tr>
          </tbody>
        </table>
      </article>

      <article class="card wide">
        <h2>接口速查</h2>
        <ul>
          <li><code>POST /api/v1/imports/validate</code> 导入 dry-run</li>
          <li><code>POST /api/v1/imports</code> 全量导入</li>
          <li><code>POST /api/v1/runs</code> 创建运行</li>
          <li><code>POST /api/v1/runs/{runCode}/execute</code> 执行 <code>{"batch":"all"}</code></li>
          <li><code>GET /api/v1/runs/{runCode}/balances</code> 余额</li>
          <li><code>GET /api/v1/runs/{runCode}/transfers</code> 结转流水</li>
          <li><code>GET /api/v1/runs/{runCode}/reconcile</code> 对账</li>
        </ul>
      </article>
    </section>
  </main>
</template>

<style scoped>
.page {
  max-width: 1120px;
  margin: 0 auto;
  padding: 40px 24px 64px;
}

.hero {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  align-items: flex-start;
  margin-bottom: 28px;
}

.eyebrow {
  margin: 0 0 8px;
  color: #2563eb;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

h1 {
  margin: 0;
  font-size: 32px;
  line-height: 1.25;
}

.subtitle {
  margin: 12px 0 0;
  color: #475569;
  max-width: 760px;
}

.grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.wide {
  grid-column: 1 / -1;
}

h2 {
  margin: 0 0 14px;
  font-size: 18px;
}

.status {
  font-weight: 700;
}

.status.ok {
  color: #15803d;
}

.status.bad {
  color: #b91c1c;
}

.muted {
  color: #64748b;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

th,
td {
  text-align: left;
  padding: 8px 6px;
  border-bottom: 1px solid #e5e7eb;
}

ul {
  margin: 0;
  padding-left: 20px;
  line-height: 1.9;
}

code {
  background: #eef2ff;
  color: #3730a3;
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 13px;
}

@media (max-width: 760px) {
  .hero {
    flex-direction: column;
  }

  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
