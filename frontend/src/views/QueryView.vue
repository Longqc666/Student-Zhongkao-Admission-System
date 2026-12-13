<script setup lang="ts">
// 4.6 结果查询：按运行查录取名单，支持按考生编号/姓名、学校、计划筛选。
// 后端暂未提供按考生聚合的接口，这里先在前端对 /admissions 做筛选。
import { computed, ref } from 'vue'
import { runs } from '../api/runs'
import type { AdmissionView } from '../types/api'

const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const keyword = ref('')
const loading = ref(false)
const error = ref('')
const admissions = ref<AdmissionView[]>([])
const loaded = ref(false)

const filtered = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  if (!key) return admissions.value
  return admissions.value.filter((item) =>
    [item.studentCode, item.studentName, item.planCode, item.schoolName, item.schoolCode]
      .some((field) => field?.toLowerCase().includes(key)),
  )
})

async function load() {
  const code = runCode.value.trim()
  if (!code) {
    error.value = '请先填写运行编号。'
    return
  }
  loading.value = true
  error.value = ''
  loaded.value = false
  try {
    admissions.value = await runs.admissions(code)
    loaded.value = true
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    admissions.value = []
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="card">
    <h2>结果查询</h2>

    <div class="toolbar">
      <label for="query-run">运行编号</label>
      <input id="query-run" v-model="runCode" placeholder="例如 RUN-20261213-001" @keyup.enter="load">
      <button type="button" :disabled="loading" @click="load">
        {{ loading ? '正在读取…' : '加载录取名单' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loaded && !admissions.length" class="muted">该运行没有录取记录。</p>

    <div v-if="admissions.length" class="toolbar">
      <label for="query-keyword">筛选</label>
      <input id="query-keyword" v-model="keyword" placeholder="考生编号、姓名、学校或计划编号">
      <span class="muted">共 {{ admissions.length }} 条，筛选后 {{ filtered.length }} 条</span>
    </div>

    <div v-if="filtered.length" class="table-container">
      <table>
        <caption class="visually-hidden">录取名单，可按考生或学校筛选</caption>
        <thead>
          <tr>
            <th scope="col">考生</th>
            <th scope="col">姓名</th>
            <th scope="col">批次</th>
            <th scope="col">学校</th>
            <th scope="col">计划</th>
            <th scope="col">志愿序号</th>
            <th scope="col">总分</th>
            <th scope="col">同分序号</th>
            <th scope="col">录取顺序</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in filtered" :key="`${item.studentId}-${item.planId}`">
            <td>{{ item.studentCode }}</td>
            <td>{{ item.studentName }}</td>
            <td>第 {{ item.batch }} 批</td>
            <td>{{ item.schoolName }}</td>
            <td><code>{{ item.planCode }}</code></td>
            <td>{{ item.seq }}</td>
            <td>{{ item.score }}</td>
            <td>{{ item.tieNo }}</td>
            <td>{{ item.orderNo }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 14px; font-size: 18px; }
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 14px; }
.toolbar input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; min-width: 220px; }
.table-container { overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 14px; }
th, td { padding: 8px 8px; border-bottom: 1px solid #e2e8f0; text-align: left; white-space: nowrap; }
.error { color: #991b1b; }
.muted { color: #475569; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
