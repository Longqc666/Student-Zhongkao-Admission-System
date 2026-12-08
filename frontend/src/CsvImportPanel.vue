<script setup lang="ts">
import { computed, ref } from 'vue'
import { checkCsvFiles, csvFileNames, submitCsvImport, type ImportResult } from './csvImport'

const emit = defineEmits<{ imported: [] }>()
const files = ref<File[]>([])
const fileIssues = ref<string[]>([])
const requestId = ref('')
const operation = ref<'validate' | 'import' | null>(null)
const validated = ref(false)
const result = ref<ImportResult | null>(null)
const requestError = ref('')
const issuePage = ref(1)
const pageSize = 20

const canValidate = computed(() => files.value.length > 0 && fileIssues.value.length === 0 && !operation.value)
const pageCount = computed(() => Math.ceil((result.value?.errors.length ?? 0) / pageSize))
const visibleIssues = computed(() => {
  const start = (issuePage.value - 1) * pageSize
  return result.value?.errors.slice(start, start + pageSize) ?? []
})

function selectFiles(event: Event) {
  const input = event.target as HTMLInputElement
  files.value = Array.from(input.files ?? [])
  fileIssues.value = files.value.length ? checkCsvFiles(files.value) : []
  requestId.value = Array.from(crypto.getRandomValues(new Uint8Array(16)), byte =>
    byte.toString(16).padStart(2, '0'),
  ).join('')
  validated.value = false
  result.value = null
  requestError.value = ''
}

async function submit(dryRun: boolean) {
  if (!canValidate.value || (!dryRun && !validated.value)) return
  operation.value = dryRun ? 'validate' : 'import'
  if (dryRun) validated.value = false
  requestError.value = ''
  try {
    const response = await submitCsvImport(files.value, requestId.value, dryRun)
    result.value = response
    issuePage.value = 1
    validated.value = dryRun && response.success
    if (!dryRun && response.success) emit('imported')
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error)
    requestError.value = dryRun ? `校验请求未完成。 ${detail}` : `导入请求未完成。 ${detail}`
  } finally {
    operation.value = null
  }
}
</script>

<template>
  <section class="card import-card" aria-labelledby="csv-import-title">
    <h2 id="csv-import-title">CSV 数据导入</h2>

    <label class="file-label" for="csv-files">一次选择六个 CSV 文件</label>
    <input
      id="csv-files" type="file" accept=".csv" multiple aria-describedby="csv-requirements"
      :disabled="operation !== null" @change="selectFiles"
    >
    <ul id="csv-requirements" class="file-list" aria-label="必需文件">
      <li v-for="name in csvFileNames" :key="name"><code>{{ name }}</code></li>
    </ul>

    <ul v-if="fileIssues.length" class="file-errors" role="alert">
      <li v-for="issue in fileIssues" :key="issue">{{ issue }}</li>
    </ul>

    <div class="actions">
      <button class="secondary" type="button" :disabled="!canValidate" @click="submit(true)">
        {{ operation === 'validate' ? '正在校验…' : '只校验' }}
      </button>
      <button type="button" :disabled="!canValidate || !validated" @click="submit(false)">
        {{ operation === 'import' ? '正在导入…' : '正式导入' }}
      </button>
      <span class="hint">只校验不写库。通过后可正式导入。</span>
    </div>

    <p v-if="requestError" class="request-error" role="alert">{{ requestError }}</p>

    <div
      v-if="result" class="result" :class="{ failed: !result.success }"
      role="status" aria-atomic="true"
    >
      <strong v-if="result.success">{{ result.dryRun ? '校验通过' : '导入完成' }}</strong>
      <strong v-else>{{ result.dryRun ? '校验未通过' : '导入未通过' }}</strong>
      <span>记录 {{ result.summary.rows }} · 错误 {{ result.summary.errors }} · 警告 {{ result.summary.warnings }}</span>
      <span v-if="result.datasetId" class="version-label">
        数据版本 <code>{{ result.datasetId }}</code>
      </span>
    </div>

    <div v-if="visibleIssues.length" class="issues-table">
      <table>
        <caption>导入问题明细</caption>
        <thead>
          <tr><th scope="col">文件</th><th scope="col">行号</th><th scope="col">字段</th><th scope="col">原因</th></tr>
        </thead>
        <tbody>
          <tr v-for="(issue, index) in visibleIssues" :key="index">
            <td>{{ issue.fileName ?? '—' }}</td>
            <td>{{ issue.row ?? '—' }}</td>
            <td>{{ issue.field ?? '—' }}</td>
            <td><code v-if="issue.code">{{ issue.code }}</code> {{ issue.message }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <nav v-if="pageCount > 1" class="pagination" aria-label="问题明细分页">
      <button class="secondary" type="button" :disabled="issuePage <= 1" @click="issuePage--">上一页</button>
      <span>{{ issuePage }} / {{ pageCount }}</span>
      <button class="secondary" type="button" :disabled="issuePage >= pageCount" @click="issuePage++">下一页</button>
    </nav>
  </section>
</template>

<style scoped>
h2 {
  margin: 0 0 14px;
  font-size: 18px;
}

.file-label {
  display: block;
  margin-bottom: 8px;
  font-weight: 600;
}

input[type="file"] {
  display: block;
  width: 100%;
  padding: 12px;
  border: 1px dashed #94a3b8;
  border-radius: 8px;
  background: #f8fafc;
  color: #334155;
  font: inherit;
}

input::file-selector-button {
  margin-right: 12px;
  padding: 8px 12px;
  border: 0;
  border-radius: 6px;
  background: #e0eaff;
  color: #1e3a8a;
  font: inherit;
  cursor: pointer;
}

.file-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 12px;
  margin: 10px 0 0;
  padding: 0;
  list-style: none;
  color: #475569;
  font-size: 13px;
}

.file-errors,
.request-error {
  color: #991b1b;
}

.actions,
.pagination {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: center;
  margin-top: 16px;
}

.secondary:not(:disabled) {
  background: #e0eaff;
  color: #1e3a8a;
}

.hint {
  font-size: 14px;
  color: #475569;
}

.result {
  display: grid;
  gap: 6px;
  margin-top: 16px;
  padding: 12px 14px;
  border-radius: 8px;
  background: #ecfdf5;
  color: #14532d;
}

.result.failed {
  background: #fef2f2;
  color: #991b1b;
}

.version-label code {
  overflow-wrap: anywhere;
}

.issues-table {
  overflow: auto;
  margin-top: 12px;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
}

caption {
  padding: 8px 0;
  text-align: left;
  font-weight: 600;
}

th,
td {
  padding: 8px;
  border-bottom: 1px solid #e2e8f0;
  text-align: left;
  vertical-align: top;
}
</style>
