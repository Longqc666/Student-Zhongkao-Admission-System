import { afterEach, describe, expect, it, vi } from 'vitest'
import { checkCsvFiles, csvFileNames, submitCsvImport } from './csvImport'

const sampleFiles = () => csvFileNames.map(name => new File(['header\n'], name, { type: 'text/csv' }))

afterEach(() => vi.unstubAllGlobals())

describe('CSV import', () => {
  it('accepts the six required files and reports missing, unexpected, duplicate and empty files', () => {
    expect(checkCsvFiles(sampleFiles())).toEqual([])
    const files = sampleFiles().slice(1)
    files.push(new File(['header'], 'STUDENT.CSV'), new File([], 'extra.csv'))

    const issues = checkCsvFiles(files)
    expect(issues).toHaveLength(4)
    expect(issues[0]).toContain('school.csv')
    expect(issues[1]).toContain('extra.csv')
    expect(issues[2]).toContain('student.csv')
    expect(issues[3]).toContain('extra.csv')
  })

  it('posts the exact CSV parts and preserves field locations on 200 and 422 failures', async () => {
    const files = sampleFiles()
    const issue = {
      fileName: 'plan.csv', row: 2, field: 'capacity', code: 'V-08', message: '第二批总额不一致',
    }
    const summary = { rows: 0, errors: 1, warnings: 0, wouldInsert: 0 }
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(Response.json({ success: false, dryRun: true, summary, errors: [issue] }))
      .mockResolvedValueOnce(Response.json(
        { success: false, dryRun: false, summary, errors: [issue] }, { status: 422 },
      ))
    vi.stubGlobal('fetch', fetchMock)

    for (const dryRun of [true, false]) {
      const result = await submitCsvImport(files, 'known-request', dryRun)
      expect(result.success).toBe(false)
      expect(result.errors).toEqual([issue])
    }

    expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/v1/imports/validate', '/api/v1/imports'])
    for (const [, request] of fetchMock.mock.calls) {
      expect(request.method).toBe('POST')
      expect(request.body.get('importRequestId')).toBe('known-request')
      expect(request.body.getAll('files[]').map((file: File) => file.name)).toEqual(csvFileNames)
    }
  })

  it('shows the upload limit when the server returns a non-JSON 413 response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('too large', { status: 413 })))
    await expect(submitCsvImport(sampleFiles(), 'known-request', true)).rejects.toThrow('上传大小限制')
  })

  it('requires a dataset ID before reporting a successful formal import', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json({
      success: true, dryRun: false, summary: { rows: 21, errors: 0, warnings: 0 }, errors: [],
    })))
    await expect(submitCsvImport(sampleFiles(), 'known-request', false)).rejects.toThrow('无法识别')
  })
})
