<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink, RouterView } from 'vue-router'
import { api } from './api/client'
import type { Health } from './types/api'

const health = ref<Health | null>(null)
const healthMessage = ref('正在检查后端…')
const isDev = import.meta.env.DEV

async function checkHealth() {
  healthMessage.value = '正在检查后端…'
  try {
    health.value = await api.health()
    healthMessage.value = health.value.status === 'UP' ? '后端已连接' : `后端状态 ${health.value.status}`
  } catch (cause) {
    health.value = null
    const detail = cause instanceof Error ? cause.message : String(cause)
    healthMessage.value = `后端未连接。${detail}`
  }
}

onMounted(checkHealth)
</script>

<template>
  <div class="layout">
    <header class="topbar">
      <div class="brand">
        <div>
          <p class="product-scope">广州公办高中</p>
          <h1>中考录取模拟系统</h1>
        </div>
        <p class="status" :class="{ ok: health?.status === 'UP' }" role="status">
          {{ healthMessage }}<template v-if="health?.version"> · {{ health.version }}</template>
        </p>
      </div>
      <nav class="nav" aria-label="主导航">
        <RouterLink to="/data">数据管理</RouterLink>
        <RouterLink to="/run">投档执行</RouterLink>
        <RouterLink to="/query">结果查询</RouterLink>
        <RouterLink to="/stats">统计与导出</RouterLink>
        <RouterLink to="/case">滑档对照</RouterLink>
      </nav>
    </header>

    <main class="page">
      <!-- 切页时保留各页已加载的数据与输入，避免大数据量下反复重新读取 -->
      <RouterView v-slot="{ Component }">
        <KeepAlive>
          <component :is="Component" />
        </KeepAlive>
      </RouterView>
    </main>

    <details v-if="isDev" class="card dev">
      <summary>接口速查（仅开发环境显示）</summary>
      <ul>
        <li><code>GET /api/v1/health</code> 健康检查</li>
        <li><code>GET /api/v1/datasets</code> 数据版本列表</li>
        <li><code>POST /api/v1/imports/validate</code> 只校验</li>
        <li><code>POST /api/v1/imports</code> 正式导入</li>
        <li><code>POST /api/v1/runs</code> 创建运行</li>
        <li><code>POST /api/v1/runs/{runCode}/execute</code> 执行 <code>{"batch":"all"}</code></li>
        <li><code>GET /api/v1/runs/{runCode}/balances</code> 余额</li>
        <li><code>GET /api/v1/runs/{runCode}/transfers</code> 结转流水</li>
        <li><code>GET /api/v1/runs/{runCode}/reconcile</code> 对账</li>
      </ul>
    </details>
  </div>
</template>

<style scoped>
.layout {
  max-width: 1480px;
  margin: 0 auto;
  padding: 24px clamp(14px, 3vw, 42px) 56px;
  display: grid;
  gap: 20px;
}
.topbar {
  overflow: hidden;
  border: 1px solid #284569;
  border-radius: 16px;
  background: linear-gradient(116deg, #142945, #1d4072);
  color: #fff;
}
.brand {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 24px;
  padding: 20px clamp(16px, 3vw, 28px);
}
.brand h1 {
  margin: 3px 0 0;
  font-size: clamp(21px, 3vw, 30px);
  line-height: 1.25;
}
.product-scope {
  margin: 0;
  color: #bfdbfe;
  font-size: 13px;
}
.status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 6px 12px;
  border-radius: 999px;
  background: #0e2444;
  color: #fbd2bc;
  font-size: 13px;
}
.status::before {
  content: '';
  width: 7px;
  height: 7px;
  flex: 0 0 7px;
  border-radius: 50%;
  background: currentColor;
}
.status.ok { color: #a7f3d0; }
.nav {
  display: flex;
  gap: 5px;
  padding: 5px clamp(8px, 2vw, 18px);
  border-top: 1px solid #426086;
  overflow-x: auto;
}
.nav a {
  padding: 9px 14px;
  border-radius: 8px;
  color: #e0edff;
  text-decoration: none;
  white-space: nowrap;
  font-size: 14px;
}
.nav a:hover { background: #355a89; }
.nav a.router-link-active {
  background: #eaf2ff;
  color: #12386a;
  font-weight: 650;
}
.page { display: grid; gap: 16px; min-width: 0; }
.dev ul {
  margin: 10px 0 0;
  padding-left: 20px;
  color: #334155;
  font-size: 14px;
  line-height: 1.8;
}
.dev summary { cursor: pointer; font-weight: 600; }
@media (max-width: 640px) {
  .layout { padding-top: 14px; }
  .brand { align-items: flex-start; }
}
</style>
