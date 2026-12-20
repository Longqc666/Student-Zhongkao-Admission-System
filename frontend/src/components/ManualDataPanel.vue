<script setup lang="ts">
import { computed, ref } from 'vue'
import { request } from '../api/client'
import type { Dataset } from '../types/api'
import {
  buildRequest, defaultRules, emptyTables, makeRow, ruleFields, tables,
  type DraftResponse, type DraftRow, type DraftField, type TableKey,
} from '../manualDraft'

const props = defineProps<{ datasets: readonly Dataset[] }>()
const emit = defineEmits<{ imported: [] }>()

interface DraftIssue {
  severity: string
  code: string
  entityType: string
  entityCode: string
  field: string
  message: string
}
interface ValidationResponse {
  valid: boolean
  errors: DraftIssue[]
  warnings: DraftIssue[]
}
interface SavedVersion {
  dataVersion: string
  reused: boolean
}

const keys = Object.keys(tables) as TableKey[]
const draft = ref(emptyTables())
const rules = ref(defaultRules())
const selectedVersion = ref('')
const active = ref<TableKey>('highSchools')
const fields = computed(() => tables[active.value].fields)
const editing = ref<number | null>(null)
const form = ref<Record<string, string>>({})
const page = ref(1)
const filter = ref('')
const pageSize = 20
const operation = ref<'load' | 'validate' | 'save' | null>(null)
const error = ref('')
const validated = ref(false)
const dirty = ref(false)
const validation = ref<ValidationResponse | null>(null)
const savedVersion = ref<SavedVersion | null>(null)
const issues = computed(() => [...(validation.value?.errors ?? []), ...(validation.value?.warnings ?? [])])
const shownIssues = computed(() => issues.value.slice(0, 100))
const filteredRows = computed(() => {
  const query = filter.value.trim().toLowerCase()
  return draft.value[active.value].map((row, index) => ({ row, index }))
    .filter(({ row }) => !query || fields.value.some(field => display(row, field).toLowerCase().includes(query)))
})
const pages = computed(() => Math.max(1, Math.ceil(filteredRows.value.length / pageSize)))
const visibleRows = computed(() => filteredRows.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const locked = computed(() => operation.value !== null || editing.value !== null)

function display(row: DraftRow, field: DraftField): string {
  const value = row[field.key]
  if (value == null) return '—'
  if (field.kind === 'boolean') return value ? '是' : '否'
  return field.options?.find(option => option.value === String(value))?.label ?? String(value)
}

function changed() {
  dirty.value = true
  validated.value = false
  validation.value = null
  savedVersion.value = null
  error.value = ''
}

function switchTable(key: TableKey) {
  active.value = key
  filter.value = ''
  page.value = 1
  error.value = ''
}

function beginEdit(index: number) {
  const row = draft.value[active.value][index]
  form.value = Object.fromEntries(fields.value.map(field => [
    field.key, row?.[field.key] != null ? String(row[field.key])
      : field.kind === 'boolean' ? 'false' : field.options?.[0]?.value ?? '',
  ]))
  editing.value = index
  error.value = ''
}

function saveRow() {
  try {
    const row = makeRow(active.value, form.value)
    const adding = editing.value === -1
    if (adding) draft.value[active.value].push(row)
    else if (editing.value !== null) draft.value[active.value][editing.value] = row
    editing.value = null
    changed()
    if (adding) {
      filter.value = ''
      page.value = pages.value
    } else page.value = Math.min(page.value, pages.value)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  }
}

function removeRow(index: number) {
  draft.value[active.value].splice(index, 1)
  changed()
  page.value = Math.min(page.value, pages.value)
}

async function loadDraft() {
  if (!selectedVersion.value || locked.value) return
  if (dirty.value && !window.confirm('载入已有版本会替换当前未提交的草稿，继续吗？')) return
  operation.value = 'load'
  error.value = ''
  try {
    const data = await request<DraftResponse>(`/datasets/${encodeURIComponent(selectedVersion.value)}/draft`)
    draft.value = {
      highSchools: data.highSchools, juniorSchools: data.juniorSchools, students: data.students,
      plans: data.plans, qualifications: data.qualifications, volunteers: data.volunteers,
    }
    rules.value = {
      year: String(data.year), g1: String(data.g1), delta: String(data.delta),
      l: String(data.l), maxScore: String(data.maxScore),
    }
    changed()
    dirty.value = false
    switchTable('highSchools')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    operation.value = null
  }
}

async function submit(dryRun: boolean) {
  if (locked.value || (!dryRun && !validated.value)) return
  operation.value = dryRun ? 'validate' : 'save'
  error.value = ''
  try {
    const body = JSON.stringify(buildRequest(draft.value, rules.value))
    const init = { method: 'POST', headers: { 'Content-Type': 'application/json' }, body }
    if (dryRun) {
      validated.value = false
      savedVersion.value = null
      validation.value = null
      validation.value = await request<ValidationResponse>('/imports/validate', init)
      validated.value = validation.value.valid
    } else {
      savedVersion.value = await request<SavedVersion>('/imports', init)
      validated.value = false
      dirty.value = false
      emit('imported')
    }
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    operation.value = null
  }
}
</script>

<template>
  <section class="card manual-panel" aria-labelledby="manual-title">
    <h2 id="manual-title">手工录入与修改</h2>
    <p class="hint">可以从空白草稿开始录入，也可以载入已有版本后编辑。校验通过后保存数据版本，过往录取结果继续引用原版本。</p>
    <div class="toolbar source-toolbar">
      <label for="draft-source">已有数据版本</label>
      <select id="draft-source" v-model="selectedVersion" :disabled="locked">
        <option value="">请选择版本</option>
        <option v-for="dataset in props.datasets" :key="dataset.dataVersion" :value="dataset.dataVersion">
          {{ dataset.dataVersion.slice(0, 12) }} · {{ dataset.studentCount }} 名考生 · {{ dataset.createdAt }}
        </option>
      </select>
      <button class="secondary" type="button" :disabled="locked || !selectedVersion" @click="loadDraft">
        {{ operation === 'load' ? '正在载入…' : '载入为草稿' }}
      </button>
    </div>

    <fieldset :disabled="locked" class="rules">
      <legend>校验参数</legend>
      <p class="hint">载入已有版本时使用系统默认控制线及满分，按本次模拟规则确认后再校验。投档执行页另行设置运行参数。</p>
      <div class="field-grid">
        <label v-for="field in ruleFields" :key="field.key">
          {{ field.label }}
          <input v-model="rules[field.key]" :aria-label="field.label" inputmode="numeric" @input="changed">
        </label>
      </div>
    </fieldset>

    <nav class="tabs" aria-label="基础数据类别">
      <button
        v-for="key in keys" :key="key" type="button"
        :class="{ secondary: active !== key }" :aria-pressed="active === key" :disabled="locked"
        @click="switchTable(key)"
      >{{ tables[key].title }}（{{ draft[key].length }}）</button>
    </nav>
    <div class="toolbar table-toolbar">
      <label for="draft-filter">搜索</label>
      <input id="draft-filter" v-model="filter" :disabled="locked" placeholder="输入编号或名称等字段" @input="page = 1">
      <button type="button" :disabled="locked" @click="beginEdit(-1)">新增{{ tables[active].title }}</button>
    </div>

    <form v-if="editing !== null" class="editor" @submit.prevent="saveRow">
      <h3>{{ editing === -1 ? '新增' : '编辑' }}{{ tables[active].title }}</h3>
      <div class="field-grid">
        <label v-for="field in fields" :key="field.key">
          {{ field.label }}{{ field.optional ? '（可选）' : '' }}
          <select v-if="field.options" v-model="form[field.key]" :aria-label="field.label">
            <option v-for="option in field.options" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
          <select v-else-if="field.kind === 'boolean'" v-model="form[field.key]" :aria-label="field.label">
            <option value="false">否</option>
            <option value="true">是</option>
          </select>
          <input v-else v-model="form[field.key]" :aria-label="field.label"
            :maxlength="field.maxLength" :inputmode="field.kind === 'integer' ? 'numeric' : 'text'">
        </label>
      </div>
      <div class="toolbar">
        <button type="submit">保存本条记录</button>
        <button class="secondary" type="button" @click="editing = null; error = ''">取消</button>
      </div>
    </form>
    <p v-if="active === 'plans'" class="hint">
      每个高中填写总招生计划，第二批逐初中填写子计划。第一、二批填写控制线，第三、四批控制线留空。
    </p>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    <div class="table-container">
      <table>
        <caption>{{ tables[active].title }}草稿（{{ filteredRows.length }} 条）</caption>
        <thead>
          <tr><th v-for="field in fields" :key="field.key" scope="col">{{ field.label }}</th><th scope="col">操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="{ row, index } in visibleRows" :key="index">
            <td v-for="field in fields" :key="field.key">{{ display(row, field) }}</td>
            <td class="row-actions">
              <button class="secondary" type="button" :disabled="locked" @click="beginEdit(index)">编辑</button>
              <button class="secondary danger" type="button" :disabled="locked" @click="removeRow(index)">移除</button>
            </td>
          </tr>
          <tr v-if="!visibleRows.length"><td :colspan="fields.length + 1" class="hint">暂无匹配记录，可新增。</td></tr>
        </tbody>
      </table>
    </div>
    <div v-if="pages > 1" class="toolbar pagination">
      <button class="secondary" type="button" :disabled="locked || page <= 1" @click="page--">上一页</button>
      <span>{{ page }} / {{ pages }}</span>
      <button class="secondary" type="button" :disabled="locked || page >= pages" @click="page++">下一页</button>
    </div>

    <div class="toolbar submit-toolbar">
      <button class="secondary" type="button" :disabled="locked" @click="submit(true)">
        {{ operation === 'validate' ? '正在校验…' : '校验草稿' }}
      </button>
      <button type="button" :disabled="locked || !validated" @click="submit(false)">
        {{ operation === 'save' ? '正在保存…' : '保存数据版本' }}
      </button>
      <span class="hint">修改记录或参数后需要重新校验。</span>
    </div>
    <p v-if="validation" role="status" :class="validation.valid ? 'success' : 'error'">
      {{ validation.valid ? '草稿校验通过' : '草稿校验未通过' }} · 错误 {{ validation.errors.length }} · 警告 {{ validation.warnings.length }}
    </p>
    <div v-if="shownIssues.length" class="table-container issues">
      <table>
        <caption>校验问题（显示 {{ shownIssues.length }} / {{ issues.length }} 条）</caption>
        <thead><tr><th>级别</th><th>对象</th><th>编号</th><th>字段</th><th>原因</th></tr></thead>
        <tbody>
          <tr v-for="(issue, index) in shownIssues" :key="index">
            <td>{{ issue.severity === 'ERROR' ? '错误' : '警告' }}</td>
            <td>{{ issue.entityType }}</td><td>{{ issue.entityCode }}</td><td>{{ issue.field }}</td>
            <td><code>{{ issue.code }}</code> {{ issue.message }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-if="savedVersion" class="success version" role="status">
      {{ savedVersion.reused ? '已复用相同内容的数据版本' : '数据版本保存成功' }} · <code>{{ savedVersion.dataVersion }}</code>
    </p>
  </section>
</template>

<style scoped>
h2 { font-size: 18px; margin: 0 0 10px; }
h3 { font-size: 15px; margin: 0 0 12px; }
.hint { color: #475569; font-size: 13px; line-height: 1.6; }
.toolbar, .tabs { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; margin: 12px 0; }
.source-toolbar select { flex: 1; min-width: 180px; }
.rules, .editor { border: 1px solid #e2e8f0; border-radius: 8px; padding: 14px; min-width: 0; margin: 12px 0; }
.editor { background: #f8fafc; }
legend { font-weight: 600; padding: 0 6px; }
.field-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(155px, 1fr)); gap: 12px; }
.field-grid label { display: grid; gap: 6px; font-size: 13px; font-weight: 600; }
input, select { min-width: 0; max-width: 100%; padding: 8px; border: 1px solid #cbd5e1; border-radius: 6px; background: white; color: #1f2937; font: inherit; }
.tabs { padding-bottom: 10px; border-bottom: 1px solid #e2e8f0; }
.secondary:not(:disabled) { background: #e0eaff; color: #1e3a8a; }
.danger:not(:disabled) { background: #fee2e2; color: #991b1b; }
.table-toolbar button { margin-left: auto; }
.table-container { overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
caption { text-align: left; font-weight: 600; padding: 8px 0; }
th, td { padding: 8px; border-bottom: 1px solid #e2e8f0; text-align: left; vertical-align: middle; }
th { white-space: nowrap; background: #f8fafc; }
td { overflow-wrap: anywhere; }
.row-actions { white-space: nowrap; }
.row-actions button { font-size: 12px; padding: 6px 10px; margin-right: 4px; }
.submit-toolbar { border-top: 1px solid #e2e8f0; padding-top: 14px; }
.success, .error { border-radius: 8px; padding: 10px; font-size: 14px; }
.success { background: #ecfdf5; color: #14532d; }
.error { background: #fef2f2; color: #991b1b; }
.version { overflow-wrap: anywhere; }
</style>
