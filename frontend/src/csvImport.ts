import { apiBase } from './api/client'

export const csvFileNames = [
  'school.csv', 'student.csv', 'plan.csv', 'qualification.csv', 'choice.csv', 'rule_param.csv',
]

export interface ImportIssue {
  fileName?: string
  row?: number
  field?: string
  code?: string
  severity?: string
  message: string
  recordKey?: string
}

export interface ImportResult {
  success: boolean
  dryRun: boolean
  datasetId?: string
  summary: {
    rows: number
    errors: number
    warnings: number
    wouldInsert: number
  }
  errors: ImportIssue[]
}

export function checkCsvFiles(files: File[]): string[] {
  const names = files.map(file => file.name.toLowerCase())
  const missing = csvFileNames.filter(name => !names.includes(name))
  const unexpected = files.filter(file => !csvFileNames.includes(file.name.toLowerCase()))
  const duplicate = [...new Set(names.filter((name, index) => names.indexOf(name) !== index))]
  const empty = files.filter(file => file.size === 0)
  return [
    ...(missing.length ? [`缺少文件 ${missing.join('、')}`] : []),
    ...(unexpected.length ? [`不支持的文件 ${unexpected.map(file => file.name).join('、')}`] : []),
    ...(duplicate.length ? [`文件名重复 ${duplicate.join('、')}`] : []),
    ...(empty.length ? [`文件内容为空 ${empty.map(file => file.name).join('、')}`] : []),
  ]
}

export async function submitCsvImport(
  files: File[], requestId: string, dryRun: boolean,
): Promise<ImportResult> {
  const form = new FormData()
  form.append('importRequestId', requestId)
  for (const file of files) form.append('files[]', file)

  const endpoint = dryRun ? `${apiBase}/imports/validate` : `${apiBase}/imports`
  const response = await fetch(endpoint, { method: 'POST', body: form })
  const payload = await response.json().catch(() => null)

  if (response.status === 413) {
    throw new Error('文件超出后端上传大小限制，请缩小数据规模或调整服务配置。')
  }
  if (!response.ok && response.status !== 422) {
    throw new Error(payload?.message || `导入请求失败（HTTP ${response.status}）。`)
  }
  if (
    payload?.dryRun !== dryRun || typeof payload.success !== 'boolean'
    || !payload.summary || !Array.isArray(payload.errors)
    || (payload.success && (!response.ok || (!dryRun && typeof payload.datasetId !== 'string')))
  ) {
    throw new Error('后端返回了无法识别的导入结果。')
  }
  return payload
}
