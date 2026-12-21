<script setup lang="ts">
// 4.6 结果查询：按运行查全部考生（含未录取）的结果；未录取者可展开查看志愿处理与落选原因。
// 大数据量下筛选、分页和计数都在后端完成，前端只获取当前页（默认 50 条），不再一次性加载 15 万条。
import { computed, onBeforeUnmount, ref } from 'vue'
import { runs } from '../api/runs'
import type { AdmissionLogView, StudentStatusView } from '../types/api'

const pageSize = 50
const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const keyword = ref('')
const batchFilter = ref<'all' | '1' | '2' | '3' | '4' | 'unadmitted'>('all')
const page = ref(1)
// type="number" 的输入框会被 Vue 自动转成数字，空值则是空字符串，这里两种都接住。
const jumpPage = ref<number | string>('')
const loading = ref(false)
const pageLoading = ref(false)
const error = ref('')
// 当前页的考生（服务端分页返回），不是全量 15 万条。
const students = ref<StudentStatusView[]>([])
const loaded = ref(false)
const loadedCode = ref('')
const totalStudents = ref(0)
const admittedCount = ref(0)
const unadmittedCount = ref(0)
const filteredTotal = ref(0)

const logsByStudent = ref<Record<string, AdmissionLogView[]>>({})
const logsLoading = ref<Record<string, boolean>>({})
const expanded = ref<Record<string, boolean>>({})

let requestSeq = 0
let keywordTimer: ReturnType<typeof setTimeout> | undefined

const reasonLabel: Record<string, string> = {
  ALREADY_ADMITTED: '前批已录取，不再参加本批',
  BELOW_LINE: '低于控制线 / 门槛',
  NO_QUALIFICATION: '未取得自主招生资格',
  NO_SUB_PLAN: '本校无名额子计划',
  QUOTA_FULL: '名额已满',
  NO_VOLUNTEER: '本批未填志愿',
  INVALID_CHOICE: '志愿无效',
}

const pageCount = computed(() => Math.max(1, Math.ceil(filteredTotal.value / pageSize)))
const pageUnadmittedCount = computed(() => students.value.filter((item) => !item.admitted).length)
const exportUrl = computed(() => `/api/v1/runs/${encodeURIComponent(loadedCode.value)}/admissions/export`)

function reasonText(code: string): string {
  return reasonLabel[code] ?? code
}

function clearLogs() {
  logsByStudent.value = {}
  logsLoading.value = {}
  expanded.value = {}
}

async function fetchPage(code: string, targetPage: number) {
  const requestId = ++requestSeq
  pageLoading.value = true
  try {
    const response = await runs.studentsPage(code, {
      page: targetPage,
      size: pageSize,
      keyword: keyword.value.trim(),
      batch: batchFilter.value,
    })
    if (requestId !== requestSeq) return
    students.value = response.content
    page.value = response.page
    filteredTotal.value = response.filteredTotal
    totalStudents.value = response.totalStudents
    admittedCount.value = response.admittedCount
    unadmittedCount.value = response.unadmittedCount
    loadedCode.value = code
    loaded.value = true
    error.value = ''
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    if (requestId !== requestSeq) return
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (requestId === requestSeq) pageLoading.value = false
  }
}

async function load() {
  const code = runCode.value.trim()
  if (!code) {
    error.value = '请先填写运行编号。'
    return
  }
  if (keywordTimer !== undefined) {
    clearTimeout(keywordTimer)
    keywordTimer = undefined
  }
  loading.value = true
  loaded.value = false
  error.value = ''
  keyword.value = ''
  batchFilter.value = 'all'
  page.value = 1
  clearLogs()
  try {
    await fetchPage(code, 1)
  } finally {
    loading.value = false
  }
}

function onKeywordInput() {
  if (!loaded.value) return
  if (keywordTimer !== undefined) clearTimeout(keywordTimer)
  keywordTimer = setTimeout(() => {
    keywordTimer = undefined
    page.value = 1
    void fetchPage(loadedCode.value, 1)
  }, 300)
}

function onBatchChange() {
  if (!loaded.value) return
  if (keywordTimer !== undefined) {
    clearTimeout(keywordTimer)
    keywordTimer = undefined
  }
  page.value = 1
  void fetchPage(loadedCode.value, 1)
}

function goPage(target: number) {
  if (!loaded.value) return
  const next = Math.min(pageCount.value, Math.max(1, Math.floor(target)))
  if (next === page.value) return
  page.value = next
  void fetchPage(loadedCode.value, next)
}

function jump() {
  const target = Number(jumpPage.value)
  if (jumpPage.value === '' || !Number.isFinite(target)) return
  goPage(target)
  jumpPage.value = ''
}

async function loadLogs(studentCode: string) {
  if (logsLoading.value[studentCode]) return
  logsLoading.value[studentCode] = true
  try {
    logsByStudent.value[studentCode] = await runs.admissionLogs(loadedCode.value, studentCode)
    expanded.value[studentCode] = true
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    logsLoading.value[studentCode] = false
  }
}

async function toggleLogs(studentCode: string) {
  if (expanded.value[studentCode]) {
    expanded.value[studentCode] = false
    return
  }
  if (!logsByStudent.value[studentCode]) {
    await loadLogs(studentCode)
  } else {
    expanded.value[studentCode] = true
  }
}

// 只展开当前页的未录取考生，避免一次发出数万个请求。
async function loadPageUnadmitted() {
  const pending = students.value.filter((item) => !item.admitted && !logsByStudent.value[item.studentCode])
  await Promise.all(pending.map((item) => loadLogs(item.studentCode)))
}

onBeforeUnmount(() => {
  if (keywordTimer !== undefined) clearTimeout(keywordTimer)
})
</script>

<template>
  <section class="card">
    <h2>结果查询</h2>

    <div class="toolbar">
      <label for="query-run">运行编号</label>
      <input id="query-run" v-model="runCode" placeholder="例如 5" @keyup.enter="load">
      <button type="button" :disabled="loading" @click="load">
        {{ loading ? '正在读取…' : '加载考生名单' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loaded && totalStudents === 0" class="muted">该运行没有考生。</p>

    <template v-if="loaded && totalStudents > 0">
      <p class="summary">
        共 {{ totalStudents }} 人 · 已录取 {{ admittedCount }} 人 · 未录取 {{ unadmittedCount }} 人
      </p>

      <div class="toolbar">
        <label for="query-keyword">筛选</label>
        <input id="query-keyword" v-model="keyword" placeholder="考生编号、姓名、初中、学校或计划编号" @input="onKeywordInput">
        <label for="query-batch">批次</label>
        <select id="query-batch" v-model="batchFilter" @change="onBatchChange">
          <option value="all">全部</option>
          <option value="1">第 1 批录取</option>
          <option value="2">第 2 批录取</option>
          <option value="3">第 3 批录取</option>
          <option value="4">第 4 批录取</option>
          <option value="unadmitted">未录取</option>
        </select>
        <span class="muted">筛选后 {{ filteredTotal }} 条</span>
        <button type="button" :disabled="!pageUnadmittedCount || pageLoading" @click="loadPageUnadmitted">展开本页未录取原因</button>
        <a class="export" :href="exportUrl" download>导出录取明细 CSV</a>
      </div>

      <p v-if="pageLoading" class="muted" role="status">正在加载…</p>
      <p v-else-if="!students.length" class="muted">没有符合条件的考生。</p>
      <div v-else class="table-container">
        <table>
          <caption class="visually-hidden">考生录取结果与未录取原因</caption>
          <thead>
            <tr>
              <th scope="col">考生</th>
              <th scope="col">姓名</th>
              <th scope="col">初中</th>
              <th scope="col">总分</th>
              <th scope="col">同分序号</th>
              <th scope="col">结果</th>
              <th scope="col">批次</th>
              <th scope="col">录取学校</th>
              <th scope="col">计划</th>
              <th scope="col">志愿序号</th>
              <th scope="col">处理</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="item in students" :key="item.studentCode">
              <tr :class="{ unadmitted: !item.admitted }">
                <td>{{ item.studentCode }}</td>
                <td>{{ item.name }}</td>
                <td>{{ item.juniorCode }}</td>
                <td>{{ item.totalScore }}</td>
                <td>{{ item.tieNo }}</td>
                <td>
                  <span class="badge" :class="{ ok: item.admitted }">{{ item.admitted ? '录取' : '未录取' }}</span>
                </td>
                <td>{{ item.admitted ? `第 ${item.batch} 批` : '—' }}</td>
                <td>{{ item.schoolName ?? '—' }}</td>
                <td>{{ item.planCode ?? '—' }}</td>
                <td>{{ item.admitted ? item.choiceSeq : '—' }}</td>
                <td>
                  <button
                    v-if="!item.admitted"
                    type="button"
                    class="link"
                    :disabled="logsLoading[item.studentCode]"
                    @click="toggleLogs(item.studentCode)"
                  >
                    {{ expanded[item.studentCode] ? '收起' : logsLoading[item.studentCode] ? '加载中…' : '查看原因' }}
                  </button>
                  <span v-else class="muted">—</span>
                </td>
              </tr>
              <tr v-if="!item.admitted && expanded[item.studentCode]" class="detail-row">
                <td colspan="11">
                  <p v-if="!(logsByStudent[item.studentCode] ?? []).length" class="muted">
                    没有志愿处理记录（例如本批未填志愿）。
                  </p>
                  <table v-else class="logs">
                    <caption>志愿处理与落选原因</caption>
                    <thead>
                      <tr>
                        <th scope="col">批次</th>
                        <th scope="col">志愿序号</th>
                        <th scope="col">目标学校</th>
                        <th scope="col">落选原因</th>
                        <th scope="col">处理时余额</th>
                      </tr>
                    </thead>
                    <tbody>
                      <tr v-for="(log, index) in logsByStudent[item.studentCode]" :key="index">
                        <td>第 {{ log.batch }} 批</td>
                        <td>{{ log.choiceSeq ?? '—' }}</td>
                        <td>{{ log.schoolCode ?? '—' }}</td>
                        <td><code>{{ log.reasonCode }}</code> {{ reasonText(log.reasonCode) }}</td>
                        <td>{{ log.remainBefore ?? '—' }}</td>
                      </tr>
                    </tbody>
                  </table>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>

      <nav v-if="filteredTotal > 0" class="pager" aria-label="考生分页">
        <button type="button" :disabled="page <= 1 || pageLoading" @click="goPage(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ pageCount }} 页 · 每页 {{ pageSize }} 条，共 {{ filteredTotal }} 条</span>
        <button type="button" :disabled="page >= pageCount || pageLoading" @click="goPage(page + 1)">下一页</button>
        <label for="query-jump">跳至</label>
        <input
          id="query-jump" v-model="jumpPage" type="number"
          :min="1" :max="pageCount" @keyup.enter="jump"
        >
        <label for="query-jump">页</label>
        <button type="button" :disabled="pageLoading" @click="jump">跳转</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 14px; font-size: 18px; }
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 14px; }
.toolbar input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; min-width: 220px; }
.toolbar button { padding: 6px 12px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; font: inherit; cursor: pointer; }
.toolbar button:disabled, .pager button:disabled { opacity: 0.45; cursor: default; }
.toolbar select { padding: 6px 8px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
.summary { margin: 0 0 8px; color: #334155; }
.export { padding: 4px 10px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; text-decoration: none; }
.pager { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-top: 14px; }
.pager button { padding: 6px 12px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; font: inherit; cursor: pointer; }
.pager input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; width: 80px; }
.table-container { overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 14px; }
th, td { padding: 8px 8px; border-bottom: 1px solid #e2e8f0; text-align: left; white-space: nowrap; }
.badge { padding: 2px 8px; border-radius: 999px; background: #fee2e2; color: #991b1b; font-size: 13px; }
.badge.ok { background: #dcfce7; color: #166534; }
.unadmitted { background: #fff7f7; }
.detail-row td { background: #f8fafc; white-space: normal; }
.logs { margin-top: 6px; }
.logs caption { text-align: left; font-weight: 600; padding: 4px 0; }
.link { padding: 2px 8px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; font: inherit; cursor: pointer; }
.error { color: #991b1b; }
.muted { color: #475569; }
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
