<script setup lang="ts">
// 4.6 结果查询：按运行查全部考生（含未录取）的结果；未录取者可展开查看志愿处理与落选原因。
import { computed, ref } from 'vue'
import { runs } from '../api/runs'
import type { AdmissionLogView, StudentStatusView } from '../types/api'

const runCode = ref(localStorage.getItem('zk.runCode') ?? '')
const keyword = ref('')
const loading = ref(false)
const error = ref('')
const students = ref<StudentStatusView[]>([])
const loaded = ref(false)
const loadedCode = ref('')

const logsByStudent = ref<Record<string, AdmissionLogView[]>>({})
const logsLoading = ref<Record<string, boolean>>({})
const expanded = ref<Record<string, boolean>>({})

const reasonLabel: Record<string, string> = {
  ALREADY_ADMITTED: '前批已录取，不再参加本批',
  BELOW_LINE: '低于控制线 / 门槛',
  NO_QUALIFICATION: '未取得自主招生资格',
  NO_SUB_PLAN: '本校无名额子计划',
  QUOTA_FULL: '名额已满',
  NO_VOLUNTEER: '本批未填志愿',
  INVALID_CHOICE: '志愿无效',
}

const batchFilter = ref<'all' | '1' | '2' | '3' | '4' | 'unadmitted'>('all')

const filtered = computed(() => {
  const key = keyword.value.trim().toLowerCase()
  return students.value.filter((item) => {
    if (batchFilter.value === 'unadmitted') {
      if (item.admitted) return false
    } else if (batchFilter.value !== 'all') {
      if (!item.admitted || String(item.batch) !== batchFilter.value) return false
    }
    if (!key) return true
    return [item.studentCode, item.name, item.juniorCode, item.schoolName ?? '', item.planCode ?? '']
      .some((field) => field.toLowerCase().includes(key))
  })
})

const admittedCount = computed(() => students.value.filter((item) => item.admitted).length)
const unadmittedCount = computed(() => students.value.length - admittedCount.value)

function reasonText(code: string): string {
  return reasonLabel[code] ?? code
}

const exportUrl = computed(() => `/api/v1/runs/${encodeURIComponent(loadedCode.value)}/admissions/export`)

async function load() {
  const code = runCode.value.trim()
  if (!code) {
    error.value = '请先填写运行编号。'
    return
  }
  loading.value = true
  error.value = ''
  loaded.value = false
  logsByStudent.value = {}
  logsLoading.value = {}
  expanded.value = {}
  try {
    students.value = await runs.students(code)
    loaded.value = true
    loadedCode.value = code
    localStorage.setItem('zk.runCode', code)
  } catch (cause) {
    students.value = []
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    loading.value = false
  }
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

async function loadAllUnadmitted() {
  const pending = filtered.value.filter((item) => !item.admitted)
  await Promise.all(pending.map((item) => loadLogs(item.studentCode)))
}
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
    <p v-if="loaded && !students.length" class="muted">该运行没有考生。</p>

    <template v-if="loaded && students.length">
      <p class="summary">
        共 {{ students.length }} 人 · 已录取 {{ admittedCount }} 人 · 未录取 {{ unadmittedCount }} 人
      </p>

      <div class="toolbar">
        <label for="query-keyword">筛选</label>
        <input id="query-keyword" v-model="keyword" placeholder="考生编号、姓名、初中、学校或计划编号">
        <label for="query-batch">批次</label>
        <select id="query-batch" v-model="batchFilter">
          <option value="all">全部</option>
          <option value="1">第 1 批录取</option>
          <option value="2">第 2 批录取</option>
          <option value="3">第 3 批录取</option>
          <option value="4">第 4 批录取</option>
          <option value="unadmitted">未录取</option>
        </select>
        <span class="muted">筛选后 {{ filtered.length }} 条</span>
        <button type="button" :disabled="!unadmittedCount" @click="loadAllUnadmitted">展开全部未录取原因</button>
        <a class="export" :href="exportUrl" download>导出录取明细 CSV</a>
      </div>

      <div class="table-container">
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
            <template v-for="item in filtered" :key="item.studentCode">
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
    </template>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 14px; font-size: 18px; }
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; margin-bottom: 14px; }
.toolbar input { padding: 6px 10px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; min-width: 220px; }
.toolbar select { padding: 6px 8px; border: 1px solid #cbd5e1; border-radius: 6px; font: inherit; }
.summary { margin: 0 0 8px; color: #334155; }
.export { padding: 4px 10px; border: 1px solid #cbd5e1; border-radius: 6px; background: #e0eaff; color: #1e3a8a; text-decoration: none; }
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
.visually-hidden { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
</style>
