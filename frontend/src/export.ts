/** CSV 导出工具：转义、BOM、浏览器下载。纯函数部分单独可测。 */

export type CsvCell = string | number | null | undefined

export function escapeCell(value: CsvCell): string {
  if (value === null || value === undefined) return ''
  const text = String(value)
  if (/[",\r\n]/.test(text)) {
    return `"${text.replace(/"/g, '""')}"`
  }
  return text
}

export function toCsv(header: readonly string[], rows: readonly (readonly CsvCell[])[]): string {
  const lines = [header.map(escapeCell).join(',')]
  for (const row of rows) lines.push(row.map(escapeCell).join(','))
  return lines.join('\r\n')
}

/** 加 BOM，避免 Excel 打开中文乱码。 */
export function withBom(csv: string): string {
  return `\uFEFF${csv}`
}

export function downloadCsv(filename: string, csv: string): void {
  const blob = new Blob([withBom(csv)], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)
}
