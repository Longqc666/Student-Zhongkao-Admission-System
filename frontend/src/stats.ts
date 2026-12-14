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

/** 按任务书梯度分档统计录取人数；低于 L 的分数单独归入"低于控制线"。
 *
 * 分档规则（任务书三.1）：第一档 ≥ G1，之后每档下降 Δ，最后一档截至 L。
 * 当 (G1 - L) 不能被 Δ 整除时，最后一档是截断档，下界固定为 L，
 * 例如 G1=712、Δ=40、L=492 时最后一档是 492–511，不能漏掉。
 * Δ ≤ 0 属于非法参数（V-02），此时直接返回空分档，交由页面提示，避免无界循环。
 */
export function distribution(
  scores: readonly number[],
  g1: number,
  delta: number,
  l: number,
): DistributionBand[] {
  if (!Number.isFinite(g1) || !Number.isFinite(delta) || !Number.isFinite(l) || delta <= 0) {
    return []
  }

  const bands: Array<DistributionBand & { lower: number }> = []
  let index = 0
  while (g1 - index * delta > l) {
    const lower = Math.max(g1 - index * delta, l)
    bands.push({ label: `第 ${index + 1} 梯度（≥ ${lower}）`, count: 0, lower })
    index += 1
    if (lower === l) break
  }
  // 截断档：最后一档下界还没到 L，补一档 492–511 这种不足 Δ 的区间
  if (bands.length && bands[bands.length - 1].lower > l) {
    bands.push({ label: `第 ${bands.length + 1} 梯度（≥ ${l}）`, count: 0, lower: l })
  }

  const result: DistributionBand[] = bands.map(({ label, count }) => ({ label, count }))
  result.push({ label: `低于 ${l}`, count: 0 })

  for (const score of scores) {
    if (score < l) {
      result[result.length - 1].count += 1
      continue
    }
    let target = 0
    for (let i = 0; i < bands.length; i += 1) {
      if (score >= bands[i].lower) {
        target = i
        break
      }
    }
    result[target].count += 1
  }
  return result
}

export function formatRate(rate: number | null): string {
  if (rate === null) return '不适用'
  return `${(rate * 100).toFixed(2)}%`
}
