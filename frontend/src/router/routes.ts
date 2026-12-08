import type { RouteRecordRaw } from 'vue-router'

/** 路由表单独抽出来，测试里可以用 memory history 直接复用。 */
export const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/data' },
  {
    path: '/data',
    name: 'data',
    component: () => import('../views/DataManagementView.vue'),
    meta: { title: '数据管理' },
  },
  {
    path: '/run',
    name: 'run',
    component: () => import('../views/RunView.vue'),
    meta: { title: '投档执行' },
  },
  {
    path: '/query',
    name: 'query',
    component: () => import('../views/QueryView.vue'),
    meta: { title: '结果查询' },
  },
  {
    path: '/stats',
    name: 'stats',
    component: () => import('../views/StatsView.vue'),
    meta: { title: '统计与导出' },
  },
  {
    path: '/case',
    name: 'case',
    component: () => import('../views/CaseView.vue'),
    meta: { title: '滑档对照' },
  },
  { path: '/:pathMatch(.*)*', redirect: '/data' },
]
