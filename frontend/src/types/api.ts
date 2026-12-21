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

export interface RunView {
  runCode: string
  dataVersion: string
  year: number
  g1: number
  delta: number
  l: number
  maxScore: number
  totalBatches: number
  status: string
  currentBatch: number
  failureReason?: string
  createdAt: string
  completedAt?: string
}

export interface AdmissionView {
  studentId: number
  studentCode: string
  studentName: string
  planId: number
  planCode: string
  schoolCode: string
  schoolName: string
  batch: number
  seq: number
  orderNo: number
  score: number
  tieNo: number
}

export interface BalanceView {
  planId: number
  planCode: string
  batch: number
  schoolCode: string
  schoolName: string
  juniorCode?: string
  juniorName?: string
  initialQuota: number
  transferIn: number
  transferOut: number
  admitted: number
  remain: number
}

export interface TransferView {
  sourcePlanCode: string
  targetPlanCode: string
  sourceBatch: number
  qty: number
  idempotencyKey: string
  createdAt: string
}

export interface ReconcileResponse {
  clean: boolean
  issueCount: number
  issues: unknown[]
}

export interface CreateRunRequest {
  dataVersion: string
  year?: number
  g1?: number
  delta?: number
  l?: number
  maxScore?: number
  totalBatches?: number
  forceNew?: boolean
}

export interface StudentStatusView {
  studentCode: string
  name: string
  juniorCode: string
  totalScore: number
  tieNo: number
  admitted: boolean
  batch?: number | null
  schoolCode?: string | null
  schoolName?: string | null
  planCode?: string | null
  choiceSeq?: number | null
}

export interface StudentPageView {
  content: StudentStatusView[]
  page: number
  size: number
  filteredTotal: number
  totalStudents: number
  admittedCount: number
  unadmittedCount: number
}

export interface AdmissionLogView {
  batch: number
  choiceSeq?: number | null
  schoolCode?: string | null
  reasonCode: string
  remainBefore?: number | null
}
