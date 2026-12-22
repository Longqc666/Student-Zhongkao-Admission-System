import { describe, expect, it } from 'vitest'
import type { AdmissionView, BalanceView } from './types/api'
import { distribution, formatRate, summarize, summarizeSchools, summarizeStatistics } from './stats'

const admission = (over: Partial<AdmissionView>): AdmissionView => ({
  studentId: 1,
  studentCode: 'C01',
  studentName: '甲',
  planId: 200,
  planCode: 'P-A-甲',
  schoolCode: 'S-A',
  schoolName: 'A 中学',
  batch: 2,
  seq: 1,
  orderNo: 1,
  score: 690,
  tieNo: 1,
  ...over,
})

const balance = (over: Partial<BalanceView>): BalanceView => ({
  planId: 200,
  planCode: 'P-A-甲',
  batch: 2,
  schoolCode: 'S-A',
  schoolName: 'A 中学',
  initialQuota: 3,
  transferIn: 0,
  transferOut: 0,
  admitted: 0,
  remain: 3,
  ...over,
})

describe('summarize', () => {
  it('按计划算录取数、最低分与末位考生', () => {
    const admissions = [
      admission({ studentCode: 'C01', orderNo: 1, score: 735, seq: 1 }),
      admission({ studentCode: 'C03', orderNo: 2, score: 718, seq: 1 }),
      admission({ studentCode: 'C07', orderNo: 3, score: 690, seq: 1 }),
    ]
    const summary = summarize(admissions, [balance({ admitted: 3, remain: 0 })], 720, 40, 600)

    expect(summary.plans).toHaveLength(1)
    const plan = summary.plans[0]
    expect(plan.admittedCount).toBe(3)
    expect(plan.minScore).toBe(690)
    expect(plan.lastStudent?.studentCode).toBe('C07')
    expect(plan.quota).toBe(3)
  })

  it('无人录取时最低分与末位考生为空，完成率为 0', () => {
    const summary = summarize([], [balance({ initialQuota: 2, remain: 2 })], 720, 40, 600)

    expect(summary.plans[0].minScore).toBeNull()
    expect(summary.plans[0].lastStudent).toBeNull()
    expect(summary.completionRate).toBe(0)
    expect(formatRate(summary.completionRate)).toBe('0.00%')
  })

  it('有效名额为 0 时完成率不适用', () => {
    const summary = summarize([], [balance({ initialQuota: 0, remain: 0 })], 720, 40, 600)
    expect(summary.completionRate).toBeNull()
    expect(formatRate(summary.completionRate)).toBe('不适用')
  })

  it('有效名额计入转入与转出', () => {
    const summary = summarize([], [balance({ initialQuota: 4, transferIn: 1, remain: 5 })], 720, 40, 600)
    expect(summary.plans[0].quota).toBe(5)
    expect(summary.totalQuota).toBe(5)
  })
})

describe('distribution', () => {
  it('按梯度分档统计录取人数', () => {
    const bands = distribution([735, 690, 690, 645, 638], 720, 40, 600)
    const counts = Object.fromEntries(bands.map((band) => [band.label, band.count]))

    expect(counts['第 1 梯度（≥ 720）']).toBe(1)
    expect(counts['第 2 梯度（≥ 680）']).toBe(2)
    expect(counts['第 3 梯度（≥ 640）']).toBe(1)
    expect(counts['第 4 梯度（≥ 600）']).toBe(1)
    expect(counts['低于 600']).toBe(0)
  })

  it('低于控制线的分数单独归入最后一档', () => {
    const bands = distribution([599], 720, 40, 600)
    expect(bands[bands.length - 1]).toEqual({ label: '低于 600', count: 1 })
  })
})

describe('distribution 参数与截断档', () => {
  it('G1 与 L 不能被 Δ 整除时补一个截断档', () => {
    const bands = distribution([500, 495, 480], 712, 40, 492)
    const labels = bands.map((band) => band.label)

    expect(labels).toContain('第 1 梯度（≥ 712）')
    expect(labels).toContain('第 6 梯度（≥ 512）')
    expect(labels).toContain('第 7 梯度（≥ 492）')
    expect(labels[labels.length - 1]).toBe('低于 492')

    const counts = Object.fromEntries(bands.map((band) => [band.label, band.count]))
    expect(counts['第 7 梯度（≥ 492）']).toBe(2)
    expect(counts['低于 492']).toBe(1)
  })

  it('Δ 为 0 或负数时返回空分档，不进入无界循环', () => {
    expect(distribution([700], 720, 0, 600)).toEqual([])
    expect(distribution([700], 720, -40, 600)).toEqual([])
  })
})

describe('distribution 边界 G1 = L', () => {
  it('G1 等于 L 时仍生成第一档，分数不会落进"低于控制线"', () => {
    const bands = distribution([600, 650, 599], 600, 40, 600)
    expect(bands).toHaveLength(2)
    expect(bands[0].label).toBe('第 1 梯度（≥ 600）')
    expect(bands[0].count).toBe(2)
    expect(bands[1]).toEqual({ label: '低于 600', count: 1 })
  })

  it('G1 小于 L 时返回空分档', () => {
    expect(distribution([600], 500, 40, 600)).toEqual([])
  })
})

describe('未录取人数与剩余名额', () => {
  it('未录取人数按考生总数算，剩余名额按有效名额算，二者分开', () => {
    const admissions = [
      admission({ studentId: 1, studentCode: 'C01', orderNo: 1 }),
      admission({ studentId: 2, studentCode: 'C02', orderNo: 2 }),
    ]
    const summary = summarize(
      admissions, [balance({ initialQuota: 5, admitted: 2, remain: 3 })], 720, 40, 600, 17,
    )
    expect(summary.admittedCount).toBe(2)
    expect(summary.unadmittedCount).toBe(15)
    expect(summary.remainingQuota).toBe(3)
    expect(summary.totalStudents).toBe(17)
  })

  it('未提供考生总数时未录取人数为 null，剩余名额仍可算', () => {
    const summary = summarize([], [balance({ initialQuota: 2, remain: 2 })], 720, 40, 600)
    expect(summary.unadmittedCount).toBeNull()
    expect(summary.remainingQuota).toBe(2)
  })

  it('同一考生重复出现只计一次录取', () => {
    const admissions = [
      admission({ studentId: 1, orderNo: 1 }),
      admission({ studentId: 1, orderNo: 2 }),
    ]
    const summary = summarize(admissions, [balance({ initialQuota: 1, admitted: 2, remain: 0 })], 720, 40, 600, 1)
    expect(summary.admittedCount).toBe(1)
    expect(summary.unadmittedCount).toBe(0)
  })
})

describe('末位考生同分序号', () => {
  it('PlanStat 的末位考生保留 tieNo 供页面与 CSV 使用', () => {
    const summary = summarize(
      [admission({ studentId: 1, orderNo: 1, score: 690, tieNo: 2 })],
      [balance({ initialQuota: 1, admitted: 1, remain: 0 })], 720, 40, 600, 1,
    )
    expect(summary.plans[0].lastStudent?.tieNo).toBe(2)
  })
})

describe('summarizeSchools', () => {
  it('按学校汇总跨计划、跨批次的有效名额与录取人数', () => {
    const balances = [
      balance({ planId: 200, planCode: 'P-A-1', schoolCode: 'S-A', schoolName: 'A 中学', batch: 1, initialQuota: 1, admitted: 1, remain: 0 }),
      balance({ planId: 201, planCode: 'P-A-2', schoolCode: 'S-A', schoolName: 'A 中学', batch: 2, initialQuota: 2, admitted: 1, remain: 1 }),
      balance({ planId: 202, planCode: 'P-B-4', schoolCode: 'S-B', schoolName: 'B 中学', batch: 4, initialQuota: 3, admitted: 0, remain: 3 }),
    ]
    const admissions = [
      admission({ studentId: 1, planId: 200, planCode: 'P-A-1', batch: 1 }),
      admission({ studentId: 2, planId: 201, planCode: 'P-A-2', batch: 2, seq: 2 }),
    ]
    const summary = summarize(admissions, balances, 720, 40, 600, 4)

    expect(summary.schools).toHaveLength(2)
    const a = summary.schools.find((school) => school.schoolCode === 'S-A')!
    expect(a.planCount).toBe(2)
    expect(a.quota).toBe(3)
    expect(a.admittedCount).toBe(2)
    expect(a.completionRate).toBeCloseTo(2 / 3)
    expect(a.batches).toEqual([1, 2])

    const b = summary.schools.find((school) => school.schoolCode === 'S-B')!
    expect(b.planCount).toBe(1)
    expect(b.admittedCount).toBe(0)
    expect(b.completionRate).toBe(0)
  })

  it('学校总名额为 0 时完成率不适用', () => {
    const plans = [{
      planCode: 'P-Z', schoolCode: 'S-Z', schoolName: 'Z 中学', batch: 3, quota: 0,
      admittedCount: 0, minScore: null, lastStudent: null,
    }]
    const schools = summarizeSchools(plans)
    expect(schools[0].completionRate).toBeNull()
  })
})
describe('database statistics', () => {
  it('places every recorded student in the right band using the score counts', () => {
    const summary = summarizeStatistics({
      totalStudents: 10,
      plans: [{
        planCode: 'P3', schoolCode: 'H-01', schoolName: '示例高中', batch: 3,
        quota: 7, admittedCount: 6, minScore: 645,
        lastStudent: { studentCode: 'C11', score: 675, seq: 2, tieNo: 1 },
      }],
      scores: [{ score: 720, count: 3 }, { score: 675, count: 2 }, { score: 645, count: 1 }],
    }, 720, 40, 600)

    expect(summary.admittedCount).toBe(6)
    expect(summary.unadmittedCount).toBe(4)
    expect(summary.remainingQuota).toBe(1)
    expect(summary.distribution.map((band) => band.count)).toEqual([3, 0, 3, 0, 0])
    expect(summary.plans[0].minScore).toBe(645)
    expect(summary.plans[0].lastStudent?.score).toBe(675)
  })
})
