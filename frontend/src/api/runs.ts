import { request } from './client'
import type {
  AdmissionView,
  BalanceView,
  CreateRunRequest,
  ReconcileResponse,
  RunView,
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
  balances: (runCode: string) => request<BalanceView[]>(`/runs/${encodeURIComponent(runCode)}/balances`),
  transfers: (runCode: string) => request<TransferView[]>(`/runs/${encodeURIComponent(runCode)}/transfers`),
  reconcile: (runCode: string) => request<ReconcileResponse>(`/runs/${encodeURIComponent(runCode)}/reconcile`),
}
