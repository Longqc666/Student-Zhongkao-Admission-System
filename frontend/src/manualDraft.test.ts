import { describe, expect, it } from 'vitest'
import { buildRequest, defaultRules, emptyTables, makeRow } from './manualDraft'

describe('manual data draft', () => {
  it('creates the existing JSON import format, preserving zero capacities and optional fields', () => {
    const draft = emptyTables()
    draft.highSchools.push(makeRow('highSchools', {
      code: 'H-1', name: '高中', admitBatch: '4', totalPlan: '0', selfEnrollQualified: 'false',
    }))
    draft.plans.push(makeRow('plans', {
      code: 'P-1', schoolCode: 'H-1', batch: '4', category: 'UNIFIED',
      juniorCode: '', initialQuota: '0', controlLine: '',
    }))
    const payload = buildRequest(draft, { ...defaultRules(), year: '2027' })
    expect(payload.highSchools[0]).toEqual({
      code: 'H-1', name: '高中', admitBatch: 4, totalPlan: 0, selfEnrollQualified: false, type: 'SENIOR',
    })
    expect(payload.plans[0]).toEqual({
      code: 'P-1', schoolCode: 'H-1', batch: 4, category: 'UNIFIED',
      juniorCode: null, initialQuota: 0, controlLine: null, year: 2027,
    })
  })

  it('rejects missing or fractional scores before submission', () => {
    const student = { code: 'C1', name: '考生', juniorCode: 'J1', tieNo: '1' }
    expect(() => makeRow('students', { ...student, totalScore: '' })).toThrow('总分')
    expect(() => makeRow('students', { ...student, totalScore: '670.5' })).toThrow('整数')
  })
})
