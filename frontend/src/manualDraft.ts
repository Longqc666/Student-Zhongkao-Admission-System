export type DraftValue = string | number | boolean | null
export type DraftRow = Record<string, DraftValue>
export type TableKey = 'highSchools' | 'juniorSchools' | 'students' | 'plans' | 'qualifications' | 'volunteers'
export type DraftTables = Record<TableKey, DraftRow[]>
export type RuleKey = 'year' | 'g1' | 'delta' | 'l' | 'maxScore'
export type DraftRules = Record<RuleKey, string>

interface Option {
  value: string
  label: string
}

export interface DraftField {
  key: string
  label: string
  kind: 'text' | 'integer' | 'select' | 'boolean'
  optional?: boolean
  maxLength?: number
  options?: Option[]
}

const text = (key: string, label: string, maxLength: number, optional = false): DraftField =>
  ({ key, label, kind: 'text', optional, maxLength })
const integer = (key: string, label: string, optional = false): DraftField =>
  ({ key, label, kind: 'integer', optional })
const select = (key: string, label: string, options: Option[]): DraftField =>
  ({ key, label, kind: 'select', options })
const batches = [1, 2, 3, 4].map(batch => ({ value: String(batch), label: `第 ${batch} 批` }))

export const tables: Record<TableKey, { title: string; fields: DraftField[] }> = {
  highSchools: {
    title: '高中',
    fields: [
      text('code', '学校编号', 16), text('name', '学校名称', 64),
      select('admitBatch', '统招批次', batches.slice(2)), integer('totalPlan', '总招生计划'),
      { key: 'selfEnrollQualified', label: '自主招生资格', kind: 'boolean' },
    ],
  },
  juniorSchools: {
    title: '初中',
    fields: [text('code', '学校编号', 16), text('name', '学校名称', 64)],
  },
  students: {
    title: '考生',
    fields: [
      text('code', '考生编号', 16), text('name', '姓名', 32),
      text('juniorCode', '所属初中编号', 16), integer('totalScore', '总分'), integer('tieNo', '同分序号'),
    ],
  },
  plans: {
    title: '招生计划',
    fields: [
      text('code', '计划编号', 32), text('schoolCode', '高中编号', 16),
      select('batch', '批次', batches),
      select('category', '计划类别', [
        { value: 'SELF_ENROLL', label: '自主招生' },
        { value: 'QUOTA', label: '名额分配' },
        { value: 'UNIFIED', label: '统招' },
      ]),
      text('juniorCode', '初中编号（仅第二批）', 16, true),
      integer('initialQuota', '初始名额'), integer('controlLine', '计划控制线（第一、二批）', true),
    ],
  },
  qualifications: {
    title: '自主招生资格',
    fields: [text('schoolCode', '高中编号', 16), text('studentCode', '考生编号', 16), integer('examRank', '考核排名')],
  },
  volunteers: {
    title: '志愿',
    fields: [
      text('studentCode', '考生编号', 16), select('batch', '批次', batches),
      integer('seq', '志愿序号'), text('schoolCode', '目标高中编号', 16),
    ],
  },
}

export const ruleFields: { key: RuleKey; label: string }[] = [
  { key: 'year', label: '年度' }, { key: 'l', label: '最低控制线 L' },
  { key: 'g1', label: '第一梯度线 G1' }, { key: 'delta', label: '梯度间隔' },
  { key: 'maxScore', label: '满分' },
]

export function emptyTables(): DraftTables {
  return { highSchools: [], juniorSchools: [], students: [], plans: [], qualifications: [], volunteers: [] }
}

export function defaultRules(): DraftRules {
  return { year: '2026', l: '600', g1: '720', delta: '40', maxScore: '810' }
}

export function parseInteger(value: string, label: string): number {
  const number = Number(value)
  if (!/^-?\d+$/.test(value) || !Number.isInteger(number) || number < -2147483648 || number > 2147483647) {
    throw new Error(`${label}必须为整数`)
  }
  return number
}

export function makeRow(key: TableKey, form: Record<string, string>): DraftRow {
  const row: DraftRow = {}
  for (const field of tables[key].fields) {
    const value = (form[field.key] ?? '').trim()
    if (!value) {
      if (!field.optional) throw new Error(`请填写${field.label}`)
      row[field.key] = null
    } else if (field.kind === 'integer') {
      row[field.key] = parseInteger(value, field.label)
    } else if (field.kind === 'boolean') {
      row[field.key] = value === 'true'
    } else {
      if (field.maxLength && Array.from(value).length > field.maxLength) {
        throw new Error(`${field.label}最多 ${field.maxLength} 个字符`)
      }
      row[field.key] = field.kind === 'select' && field.key.match(/^(batch|admitBatch)$/) ? Number(value) : value
    }
  }
  if (key === 'highSchools') row.type = 'SENIOR'
  if (key === 'qualifications') row.qualified = true
  return row
}

export function buildRequest(draft: DraftTables, rules: DraftRules) {
  const year = parseInteger(rules.year, '年度')
  const params = {
    year,
    g1: parseInteger(rules.g1, '第一梯度线'),
    delta: parseInteger(rules.delta, '梯度间隔'),
    l: parseInteger(rules.l, '最低控制线'),
    maxScore: parseInteger(rules.maxScore, '满分'),
  }
  if (year < 1 || year > 9999) throw new Error('年度必须在 1～9999 之间')
  if (params.maxScore > 65535) throw new Error('满分不能超过 65535')
  return {
    source: 'MANUAL', ...params, ...draft,
    plans: draft.plans.map(row => ({ ...row, year })),
    volunteers: draft.volunteers.map(row => ({ ...row, year })),
  }
}

export type DraftResponse = DraftTables & Record<RuleKey, number>
