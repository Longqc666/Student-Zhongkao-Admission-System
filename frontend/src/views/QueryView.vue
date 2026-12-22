<script setup lang="ts">
// 4.6 结果查询：按运行查全部考生（含未录取）的结果；未录取者可展开查看志愿处理与落选原因。
// 大数据量下筛选、分页和计数都在后端完成，前端只获取当前页（默认 50 条），不再一次性加载 15 万条。
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { runs } from '../api/runs'
import type { AdmissionLogView, StudentStatusView } from '../types/api'

const pageSize = ref(50)
const appliedPageSize = ref(50)
const tableRegion = ref<HTMLElement | null>(null)
const route = useRoute()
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
const expandingPage = ref(false)

let requestSeq = 0
let logEpoch = 0
let pageRequest: AbortController | undefined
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

const pageCount = computed(() => Math.max(1, Math.ceil(filteredTotal.value / appliedPageSize.value)))
const pageUnadmittedCount = computed(() => students.value.filter((item) => !item.admitted).length)
const exportUrl = computed(() => `/api/v1/runs/${encodeURIComponent(loadedCode.value)}/admissions/export`)

function reasonText(code: string): string {
  return reasonLabel[code] ?? code
}

function clearLogs() {
  logEpoch++
  expandingPage.value = false
  logsByStudent.value = {}
  logsLoading.value = {}
  expanded.value = {}
}

async function fetchPage(code: string, targetPage: number) {
  const requestId = ++requestSeq
  pageRequest?.abort()
  const request = new AbortController()
  pageRequest = request
  pageLoading.value = true
  error.value = ''
  clearLogs()
  try {
    const response = await runs.studentsPage(code, {
      page: targetPage,
      size: pageSize.value,
      keyword: keyword.value.trim(),
      batch: batchFilter.value,
    }, request.signal)
    if (requestId !== requestSeq) return
    tableRegion.value?.scrollTo({ top: 0 })
    students.value = response.content
    appliedPageSize.value = response.size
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

async function load(fromRoute?: string) {
  if (loading.value && !fromRoute) return
  const code = fromRoute ?? runCode.value.trim()
  if (!code) {
    error.value = '请先填写运行编号。'
    return
  }
  if (keywordTimer !== undefined) {
    clearTimeout(keywordTimer)
    keywordTimer = undefined
  }
  loading.value = true
  const nextRequest = requestSeq + 1
  loaded.value = false
  error.value = ''
  keyword.value = ''
  batchFilter.value = 'all'
  page.value = 1
  try {
    await fetchPage(code, 1)
  } finally {
    if (requestSeq === nextRequest) loading.value = false
  }
}

function onKeywordInput() {
  if (!loaded.value) return
  if (keywordTimer !== undefined) clearTimeout(keywordTimer)
  keywordTimer = setTimeout(() => {
    keywordTimer = undefined
    void fetchPage(loadedCode.value, 1)
  }, 300)
}

function applyFilters() {
  if (!loaded.value) return
  if (keywordTimer !== undefined) {
    clearTimeout(keywordTimer)
    keywordTimer = undefined
  }
  void fetchPage(loadedCode.value, 1)
}

function resetFilters() {
  keyword.value = ''
  batchFilter.value = 'all'
  applyFilters()
}

function goPage(target: number) {
  if (!loaded.value || pageLoading.value) return
  if (keywordTimer !== undefined) {
    applyFilters()
    return
  }
  const next = Math.min(pageCount.value, Math.max(1, Math.floor(target)))
  if (next === page.value) return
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
  const epoch = logEpoch
  logsLoading.value[studentCode] = true
  try {
    const logs = await runs.admissionLogs(loadedCode.value, studentCode)
    if (epoch !== logEpoch) return
    logsByStudent.value[studentCode] = logs
    expanded.value[studentCode] = true
  } catch (cause) {
    if (epoch === logEpoch) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (epoch === logEpoch) logsLoading.value[studentCode] = false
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

async function loadPageUnadmitted() {
  const epoch = logEpoch
  expandingPage.value = true
  const pending = students.value.filter((item) => !item.admitted)
  for (let i = 0; i < pending.length && epoch === logEpoch; i += 5) {
    await Promise.all(pending.slice(i, i + 5).map(({ studentCode }) => {
      if (!logsByStudent.value[studentCode]) return loadLogs(studentCode)
      expanded.value[studentCode] = true
    }))
  }
  if (epoch === logEpoch) expandingPage.value = false
}

onBeforeUnmount(() => {
  if (keywordTimer !== undefined) clearTimeout(keywordTimer)
  requestSeq++
  pageRequest?.abort()
  logEpoch++
})
watch(() => route.name === 'query' ? route.query.run : null, (code) => {
  if (typeof code !== 'string' || !code) return
  runCode.value = code
  void load(code)
}, { immediate: true })
</script>

<template>
  <section class="card">
    <h2>结果查询</h2>

    <div class="toolbar">
      <label for="query-run">运行编号</label>
      <input id="query-run" v-model="runCode" placeholder="例如 5" @keyup.enter="load()">
      <button type="button" :disabled="loading" @click="load()">
        {{ loading ? '正在读取…' : '加载考生名单' }}
      </button>
    </div>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <p v-if="loaded && totalStudents === 0" class="muted">该运行没有考生。</p>

    <template v-if="loaded && totalStudents > 0">
      <dl class="metrics">
        <div><dt>考生总数</dt><dd>{{ totalStudents.toLocaleString('zh-CN') }}</dd></div>
        <div><dt>已录取</dt><dd>{{ admittedCount.toLocaleString('zh-CN') }}</dd></div>
        <div><dt>未录取</dt><dd>{{ unadmittedCount.toLocaleString('zh-CN') }}</dd></div>
      </dl>

      <div class="toolbar filter-bar">
        <label for="query-keyword">搜索考生</label>
        <input id="query-keyword" v-model="keyword" type="search" placeholder="编号、姓名、学校或计划" @input="onKeywordInput" @keyup.enter="applyFilters">
        <label for="query-batch">批次</label>
        <select id="query-batch" v-model="batchFilter" @change="applyFilters">
          <option value="all">全部</option>
          <option value="1">第 1 批录取</option>
          <option value="2">第 2 批录取</option>
          <option value="3">第 3 批录取</option>
          <option value="4">第 4 批录取</option>
          <option value="unadmitted">未录取</option>
        </select>
        <button type="button" class="button-secondary" :disabled="!keyword && batchFilter === 'all'" @click="resetFilters">清除筛选</button>
        <a class="button-secondary export" :href="exportUrl" download>导出全部录取明细 CSV</a>
      </div>

      <div class="table-tools">
        <span class="muted" role="status">{{ pageLoading ? '正在更新名单…' : `筛选结果 ${filteredTotal.toLocaleString('zh-CN')} 条` }}</span>
        <button
          type="button" class="button-secondary"
          :disabled="!pageUnadmittedCount || pageLoading || expandingPage"
          @click="loadPageUnadmitted"
        >{{ expandingPage ? '正在读取未录取原因…' : '展开本页未录取原因' }}</button>
      </div>
      <p v-if="!pageLoading && !students.length && !error" class="empty-state">没有符合条件的考生。</p>
      <div
        v-if="students.length" ref="tableRegion" class="table-container"
        :aria-busy="pageLoading" tabindex="0" role="region" aria-label="考生录取结果"
      >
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
                    :disabled="pageLoading || logsLoading[item.studentCode]"
                    :aria-expanded="!!expanded[item.studentCode]"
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

      <nav class="table-pager" aria-label="考生分页">
        <button type="button" :disabled="page <= 1 || pageLoading" @click="goPage(page - 1)">上一页</button>
        <span>第 {{ page }} / {{ pageCount }} 页</span>
        <button type="button" :disabled="page >= pageCount || pageLoading" @click="goPage(page + 1)">下一页</button>
        <label for="query-size">每页</label>
        <select id="query-size" v-model.number="pageSize" @change="applyFilters">
          <option :value="25">25 条</option>
          <option :value="50">50 条</option>
          <option :value="100">100 条</option>
        </select>
        <label for="query-jump">跳至页码</label>
        <input
          id="query-jump" v-model="jumpPage" type="number"
          :min="1" :max="pageCount" @keyup.enter="jump"
        >
        <button type="button" :disabled="pageLoading" @click="jump">跳转</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.toolbar input { width: min(100%, 16rem); }
.table-tools { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; justify-content: space-between; margin: 12px 0 8px; }
.export { margin-inline-start: auto; }
.table-pager input { width: 5rem; }
.badge { display: inline-block; padding: 3px 9px; border-radius: 999px; background: #eef2f7; color: #334155; font-size: 13px; }
.badge.ok { background: #dcfce7; color: #166534; }
.table-container > table > tbody > .detail-row > td { background: #f0f5fc; white-space: normal; }
.logs caption { text-align: left; font-weight: 600; padding: 4px 0; }
.link { padding: 3px 8px; background: transparent; color: #1d4ed8; }
.link:hover:not(:disabled) { background: #dceafe; }
.link:disabled { background: transparent; color: #64748b; }
@media (max-width: 640px) {
  .export { margin-inline-start: 0; }
}
</style>
