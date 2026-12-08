import { describe, expect, it } from 'vitest'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'
import App from './App.vue'

describe('App', () => {
  it('renders the application title', async () => {
    const html = await renderToString(createSSRApp(App))
    expect(html).toContain('<h1>中考录取模拟系统</h1>')
  })
})
