import { describe, expect, it } from 'vitest'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import CaseView from './views/CaseView.vue'

describe('CaseView', () => {
  it('offers both slip cases and starts on case one', async () => {
    const html = await renderToString(createSSRApp(CaseView))
    expect(html).toContain('第三批滑档对照')
    expect(html).toContain('案例一：某批次未录取')
    expect(html).toContain('案例二：全部批次未录取')
    expect(html).toContain('运行两组对照')
  })
})
