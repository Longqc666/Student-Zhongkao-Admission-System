import type { AdmissionView, BalanceView } from './types/api'

export interface PlanStat {
  planCode: string
  schoolCode: string
  schoolName: string
  batch: number
  quota: number
  admittedCount: number
  /** 最低录取分；无人录取时为空，界面必须显示"无"。 */
  minScore: number | null
  /** 末位考生 = 按本计划录取顺序最后一位；无人录取时为空。 */
  lastStudent: AdmissionView | null
}

export interface DistributionBand {
  label: string
  count: number
}

export interface RunSummary {
  admittedCount: number
  unadmittedCount: number
  planCount: number
  totalQuota: number
  completionRate: number | null
  plans: PlanStat[]
  distribution: DistributionBand[]
}

export function summarize(
  admissions: readonly AdmissionView[],
  balances: readonly BalanceView[],
  g1: number,
  delta: number,
  l: number,
): RunSummary {
  const byPlan = new Map<string, AdmissionView[]>()
  for (const admission of admissions) {
    const list = byPlan.get(admission.planCode) ?? []
    list.push(admission)
    byPlan.set(admission.planCode, list)
  }

  const plans: PlanStat[] = balances.map((balance) => {
    const records = [...(byPlan.get(balance.planCode) ?? [])]
      .sort((a, b) => a.orderNo - b.orderNo)
    const scores = records.map((record) => record.score)
    return {
      planCode: balance.planCode,
      schoolCode: balance.schoolCode,
      schoolName: balance.schoolName,
      batch: balance.batch,
      quota: balance.initialQuota + balance.transferIn - balance.transferOut,
      admittedCount: records.length,
      minScore: scores.length ? Math.min(...scores) : null,
      lastStudent: records.length ? records[records.length - 1] : null,
    }
  })

  const totalQuota = plans.reduce((sum, plan) => sum + plan.quota, 0)
  const admittedCount = plans.reduce((sum, plan) => sum + plan.admittedCount, 0)

  return {
    admittedCount,
    unadmittedCount: Math.max(totalQuota - admittedCount, 0),
    planCount: plans.length,
    totalQuota,
    completionRate: totalQuota === 0 ? null : admittedCount / totalQuota,
    plans,
    distribution: distribution(admissions.map((a) => a.score), g1, delta, l),
  }
}

/** 按任务书梯度分档统计录取人数；低于 L 的分数单独归入"低于控制线"。 */
export function distribution(
  scores: readonly number[],
  g1: number,
  delta: number,
  l: number,
): DistributionBand[] {
  const bands: DistributionBand[] = []
  let line = g1
  let index = 1
  while (line >= l) {
    bands.push({ label: `第 ${index} 梯度（≥ ${line}）`, count: 0 })
    line -= delta
    index += 1
  }
  bands.push({ label: `低于 ${l}`, count: 0 })

  for (const score of scores) {
    if (score < l) {
      bands[bands.length - 1].count += 1
      continue
    }
    const bandIndex = score >= g1 ? 0 : Math.ceil((g1 - score) / delta)
    const target = Math.min(bandIndex, bands.length - 2)
    bands[target].count += 1
  }
  return bands
}

export function formatRate(rate: number | null): string {
  if (rate === null) return '不适用'
  return `${(rate * 100).toFixed(2)}%`
}
