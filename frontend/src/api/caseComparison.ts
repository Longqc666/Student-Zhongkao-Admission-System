import { request } from './client'
import { submitCsvImport } from '../csvImport'
import case1School from '../../../docs/testdata/S3_case1/school.csv?raw'
import case1Student from '../../../docs/testdata/S3_case1/student.csv?raw'
import case1Plan from '../../../docs/testdata/S3_case1/plan.csv?raw'
import case1Qualification from '../../../docs/testdata/S3_case1/qualification.csv?raw'
import case1Choice from '../../../docs/testdata/S3_case1/choice.csv?raw'
import case1AdjustedChoice from '../../../docs/testdata/S3_case1/choice-adjusted.csv?raw'
import case1RuleParam from '../../../docs/testdata/S3_case1/rule_param.csv?raw'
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

interface CaseInputs {
  school: string
  student: string
  plan: string
  qualification: string
  choice: string
  adjustedChoice: string
  ruleParam: string
}

const case1Inputs: CaseInputs = {
  school: case1School,
  student: case1Student,
  plan: case1Plan,
  qualification: case1Qualification,
  choice: case1Choice,
  adjustedChoice: case1AdjustedChoice,
  ruleParam: case1RuleParam,
}

const case2Inputs: CaseInputs = {
  school,
  student,
  plan,
  qualification,
  choice,
  adjustedChoice,
  ruleParam,
}

async function runCaseWith(inputs: CaseInputs, prefix: string, adjusted: boolean): Promise<CaseResult> {
  const payload = {
    'school.csv': inputs.school,
    'student.csv': inputs.student,
    'plan.csv': inputs.plan,
    'qualification.csv': inputs.qualification,
    'choice.csv': adjusted ? inputs.adjustedChoice : inputs.choice,
    'rule_param.csv': inputs.ruleParam,
  }
  const files = Object.entries(payload).map(([name, content]) =>
    new File([content], name, { type: 'text/csv' }),
  )
  const variant = adjusted ? 'adjusted' : 'original'
  const imported = await submitCsvImport(files, prefix + '-' + variant + '-' + Date.now(), false)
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

/** 案例一（#34）：第三批未录取，调整 S03 的第三批志愿后回到第三批。 */
export function runCaseOne(adjusted: boolean): Promise<CaseResult> {
  return runCaseWith(case1Inputs, 'case-s3-case1', adjusted)
}

/** 案例二（#35）：全批结束仍未录取。 */
export function runCase(adjusted: boolean): Promise<CaseResult> {
  return runCaseWith(case2Inputs, 'case-s3-case2', adjusted)
}
