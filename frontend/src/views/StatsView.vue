<script setup lang="ts">
// 4.7 统计与导出：计划数、录取数、完成率、未录取数、分数分布、最低录取分与末位考生。
// 最低分与末位考生分别计算；无人录取显示"无"（DEC-07）。
import { computed, ref } from 'vue'
import { runs } from '../api/runs'
import { formatRate, summarize } from '../stats'
import type { AdmissionView, BalanceView } from '../types/api'

const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const g1 = ref(720)
const delta = ref(40)
const l = ref(600)
const loading = ref(false)
const error = ref('')
const admissions = ref<AdmissionView[]>([])
const balances = ref<BalanceView[]>([])
const loaded = ref(false)

const summary = computed(() => summarize(admissions.value, balances.value, g1.value, delta.value, l.value))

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
    const [admissionResult, balanceResult] = await Promise.all([runs.admissions(code), runs.balances(code)])
    admissions.value = admissionResult
    balances.value = balanceResult
    loaded.value = true
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    admissions.value = []
    balances.value = []
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="card">
    <h2>统计与导出</h2>

    <div class="toolbar">
      <label for="stats-run">运行编号</label>
      <input id="stats-run" v-model="runCode" placeholder="例如 RUN-20261213-001" @keyup.enter="load">
      <label for="stats-g1">第一梯度</label>
      <input id="stats-g1" v-model.number="g1" type="number" class="narrow">
      <label for="stats-delta">间隔</label>
      <input id="stats-delta" v-model.number="delta" type="number" class="narrow">
      <label for="stats-l">最低控制线</label>
      <input id="stats-l" v-model.number="l" type="number" class="narrow">
      <button type="button" :disabled="loading" @click="load">
        {{ loading ? '正在统计…' : '加载统计' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <template v-if="loaded">
      <dl class="cards">
        <div><dt>计划数</dt><dd>{{ summary.planCount }}</dd></div>
        <div><dt>有效名额</dt><dd>{{ summary.totalQuota }}</dd></div>
        <div><dt>录取人数</dt><dd>{{ summary.admittedCount }}</dd></div>
        <div><dt>未录取（名额）</dt><dd>{{ summary.unadmittedCount }}</dd></div>
        <div><dt>完成率</dt><dd>{{ formatRate(summary.completionRate) }}</dd></div>
      </dl>

      <h3>分数分布</h3>
      <ul class="bands">
        <li v-for="band in summary.distribution" :key="band.label">
          <span>{{ band.label }}</span><strong>{{ band.count }}</strong>
        </li>
      </ul>

      <h3>各计划最低录取分与末位考生</h3>
      <p class="muted">两者分别计算：最低分取已录考生最小总分，末位考生取录取顺序最后一位，不能互相顶替。</p>
      <div class="table-container">
        <table>
          <caption class="visually-hidden">各计划录取统计</caption>
          <thead>
            <tr>
              <th scope="col">计划</th>
              <th scope="col">学校</th>
              <th scope="col">批次</th>
              <th scope="col">有效名额</th>
              <th scope="col">录取</th>
              <th scope="col">最低录取分</th>
              <th scope="col">末位考生</th>
              <th scope="col">末位志愿序号</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="plan in summary.plans" :key="plan.planCode">
              <td><code>{{ plan.planCode }}</code></td>
              <td>{{ plan.schoolName }}</td>
              <td>第 {{ plan.batch }} 批</td>
              <td>{{ plan.quota }}</td>
              <td>{{ plan.admittedCount }}</td>
              <td>{{ plan.minScore ?? '无' }}</td>
              <td>{{ plan.lastStudent ? `${plan.lastStudent.studentCode}（${plan.lastStudent.score}）` : '无' }}</td>
              <td>{{ plan.lastStudent ? plan.lastStudent.seq : '无' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </template>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 14px; font-size: 18px; }
h3 { margin: 20px 0 8px; font-size: 16px; }
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 14px; }
.toolbar input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; min-width: 200px; }
.toolbar input.narrow { min-width: 80px; width: 90px; }
.cards { display: flex; flex-wrap: wrap; gap: 12px; margin: 0; }
.cards div { flex: 1 1 140px; padding: 12px 14px; border: 1px solid #e2e8f0; border-radius: 8px; background: #f8fafc; }
.cards dt { color: #475569; font-size: 13px; }
.cards dd { margin: 6px 0 0; font-size: 20px; font-weight: 600; }
.bands { margin: 0; padding-left: 20px; color: #334155; line-height: 1.9; }
.bands li { display: flex; gap: 12px; }
.table-container { overflow: auto; margin-top: 8px; }
table { width: 100%; border-collapse: collapse; font-size: 14px; }
th, td { padding: 8px; border-bottom: 1px solid #e2e8f0; text-align: left; white-space: nowrap; }
.error { color: #991b1b; }
.muted { color: #475569; margin: 0 0 8px; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
