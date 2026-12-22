<script setup lang="ts">
// 4.7 统计与导出：计划数、录取数、完成率、未录取数、分数分布、最低录取分与末位考生。
// 最低分与末位考生分别计算；无人录取显示"无"（DEC-07）。
import { computed, ref, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import { runs } from '../api/runs'
import { downloadCsv, toCsv } from '../export'
import { formatRate, summarizeStatistics } from '../stats'
import type { RunStatistics } from '../stats'
import type { RunView } from '../types/api'

const route = useRoute()
const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const g1 = ref(720)
const delta = ref(40)
const l = ref(600)
const loading = ref(false)
const error = ref('')
const statistics = shallowRef<RunStatistics | null>(null)
const run = ref<RunView | null>(null)
const loadedCode = ref('')
const planFilter = ref('')
const planPage = ref(1)
const planPageSize = 50

const canExport = computed(() => summary.value !== null
  && loadedCode.value !== ''
  && runCode.value.trim() === loadedCode.value)

const paramError = computed(() => {
  if (!Number.isInteger(delta.value) || delta.value <= 0) return '梯度间隔必须为正整数。'
  if (!Number.isInteger(g1.value) || !Number.isInteger(l.value) || l.value < 0
    || g1.value < l.value || (run.value && g1.value > run.value.maxScore)) {
    return '梯度线和最低控制线须为整数，并满足 0 ≤ 最低控制线 ≤ 第一梯度线 ≤ 分数上限。'
  }
  return ''
})

const summary = computed(() => {
  if (paramError.value || !statistics.value) return null
  return summarizeStatistics(statistics.value, g1.value, delta.value, l.value)
})
const maxBandCount = computed(() => Math.max(1, ...(summary.value?.distribution ?? []).map((band) => band.count)))
const filteredPlans = computed(() => {
  const key = planFilter.value.trim().toLowerCase()
  return (summary.value?.plans ?? []).filter((plan) =>
    [plan.planCode, plan.schoolCode, plan.schoolName].some((value) => value.toLowerCase().includes(key)),
  )
})
const planPageCount = computed(() => Math.max(1, Math.ceil(filteredPlans.value.length / planPageSize)))
const pagePlans = computed(() => filteredPlans.value.slice(
  (planPage.value - 1) * planPageSize, planPage.value * planPageSize,
))
watch(planFilter, () => { planPage.value = 1 })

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

let loadRequest = 0

async function load(fromRoute?: string) {
  if (loading.value && !fromRoute) return
  const code = fromRoute ?? runCode.value.trim()
  if (!code) {
    error.value = '请先填写运行编号。'
    return
  }
  const requestId = ++loadRequest
  loading.value = true
  error.value = ''
  statistics.value = null
  run.value = null
  try {
    const [statisticsResult, runResult] = await Promise.all([
      runs.statistics(code),
      runs.get(code),
    ])
    if (requestId !== loadRequest) return
    statistics.value = statisticsResult
    run.value = runResult
    // 参数以运行记录为准，避免页面默认值与实际运行不一致
    g1.value = runResult.g1
    delta.value = runResult.delta
    l.value = runResult.l
    planPage.value = 1
    planFilter.value = ''
    loadedCode.value = code
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    if (requestId === loadRequest) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (requestId === loadRequest) loading.value = false
  }
}
watch(() => route.name === 'stats' ? route.query.run : null, (code) => {
  if (typeof code !== 'string' || !code) return
  runCode.value = code
  void load(code)
}, { immediate: true })
</script>

<template>
  <section class="card">
    <h2>统计与导出</h2>

    <div class="toolbar">
      <label for="stats-run">运行编号</label>
      <input id="stats-run" v-model="runCode" placeholder="例如 5" @keyup.enter="load()">
      <label for="stats-g1">第一梯度</label>
      <input id="stats-g1" v-model.number="g1" type="number" class="narrow">
      <label for="stats-delta">间隔</label>
      <input id="stats-delta" v-model.number="delta" type="number" class="narrow">
      <label for="stats-l">最低控制线</label>
      <input id="stats-l" v-model.number="l" type="number" class="narrow">
      <button type="button" :disabled="loading" @click="load()">
        {{ loading ? '正在统计…' : '加载统计' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="paramError" class="error" role="alert">{{ paramError }}</p>

    <p v-if="run" class="muted">
      运行 {{ run.runCode }} · 状态 {{ run.status }} · 数据版本 {{ run.dataVersion }} ·
      参数 G₁={{ run.g1 }}、Δ={{ run.delta }}、L={{ run.l }}（已按运行记录填入，可临时调整）
    </p>

    <template v-if="summary">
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
          <span>{{ band.label }}</span>
          <span class="band-track" aria-hidden="true">
            <span class="band-fill" :style="{ width: `${band.count / maxBandCount * 100}%` }"></span>
          </span>
          <strong>{{ band.count.toLocaleString('zh-CN') }}</strong>
        </li>
      </ul>

      <h3>学校总体统计</h3>
      <p class="muted">按学校汇总所有批次、所有计划：有效名额与录取人数为计划级合计；计划级、分批的明细见下一张表。</p>
      <div class="table-container" tabindex="0" role="region" aria-label="学校总体统计">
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
      <p class="muted">最低分取已录考生的最小总分。末位考生按实际投档顺序确定。</p>
      <div class="toolbar filter-bar">
        <label for="stats-plan-filter">筛选计划</label>
        <input id="stats-plan-filter" v-model="planFilter" type="search" placeholder="学校名称、编号或计划编号">
        <button type="button" class="button-secondary" :disabled="!canExport" @click="exportPlans">导出全部计划 CSV</button>
      </div>
      <p v-if="!pagePlans.length" class="empty-state">没有符合条件的计划。</p>
      <div v-else class="table-container" tabindex="0" role="region" aria-label="各计划录取统计">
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
            <tr v-for="plan in pagePlans" :key="plan.planCode">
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
      <nav v-if="pagePlans.length" class="table-pager" aria-label="计划统计分页">
        <button type="button" class="button-secondary" :disabled="planPage === 1" @click="planPage--">上一页</button>
        <span>第 {{ planPage }} / {{ planPageCount }} 页 · {{ filteredPlans.length.toLocaleString('zh-CN') }} 条计划</span>
        <button type="button" class="button-secondary" :disabled="planPage === planPageCount" @click="planPage++">下一页</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.toolbar input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; min-width: 200px; }
.toolbar input.narrow { min-width: 80px; width: 90px; }
.cards { display: flex; flex-wrap: wrap; gap: 12px; margin: 0; }
.cards div { flex: 1 1 140px; padding: 12px 14px; border: 1px solid #e2e8f0; border-radius: 8px; background: #f8fafc; }
.cards dt { color: #475569; font-size: 13px; }
.cards dd { margin: 6px 0 0; font-size: 20px; font-weight: 600; }
.bands { display: grid; gap: 9px; margin: 0; padding: 14px; list-style: none; border: 1px solid var(--border); border-radius: 9px; }
.bands li { display: grid; grid-template-columns: minmax(7rem, 10rem) 1fr auto; align-items: center; gap: 8px; font-size: 14px; }
.band-track { overflow: hidden; height: 9px; border-radius: 999px; background: #eaf0f9; }
.band-fill { display: block; height: 100%; border-radius: inherit; background: #4377cf; }
.bands strong { min-width: 4rem; text-align: right; font-variant-numeric: tabular-nums; }
.table-container { overflow: auto; margin-top: 8px; }
.error { color: #991b1b; }
.muted { color: #475569; margin: 0 0 8px; }
</style>
