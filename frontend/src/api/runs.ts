import { request } from './client'
import type { RunStatistics } from '../stats'
import type {
  AdmissionLogView,
  AdmissionView,
  BalanceView,
  CreateRunRequest,
  ReconcileResponse,
  RunView,
  StudentPageView,
  StudentStatusView,
  TransferView,
} from '../types/api'

export const runs = {
  create: (body: CreateRunRequest) => request<RunView>('/runs', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }),
  get: (runCode: string) => request<RunView>(`/runs/${encodeURIComponent(runCode)}`),
  execute: (runCode: string, batch: string) => request<RunView>(
    `/runs/${encodeURIComponent(runCode)}/execute`,
    {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ batch }),
    },
  ),
  admissions: (runCode: string, batch?: number) => {
    const suffix = batch ? `?batch=${batch}` : ''
    return request<AdmissionView[]>(`/runs/${encodeURIComponent(runCode)}/admissions${suffix}`)
  },
  students: (runCode: string) => request<StudentStatusView[]>(`/runs/${encodeURIComponent(runCode)}/students`),
  statistics: (runCode: string) => request<RunStatistics>(`/runs/${encodeURIComponent(runCode)}/statistics`),
  studentsPage: (runCode: string, query: {
    page: number
    size: number
    keyword: string
    batch: string
  }, signal?: AbortSignal) => {
    const params = new URLSearchParams({
      page: String(query.page),
      size: String(query.size),
      keyword: query.keyword,
      batch: query.batch,
    })
    return request<StudentPageView>(
      `/runs/${encodeURIComponent(runCode)}/students/page?${params.toString()}`,
      { signal },
    )
  },
  admissionLogs: (runCode: string, studentCode: string) => request<AdmissionLogView[]>(
    `/runs/${encodeURIComponent(runCode)}/students/${encodeURIComponent(studentCode)}/admission-logs`,
  ),
  balances: (runCode: string) => request<BalanceView[]>(`/runs/${encodeURIComponent(runCode)}/balances`),
  transfers: (runCode: string) => request<TransferView[]>(`/runs/${encodeURIComponent(runCode)}/transfers`),
  reconcile: (runCode: string) => request<ReconcileResponse>(`/runs/${encodeURIComponent(runCode)}/reconcile`),
}
