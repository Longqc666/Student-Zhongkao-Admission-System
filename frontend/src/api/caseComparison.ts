import { request } from './client'
import { submitCsvImport } from '../csvImport'
import school from '../../../docs/testdata/S3_case2/school.csv?raw'
import student from '../../../docs/testdata/S3_case2/student.csv?raw'
import plan from '../../../docs/testdata/S3_case2/plan.csv?raw'
import qualification from '../../../docs/testdata/S3_case2/qualification.csv?raw'
import choice from '../../../docs/testdata/S3_case2/choice.csv?raw'
import adjustedChoice from '../../../docs/testdata/S3_case2/choice-adjusted.csv?raw'
import ruleParam from '../../../docs/testdata/S3_case2/rule_param.csv?raw'

interface Run {
  runCode: string
  status: string
  currentBatch: number
}

interface Admission {
  studentCode: string
  schoolCode: string
  schoolName: string
  batch: number
  seq: number
  score: number
}

interface AdmissionLog {
  batch: number
  choiceSeq?: number
  schoolCode?: string
  reasonCode: string
}

export interface CaseResult {
  runCode: string
  outcome?: Admission
  logs: AdmissionLog[]
  competitors: Admission[]
}

const jsonHeaders = { 'Content-Type': 'application/json' }
const targetStudent = 'S03'

export async function runCase(adjusted: boolean): Promise<CaseResult> {
  const inputs = {
    'school.csv': school,
    'student.csv': student,
    'plan.csv': plan,
    'qualification.csv': qualification,
    'choice.csv': adjusted ? adjustedChoice : choice,
    'rule_param.csv': ruleParam,
  }
  const files = Object.entries(inputs).map(([name, content]) =>
    new File([content], name, { type: 'text/csv' }),
  )
  const variant = adjusted ? 'adjusted' : 'original'
  const imported = await submitCsvImport(files, 'case-s3-' + variant + '-' + Date.now(), false)
  if (!imported.success || !imported.datasetId) {
    throw new Error(imported.errors[0]?.message ?? '案例数据导入失败。')
  }

  const created = await request<Run>('/runs', {
    method: 'POST',
    headers: jsonHeaders,
    body: JSON.stringify({
      dataVersion: imported.datasetId, year: 2026, g1: 720, delta: 40,
      l: 600, maxScore: 810, totalBatches: 4, forceNew: true,
    }),
  })
  const path = '/runs/' + encodeURIComponent(created.runCode)
  const executed = await request<Run>(path + '/execute', {
    method: 'POST', headers: jsonHeaders, body: JSON.stringify({ batch: 'all' }),
  })
  if (executed.status !== 'COMPLETED' || executed.currentBatch !== 4) {
    throw new Error('运行 ' + created.runCode + ' 未通过四批投档和对账。')
  }

  const [admissions, logs] = await Promise.all([
    request<Admission[]>(path + '/admissions'),
    request<AdmissionLog[]>(path + '/students/' + targetStudent + '/admission-logs'),
  ])
  return {
    runCode: created.runCode,
    outcome: admissions.find(row => row.studentCode === targetStudent),
    logs,
    competitors: admissions.filter(row => row.batch === 3 && row.schoolCode === 'A'),
  }
}
