<script setup lang="ts">
// 4.3 投档执行：选数据版本 → 创建运行 → 按批或完整执行 → 查看余额、结转与对账。
// 运行范围由 totalBatches 决定（2=前两批，4=四批完整）；批次必须按顺序执行。
import { computed, onMounted, ref, shallowRef } from 'vue'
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

const canCreate = computed(() => dataVersion.value !== '' && !busy.value && delta.value > 0)
const runCode = computed(() => run.value?.runCode ?? '')

const totalQuota = computed(() => balances.value.reduce(
  (sum, item) => sum + item.initialQuota + item.transferIn - item.transferOut, 0,
))
const admittedTotal = computed(() => balances.value.reduce((sum, item) => sum + item.admitted, 0))

onMounted(async () => {
  await refreshDatasets()
  if (!dataVersion.value && datasets.value.length) dataVersion.value = datasets.value[0].dataVersion
})

async function guard(task: string, action: () => Promise<void>) {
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
    localStorage.setItem('zk.runCode', run.value.runCode)
    await reload(run.value.runCode)
  })
}

async function reload(code: string) {
  const [detail, balanceRows, transferRows, reconcileResult] = await Promise.all([
    runs.get(code),
    runs.balances(code),
    runs.transfers(code),
    runs.reconcile(code),
  ])
  run.value = detail
  balances.value = balanceRows
  transfers.value = transferRows
  reconcile.value = reconcileResult
}

async function loadExisting() {
  const code = loadCode.value.trim()
  if (!code) return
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
  if (!runCode.value) return
  await guard(`execute-${batch}`, async () => {
    run.value = await runs.execute(runCode.value, batch)
    await reload(runCode.value)
  })
}
</script>

<template>
  <section class="card">
    <h2>投档执行</h2>
    <p class="muted">
      运行范围可选两批或四批。四批模式依次执行第一至第四批，第二至第四批复用同一套梯度与志愿轮次内核；
      每批必须在前一批完成后执行，跨批余额隔离，结转只发生在第一、二批结束后。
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
        <span class="badge" :class="{ ok: run.status === 'COMPLETED' }">{{ run.status }}</span>
        <span class="muted">当前批次 {{ run.currentBatch }} / {{ run.totalBatches }}</span>
      </div>
      <p v-if="run.failureReason" class="error">失败原因：{{ run.failureReason }}</p>

      <div class="actions">
        <button
          v-for="batch in run.totalBatches"
          :key="batch"
          type="button"
          :disabled="!!busy"
          @click="execute(String(batch))"
        >
          {{ busy === `execute-${batch}` ? '执行中…' : `执行第 ${batch} 批` }}
        </button>
        <button type="button" :disabled="!!busy" @click="execute('all')">
          {{ busy === 'execute-all' ? '执行中…' : '完整执行' }}
        </button>
      </div>

      <h3>计划余额</h3>
      <p class="muted">有效名额合计 {{ totalQuota }}，已录取 {{ admittedTotal }}，剩余 {{ totalQuota - admittedTotal }}。</p>
      <div class="table-container">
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
            <tr v-for="item in balances" :key="item.planId">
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

      <h3>结转流水</h3>
      <p v-if="!transfers.length" class="muted">没有结转流水（前两批无余额可结转）。</p>
      <ul v-else class="transfers">
        <li v-for="item in transfers" :key="item.idempotencyKey">
          第 {{ item.sourceBatch }} 批 <code>{{ item.sourcePlanCode }}</code>
          → <code>{{ item.targetPlanCode }}</code>，数量 {{ item.qty }}
        </li>
      </ul>

      <h3>对账</h3>
      <p v-if="reconcile" :class="reconcile.clean ? 'ok-text' : 'error'">
        {{ reconcile.clean ? '对账通过，0 差异。' : `对账发现 ${reconcile.issueCount} 处差异。` }}
      </p>
    </template>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 10px; font-size: 18px; }
h3 { margin: 20px 0 8px; font-size: 16px; }
.form, .actions, .status-row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 12px; }
.form input, .form select { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
.form input.narrow { width: 90px; }
.form select { min-width: 260px; }
.status-row { justify-content: flex-start; gap: 16px; }
.badge { padding: 2px 10px; border-radius: 999px; background: #fef3c7; color: #92400e; font-size: 13px; }
.badge.ok { background: #dcfce7; color: #166534; }
.table-container { overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 14px; }
th, td { padding: 8px; border-bottom: 1px solid #e2e8f0; text-align: left; white-space: nowrap; }
td.zero { color: #475569; }
.transfers { margin: 0; padding-left: 20px; line-height: 1.9; color: #334155; }
.error { color: #991b1b; }
.ok-text { color: #166534; }
.muted { color: #475569; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
