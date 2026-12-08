import { describe, expect, it } from 'vitest'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import { createMemoryHistory, createRouter } from 'vue-router'
import App from './App.vue'
import { routes } from './router/routes'

async function render(path: string): Promise<string> {
  const router = createRouter({ history: createMemoryHistory(), routes })
  await router.push(path)
  await router.isReady()
  return renderToString(createSSRApp(App).use(router))
}

describe('App', () => {
  it('renders the application title and main navigation', async () => {
    const html = await render('/data')
    expect(html).toContain('中考')
    for (const label of ['数据管理', '投档执行', '结果查询', '统计与导出', '滑档对照']) {
      expect(html).toContain(label)
    }
  })

  it('renders the data management entry on /data', async () => {
    expect(await render('/data')).toContain('CSV 数据导入')
  })

  it('falls back to data management for unknown paths', async () => {
    const router = createRouter({ history: createMemoryHistory(), routes })
    await router.push('/nope')
    await router.isReady()
    expect(router.currentRoute.value.path).toBe('/data')
  })
})
