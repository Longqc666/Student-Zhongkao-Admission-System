import { describe, expect, it } from 'vitest'
import { escapeCell, toCsv, withBom } from './export'

describe('escapeCell', () => {
  it('普通值原样输出', () => {
    expect(escapeCell('P-A-甲')).toBe('P-A-甲')
    expect(escapeCell(690)).toBe('690')
  })

  it('空值输出空串', () => {
    expect(escapeCell(null)).toBe('')
    expect(escapeCell(undefined)).toBe('')
  })

  it('含逗号、引号、换行时加引号并转义', () => {
    expect(escapeCell('甲,乙')).toBe('"甲,乙"')
    expect(escapeCell('他说"好"')).toBe('"他说""好"""')
    expect(escapeCell('第一行\n第二行')).toBe('"第一行\n第二行"')
  })
})

describe('toCsv', () => {
  it('拼出表头与数据行', () => {
    const csv = toCsv(['计划', '录取', '最低分'], [
      ['P-A-甲', 3, 690],
      ['P-B-乙', 0, null],
    ])
    expect(csv.split('\r\n')).toEqual([
      '计划,录取,最低分',
      'P-A-甲,3,690',
      'P-B-乙,0,',
    ])
  })

  it('表头也做转义', () => {
    expect(toCsv(['a,b'], [])).toBe('"a,b"')
  })
})

describe('withBom', () => {
  it('加 UTF-8 BOM 以便 Excel 识别中文', () => {
    expect(withBom('甲')).toBe('\uFEFF甲')
  })
})
