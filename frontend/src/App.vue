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
        <h1>简化广州中考公办高中录取模拟系统</h1>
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
  max-width: 1040px;
  margin: 0 auto;
  padding: 28px 24px 64px;
  display: grid;
  gap: 16px;
}

.topbar {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 16px;
  flex-wrap: wrap;
  padding-bottom: 8px;
  border-bottom: 1px solid #e5e7eb;
}

.brand h1 {
  margin: 0;
  font-size: clamp(20px, 2.6vw, 28px);
  line-height: 1.3;
}

.status {
  margin: 6px 0 0;
  color: #475569;
  font-size: 14px;
}

.status.ok {
  color: #15803d;
}

.nav {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.nav a {
  padding: 6px 12px;
  border-radius: 6px;
  color: #1e3a8a;
  text-decoration: none;
  font-size: 14px;
}

.nav a:hover {
  background: #eef2ff;
}

.nav a.router-link-active {
  background: #e0eaff;
  font-weight: 600;
}

.page {
  display: grid;
  gap: 16px;
}

.dev ul {
  margin: 10px 0 0;
  padding-left: 20px;
  color: #334155;
  font-size: 14px;
  line-height: 1.8;
}

.dev summary {
  cursor: pointer;
  font-weight: 600;
}

@media (max-width: 640px) {
  .layout {
    padding: 18px 14px 48px;
  }

  .topbar {
    align-items: flex-start;
  }
}
</style>
