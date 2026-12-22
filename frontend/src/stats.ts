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
  lastStudent: Pick<AdmissionView, 'studentCode' | 'score' | 'seq' | 'tieNo'> | null
}

export interface RunStatistics {
  totalStudents: number
  plans: PlanStat[]
  scores: Array<{ score: number; count: number }>
}

export interface DistributionBand {
  label: string
  count: number
}

export interface SchoolStat {
  schoolCode: string
  schoolName: string
  planCount: number
  quota: number
  admittedCount: number
  completionRate: number | null
  batches: number[]
}

export interface RunSummary {
  admittedCount: number
  /** 实际未录取人数 = 考生总数 - 已录取人数；缺考生总数时为 null。 */
  unadmittedCount: number | null
  /** 剩余名额 = 有效名额 - 已录取人数；与未录取人数是两个不同的量。 */
  remainingQuota: number
  totalStudents: number | null
  planCount: number
  totalQuota: number
  completionRate: number | null
  plans: PlanStat[]
  /** 学校层面的汇总（跨计划、跨批次合计）；与计划级统计分开展示。 */
  schools: SchoolStat[]
  distribution: DistributionBand[]
}

/** 按学校汇总计划级统计：计划数、有效名额、录取人数、完成率与涉及批次。 */
export function summarizeSchools(plans: readonly PlanStat[]): SchoolStat[] {
  const map = new Map<string, SchoolStat>()
  for (const plan of plans) {
    let school = map.get(plan.schoolCode)
    if (!school) {
      school = {
        schoolCode: plan.schoolCode,
        schoolName: plan.schoolName,
        planCount: 0,
        quota: 0,
        admittedCount: 0,
        completionRate: null,
        batches: [],
      }
      map.set(plan.schoolCode, school)
    }
    school.planCount += 1
    school.quota += plan.quota
    school.admittedCount += plan.admittedCount
    if (!school.batches.includes(plan.batch)) school.batches.push(plan.batch)
  }
  return [...map.values()].map((school) => ({
    ...school,
    batches: [...school.batches].sort((a, b) => a - b),
    completionRate: school.quota === 0 ? null : school.admittedCount / school.quota,
  }))
}

export function summarize(
  admissions: readonly AdmissionView[],
  balances: readonly BalanceView[],
  g1: number,
  delta: number,
  l: number,
  totalStudents: number | null = null,
): RunSummary {
  // 一次遍历得出每个计划的录取数、最低分和末位考生（按录取顺序号最大者），
  // 不按计划复制数组再排序；15 万规模下避免反复分配与 Math.min(...大数组)。
  const byPlan = new Map<string, {
    count: number
    minScore: number | null
    lastStudent: AdmissionView | null
  }>()
  for (const admission of admissions) {
    let group = byPlan.get(admission.planCode)
    if (!group) {
      group = { count: 0, minScore: null, lastStudent: null }
      byPlan.set(admission.planCode, group)
    }
    group.count += 1
    if (group.minScore === null || admission.score < group.minScore) group.minScore = admission.score
    if (group.lastStudent === null || admission.orderNo >= group.lastStudent.orderNo) {
      group.lastStudent = admission
    }
  }

  const plans: PlanStat[] = balances.map((balance) => {
    const group = byPlan.get(balance.planCode)
    return {
      planCode: balance.planCode,
      schoolCode: balance.schoolCode,
      schoolName: balance.schoolName,
      batch: balance.batch,
      quota: balance.initialQuota + balance.transferIn - balance.transferOut,
      admittedCount: group?.count ?? 0,
      minScore: group?.minScore ?? null,
      lastStudent: group?.lastStudent ?? null,
    }
  })

  const admittedCount = new Set(admissions.map((admission) => admission.studentId)).size
  return makeSummary(plans, admittedCount, totalStudents, distribution(admissions.map((a) => a.score), g1, delta, l))
}

export function summarizeStatistics(statistics: RunStatistics, g1: number, delta: number, l: number): RunSummary {
  const admittedCount = statistics.scores.reduce((sum, row) => sum + row.count, 0)
  const bands = distributionCounts(statistics.scores, g1, delta, l)
  return makeSummary(statistics.plans, admittedCount, statistics.totalStudents, bands)
}

function makeSummary(
  plans: PlanStat[],
  admittedCount: number,
  totalStudents: number | null,
  bands: DistributionBand[],
): RunSummary {
  const totalQuota = plans.reduce((sum, plan) => sum + plan.quota, 0)
  const remainingQuota = Math.max(totalQuota - admittedCount, 0)

  return {
    admittedCount,
    unadmittedCount: totalStudents === null ? null : Math.max(totalStudents - admittedCount, 0),
    remainingQuota,
    totalStudents,
    planCount: plans.length,
    totalQuota,
    completionRate: totalQuota === 0 ? null : admittedCount / totalQuota,
    plans,
    schools: summarizeSchools(plans),
    distribution: bands,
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
  return distributionCounts(scores.map((score) => ({ score, count: 1 })), g1, delta, l)
}

function distributionCounts(
  scores: readonly { score: number; count: number }[],
  g1: number,
  delta: number,
  l: number,
): DistributionBand[] {
  if (!Number.isFinite(g1) || !Number.isFinite(delta) || !Number.isFinite(l) || delta <= 0) {
    return []
  }
  if (g1 < l) return []

  // 第一档固定 ≥ G1；即使 G1 == L（只有一个梯度），也必须生成这一档，
  // 否则所有 ≥ L 的分数会被错误地算进"低于控制线"。
  const bands: Array<DistributionBand & { lower: number }> = [
    { label: `第 1 梯度（≥ ${g1}）`, count: 0, lower: g1 },
  ]
  let step = 1
  while (bands[bands.length - 1].lower > l) {
    const lower = Math.max(g1 - step * delta, l)
    bands.push({ label: `第 ${step + 1} 梯度（≥ ${lower}）`, count: 0, lower })
    step += 1
  }

  const result: DistributionBand[] = bands.map(({ label, count }) => ({ label, count }))
  result.push({ label: `低于 ${l}`, count: 0 })

  for (const { score, count } of scores) {
    if (score < l) {
      result[result.length - 1].count += count
      continue
    }
    let target = 0
    for (let i = 0; i < bands.length; i += 1) {
      if (score >= bands[i].lower) {
        target = i
        break
      }
    }
    result[target].count += count
  }
  return result
}

export function formatRate(rate: number | null): string {
  if (rate === null) return '不适用'
  return `${(rate * 100).toFixed(2)}%`
}
