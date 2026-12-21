<script setup lang="ts">
// 4.3 投档执行：选数据版本 → 创建运行 → 按批或完整执行 → 查看余额、结转与对账。
// 运行范围由 totalBatches 决定（2=前两批，4=四批完整）；批次必须按顺序执行。
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { runs } from '../api/runs'
import { useDatasets } from '../stores/datasets'
import type { BalanceView, ReconcileResponse, RunView, TransferView } from '../types/api'

const { datasets, refreshDatasets } = useDatasets()

const dataVersion = ref('')
const year = ref(2026)
const g1 = ref(720)
const delta = ref(40)
const l = ref(600)
const maxScore = ref(810)
const totalBatches = ref(2)

const run = ref<RunView | null>(null)
// 计划余额行数随学校/初中规模增长，用 shallowRef 避免深层代理开销。
const balances = shallowRef<BalanceView[]>([])
const transfers = shallowRef<TransferView[]>([])
const reconcile = ref<ReconcileResponse | null>(null)

const loadCode = ref(localStorage.getItem('zk.runCode') ?? '')
const busy = ref('')
const error = ref('')

const balanceFilter = ref('')
const balancePage = ref(1)
const elapsedSeconds = ref(0)
const balancePageSize = 50
let executionTimer: ReturnType<typeof setInterval> | undefined
const statusLabels: Record<string, string> = {
  CREATED: '待执行', RUNNING: '部分完成', COMPUTING: '投档中', SAVING: '正在保存',
  COMPLETED: '已完成', FAILED: '执行失败', RECONCILE_FAILED: '对账未通过',
}

const canCreate = computed(() => dataVersion.value !== '' && !busy.value && delta.value > 0)
const runCode = computed(() => run.value?.runCode ?? '')

const totalQuota = computed(() => balances.value.reduce(
  (sum, item) => sum + item.initialQuota + item.transferIn - item.transferOut, 0,
))
const admittedTotal = computed(() => balances.value.reduce((sum, item) => sum + item.admitted, 0))

const nextBatch = computed(() => (run.value?.currentBatch ?? 0) + 1)
const canExecute = computed(() => !!run.value && !busy.value
  && ['CREATED', 'RUNNING'].includes(run.value.status) && nextBatch.value <= run.value.totalBatches)
const elapsedTime = computed(() => {
  const minutes = Math.floor(elapsedSeconds.value / 60)
  const seconds = elapsedSeconds.value % 60
  return minutes ? `${minutes} 分 ${seconds} 秒` : `${seconds} 秒`
})
const filteredBalances = computed(() => {
  const key = balanceFilter.value.trim().toLowerCase()
  return balances.value.filter((item) => [item.planCode, item.schoolCode, item.schoolName, item.juniorName ?? '']
    .some((value) => value.toLowerCase().includes(key)))
})
const balancePageCount = computed(() => Math.max(1, Math.ceil(filteredBalances.value.length / balancePageSize)))
const pageBalances = computed(() => filteredBalances.value.slice(
  (balancePage.value - 1) * balancePageSize, balancePage.value * balancePageSize,
))
watch(balanceFilter, () => { balancePage.value = 1 })
onBeforeUnmount(() => clearInterval(executionTimer))

onMounted(async () => {
  await refreshDatasets()
  if (!dataVersion.value && datasets.value.length) dataVersion.value = datasets.value[0].dataVersion
})

async function guard(task: string, action: () => Promise<void>) {
  if (busy.value) return
  busy.value = task
  error.value = ''
  try {
    await action()
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    busy.value = ''
  }
}

async function createRun() {
  await guard('create', async () => {
    run.value = await runs.create({
      dataVersion: dataVersion.value,
      year: year.value,
      g1: g1.value,
      delta: delta.value,
      l: l.value,
      maxScore: maxScore.value,
      totalBatches: totalBatches.value,
      forceNew: true,
    })
    loadCode.value = run.value.runCode
    localStorage.setItem('zk.runCode', run.value.runCode)
    await reload(run.value.runCode)
  })
}

async function reload(code: string) {
  const [detail, balanceRows, transferRows] = await Promise.all([
    runs.get(code),
    runs.balances(code),
    runs.transfers(code),
  ])
  run.value = detail
  balances.value = balanceRows
  transfers.value = transferRows
  reconcile.value = null
  balancePage.value = 1
}

async function loadExisting() {
  const code = loadCode.value.trim()
  if (!code || busy.value) return
  busy.value = 'load'
  error.value = ''
  try {
    await reload(code)
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    // 载入失败必须清空上一次运行，否则执行按钮仍能作用在旧运行上
    run.value = null
    balances.value = []
    transfers.value = []
    reconcile.value = null
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    busy.value = ''
  }
}

async function execute(batch: string) {
  if (!canExecute.value) return
  await guard(`execute-${batch}`, async () => {
    const startedAt = Date.now()
    elapsedSeconds.value = 0
    executionTimer = setInterval(() => {
      elapsedSeconds.value = Math.floor((Date.now() - startedAt) / 1000)
    }, 1000)
    try {
      run.value = await runs.execute(runCode.value, batch)
      await reload(runCode.value)
    } finally {
      clearInterval(executionTimer)
    }
  })
}

async function checkReconcile() {
  await guard('reconcile', async () => {
    reconcile.value = await runs.reconcile(runCode.value)
  })
}
</script>

<template>
  <section class="card">
    <h2>投档执行</h2>
    <p class="muted">
      选择数据版本创建运行。可按顺序执行各批，也可一次执行全部剩余批次。
    </p>

    <div class="form">
      <label for="run-version">数据版本</label>
      <select id="run-version" v-model="dataVersion">
        <option v-if="!datasets.length" value="">暂无数据版本，请先在数据管理页导入</option>
        <option v-for="dataset in datasets" :key="dataset.dataVersion" :value="dataset.dataVersion">
          {{ dataset.dataVersion }} · 考生 {{ dataset.studentCount }} · 计划 {{ dataset.planCount }}
        </option>
      </select>

      <label for="run-year">年度</label>
      <input id="run-year" v-model.number="year" type="number" class="narrow">
      <label for="run-g1">G₁</label>
      <input id="run-g1" v-model.number="g1" type="number" class="narrow">
      <label for="run-delta">Δ</label>
      <input id="run-delta" v-model.number="delta" type="number" class="narrow">
      <label for="run-l">L</label>
      <input id="run-l" v-model.number="l" type="number" class="narrow">
      <label for="run-max">分数上限</label>
      <input id="run-max" v-model.number="maxScore" type="number" class="narrow">

      <label for="run-batches">运行范围</label>
      <select id="run-batches" v-model.number="totalBatches">
        <option :value="2">前两批（含结转）</option>
        <option :value="4">四批完整运行</option>
      </select>

      <button type="button" :disabled="!canCreate" @click="createRun">
        {{ busy === 'create' ? '正在创建…' : '创建运行' }}
      </button>
    </div>

    <div class="form">
      <label for="run-code">运行编号</label>
      <input id="run-code" v-model="loadCode" placeholder="已有运行的编号" @keyup.enter="loadExisting">
      <button type="button" :disabled="!!busy" @click="loadExisting">
        {{ busy === 'load' ? '载入中…' : '载入已有运行' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>

    <template v-if="run">
      <div class="status-row">
        <div>
          <strong>{{ run.runCode }}</strong>
          <span class="muted"> · 版本 {{ run.dataVersion }}</span>
        </div>
        <span class="badge" :class="{ ok: run.status === 'COMPLETED' }">{{ statusLabels[run.status] ?? run.status }}</span>
        <span class="muted">已完成 {{ run.currentBatch }} / {{ run.totalBatches }} 批</span>
      </div>
      <p v-if="run.failureReason" class="error">失败原因：{{ run.failureReason }}</p>

      <div class="actions">
        <button
          v-for="batch in run.totalBatches"
          :key="batch"
          type="button"
          :disabled="!canExecute || batch !== nextBatch"
          @click="execute(String(batch))"
        >
          {{ batch < nextBatch ? `第 ${batch} 批已完成` : `执行第 ${batch} 批` }}
        </button>
        <button type="button" :disabled="!canExecute" @click="execute('all')">
          {{ busy === 'execute-all' ? '执行中…' : '执行剩余批次' }}
        </button>
      </div>

      <div v-if="busy.startsWith('execute-')" class="execution-note">
        <strong role="status">服务器正在处理投档，请等待结果。</strong>
        <span>已等待 {{ elapsedTime }}</span>
      </div>
      <div v-else-if="run.status === 'COMPLETED'" class="actions">
        <RouterLink :to="{ name: 'query', query: { run: run.runCode } }" class="button-secondary">查看录取结果</RouterLink>
        <RouterLink :to="{ name: 'stats', query: { run: run.runCode } }" class="button-secondary">查看统计</RouterLink>
      </div>

      <h3>计划余额</h3>
      <dl class="metrics">
        <div><dt>有效名额</dt><dd>{{ totalQuota.toLocaleString('zh-CN') }}</dd></div>
        <div><dt>已录取</dt><dd>{{ admittedTotal.toLocaleString('zh-CN') }}</dd></div>
        <div><dt>剩余名额</dt><dd>{{ (totalQuota - admittedTotal).toLocaleString('zh-CN') }}</dd></div>
      </dl>
      <div class="form filter-bar">
        <label for="balance-filter">筛选计划</label>
        <input id="balance-filter" v-model="balanceFilter" type="search" placeholder="学校名称、编号或计划编号">
      </div>
      <p v-if="!pageBalances.length" class="empty-state">没有符合条件的计划。</p>
      <div v-else class="table-container" tabindex="0" role="region" aria-label="计划余额">
        <table>
          <caption class="visually-hidden">各计划余额</caption>
          <thead>
            <tr>
              <th scope="col">计划</th>
              <th scope="col">学校</th>
              <th scope="col">初中</th>
              <th scope="col">批次</th>
              <th scope="col">初始</th>
              <th scope="col">转入</th>
              <th scope="col">转出</th>
              <th scope="col">已录</th>
              <th scope="col">余额</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in pageBalances" :key="item.planId">
              <td><code>{{ item.planCode }}</code></td>
              <td>{{ item.schoolName }}</td>
              <td>{{ item.juniorName ?? '—' }}</td>
              <td>第 {{ item.batch }} 批</td>
              <td>{{ item.initialQuota }}</td>
              <td>{{ item.transferIn }}</td>
              <td>{{ item.transferOut }}</td>
              <td>{{ item.admitted }}</td>
              <td :class="{ zero: item.remain === 0 }">{{ item.remain }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <nav v-if="pageBalances.length" class="table-pager" aria-label="计划余额分页">
        <button type="button" class="button-secondary" :disabled="balancePage === 1" @click="balancePage--">上一页</button>
        <span>第 {{ balancePage }} / {{ balancePageCount }} 页 · {{ filteredBalances.length.toLocaleString('zh-CN') }} 条计划</span>
        <button type="button" class="button-secondary" :disabled="balancePage === balancePageCount" @click="balancePage++">下一页</button>
      </nav>

      <h3>结转流水</h3>
      <p v-if="!transfers.length" class="muted">没有结转流水（前两批无余额可结转）。</p>
      <ul v-else class="transfers">
        <li v-for="item in transfers" :key="item.idempotencyKey">
          第 {{ item.sourceBatch }} 批 <code>{{ item.sourcePlanCode }}</code>
          → <code>{{ item.targetPlanCode }}</code>，数量 {{ item.qty }}
        </li>
      </ul>

      <h3>对账</h3>
      <p v-if="reconcile" :class="reconcile.clean ? 'ok-text' : 'error'" role="status">
        {{ reconcile.clean ? '对账通过，0 差异。' : `对账发现 ${reconcile.issueCount} 处差异。` }}
      </p>
      <p v-else-if="run.status === 'COMPLETED'" class="ok-text">运行完成时已通过对账。</p>
      <button type="button" class="button-secondary" :disabled="!!busy" @click="checkReconcile">
        {{ busy === 'reconcile' ? '正在对账…' : '核对当前数据' }}
      </button>
    </template>
  </section>
</template>

<style scoped>
.form, .actions, .status-row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 12px; }
.form input, .form select { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
.form input.narrow { width: 90px; }
.form select { min-width: 260px; }
.status-row { justify-content: flex-start; gap: 16px; }
.badge { padding: 2px 10px; border-radius: 999px; background: #fef3c7; color: #92400e; font-size: 13px; }
.badge.ok { background: #dcfce7; color: #166534; }
td.zero { color: #475569; }
.transfers { margin: 0; padding-left: 20px; line-height: 1.9; color: #334155; }
.error { color: #991b1b; }
.ok-text { color: #166534; }
.muted { color: #475569; }
.execution-note { display: flex; gap: 8px 18px; flex-wrap: wrap; padding: 12px 16px; border-radius: 8px; background: #eaf2ff; color: #1e3a8a; }
</style>
