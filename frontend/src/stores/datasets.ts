import { readonly, ref } from 'vue'
import { api } from '../api/client'
import type { Dataset } from '../types/api'

// 模块级单例：数据版本是全应用共享状态，导入成功后执行页/查询页都要立刻看到。
const datasets = ref<Dataset[]>([])
const loading = ref(false)
const error = ref('')
let latestRequest = 0

export async function refreshDatasets(): Promise<void> {
  const requestId = ++latestRequest
  loading.value = true
  error.value = ''
  try {
    const result = await api.datasets()
    if (requestId !== latestRequest) return
    if (!Array.isArray(result)) throw new Error('返回的数据版本格式异常')
    datasets.value = result
  } catch (cause) {
    if (requestId !== latestRequest) return
    const detail = cause instanceof Error ? cause.message : String(cause)
    error.value = `数据版本刷新失败。${detail}`
  } finally {
    if (requestId === latestRequest) loading.value = false
  }
}

export function useDatasets() {
  return {
    datasets: readonly(datasets),
    loading: readonly(loading),
    error: readonly(error),
    refreshDatasets,
  }
}
