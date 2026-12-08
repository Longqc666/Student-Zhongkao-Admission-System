/** 与后端 DTO 对齐的共享类型，页面不要再各自声明一份。 */

export interface Health {
  status: string
  service: string
  version: string
}

export interface Dataset {
  dataVersion: string
  source: string
  studentCount: number
  highSchoolCount: number
  planCount: number
  createdAt: string
}

export interface ImportIssue {
  fileName?: string
  row?: number
  field?: string
  code?: string
  severity?: string
  message: string
  recordKey?: string
}

export interface ImportSummary {
  rows: number
  errors: number
  warnings: number
  wouldInsert: number
  /** 后端若截断错误明细，用它显示"共 N 条"；缺省时前端退回 errors.length。 */
  errorTotal?: number
}

export interface ImportResult {
  success: boolean
  dryRun: boolean
  datasetId?: string
  summary: ImportSummary
  errors: ImportIssue[]
}
