<script setup lang="ts">
// 4.7 统计与导出：计划数、录取数、完成率、未录取数、分数分布、最低录取分与末位考生。
// 最低分与末位考生分别计算；无人录取显示"无"（DEC-07）。
import { computed, ref, shallowRef } from 'vue'
import { runs } from '../api/runs'
import { downloadCsv, toCsv } from '../export'
import { formatRate, summarize } from '../stats'
import { useDatasets } from '../stores/datasets'
import type { AdmissionView, BalanceView, RunView } from '../types/api'

const { datasets, refreshDatasets } = useDatasets()
const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const g1 = ref(720)
const delta = ref(40)
const l = ref(600)
const loading = ref(false)
const error = ref('')
// 大数据量用 shallowRef，避免为成千上万条记录建立深层响应式代理。
const admissions = shallowRef<AdmissionView[]>([])
const balances = shallowRef<BalanceView[]>([])
const run = ref<RunView | null>(null)
const loadedCode = ref('')
const loaded = ref(false)
const totalStudents = ref<number | null>(null)

const canExport = computed(() => summary.value !== null
  && loadedCode.value !== ''
  && runCode.value.trim() === loadedCode.value)

const paramError = computed(() => {
  if (!Number.isFinite(delta.value) || delta.value <= 0) return '梯度间隔必须大于 0，请检查运行参数。'
  if (!Number.isFinite(g1.value) || !Number.isFinite(l.value) || g1.value < l.value) {
    return '第一梯度线必须不低于最低控制线。'
  }
  return ''
})

const summary = computed(() => (paramError.value ? null : summarize(
  admissions.value, balances.value, g1.value, delta.value, l.value, totalStudents.value,
)))

function exportPlans() {
  const current = summary.value
  if (!current) return
  const header = ['计划', '学校', '批次', '有效名额', '录取数', '最低录取分', '末位考生', '末位考生分数', '末位志愿序号', '末位考生同分序号']
  const rows = current.plans.map((plan) => [
    plan.planCode,
    plan.schoolName,
    plan.batch,
    plan.quota,
    plan.admittedCount,
    plan.minScore ?? '无',
    plan.lastStudent?.studentCode ?? '无',
    plan.lastStudent?.score ?? '无',
    plan.lastStudent?.seq ?? '无',
    plan.lastStudent?.tieNo ?? '无',
  ])
  downloadCsv(`计划统计-${loadedCode.value}.csv`, toCsv(header, rows))
}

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
    const [admissionResult, balanceResult, runResult] = await Promise.all([
      runs.admissions(code),
      runs.balances(code),
      runs.get(code),
    ])
    // 未录取人数只需要考生总数，用数据版本里的计数，避免为拿一个数字下载 15 万条考生记录。
    let dataset = datasets.value.find((item) => item.dataVersion === runResult.dataVersion)
    if (!dataset) {
      await refreshDatasets()
      dataset = datasets.value.find((item) => item.dataVersion === runResult.dataVersion)
    }
    totalStudents.value = dataset?.studentCount ?? null
    admissions.value = admissionResult
    balances.value = balanceResult
    run.value = runResult
    // 参数以运行记录为准，避免页面默认值与实际运行不一致
    g1.value = runResult.g1
    delta.value = runResult.delta
    l.value = runResult.l
    loaded.value = true
    loadedCode.value = code
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    admissions.value = []
    balances.value = []
    run.value = null
    totalStudents.value = null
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
    <p v-if="paramError" class="error" role="alert">{{ paramError }}</p>

    <p v-if="run" class="muted">
      运行 {{ run.runCode }} · 状态 {{ run.status }} · 数据版本 {{ run.dataVersion }} ·
      参数 G₁={{ run.g1 }}、Δ={{ run.delta }}、L={{ run.l }}（已按运行记录填入，可临时调整）
    </p>

    <template v-if="loaded && summary">
      <dl class="cards">
        <div><dt>计划数</dt><dd>{{ summary.planCount }}</dd></div>
        <div><dt>有效名额</dt><dd>{{ summary.totalQuota }}</dd></div>
        <div><dt>录取人数</dt><dd>{{ summary.admittedCount }}</dd></div>
        <div><dt>剩余名额</dt><dd>{{ summary.remainingQuota }}</dd></div>
        <div><dt>未录取人数</dt><dd>{{ summary.unadmittedCount ?? '不适用' }}</dd></div>
        <div><dt>完成率</dt><dd>{{ formatRate(summary.completionRate) }}</dd></div>
      </dl>

      <h3>分数分布</h3>
      <ul class="bands">
        <li v-for="band in summary.distribution" :key="band.label">
          <span>{{ band.label }}</span><strong>{{ band.count }}</strong>
        </li>
      </ul>

      <h3>学校总体统计</h3>
      <p class="muted">按学校汇总所有批次、所有计划：有效名额与录取人数为计划级合计；计划级、分批的明细见下一张表。</p>
      <div class="table-container">
        <table>
          <caption class="visually-hidden">各学校总体统计</caption>
          <thead>
            <tr>
              <th scope="col">学校</th>
              <th scope="col">计划数</th>
              <th scope="col">涉及批次</th>
              <th scope="col">有效名额</th>
              <th scope="col">录取人数</th>
              <th scope="col">完成率</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="school in summary.schools" :key="school.schoolCode">
              <td>{{ school.schoolName }}（{{ school.schoolCode }}）</td>
              <td>{{ school.planCount }}</td>
              <td>{{ school.batches.map((batch) => `第 ${batch} 批`).join('、') }}</td>
              <td>{{ school.quota }}</td>
              <td>{{ school.admittedCount }}</td>
              <td>{{ formatRate(school.completionRate) }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <h3>各计划最低录取分与末位考生</h3>
      <p class="muted">两者分别计算：最低分取已录考生最小总分，末位考生取录取顺序最后一位，不能互相顶替。</p>
      <button type="button" class="export" :disabled="!canExport" @click="exportPlans">导出计划统计 CSV</button>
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
              <th scope="col">末位考生同分序号</th>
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
              <td>{{ plan.lastStudent ? plan.lastStudent.tieNo : '无' }}</td>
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
.export { margin: 4px 0 10px; padding: 6px 12px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; font: inherit; cursor: pointer; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
