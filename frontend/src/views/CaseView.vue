<script setup lang="ts">
import { computed, ref } from 'vue'
import { runCase, runCaseOne, type CaseResult } from '../api/caseComparison'

const pending = ref(false)
const error = ref('')
const activeCase = ref<1 | 2>(1)
const rows = ref<{ label: string; choices: string; result: CaseResult }[]>([])
const reasons: Record<string, string> = {
  QUOTA_FULL: '名额已满',
  BELOW_LINE: '低于控制线',
  ALREADY_ADMITTED: '前批已录取',
  INVALID_CHOICE: '没有对应计划',
  NO_VOLUNTEER: '本批未填报',
}

const title = computed(() => activeCase.value === 1 ? '第三批滑档对照' : '全批滑档对照')
const description = computed(() => activeCase.value === 1
  ? '考生 S03（710 分）第三批先报乙校、再报甲校，两校均被更高分或第一志愿考生占满，第三批未录取，第四批被丁校录取。仅交换 S03 的两条第三批志愿后重新完整投档。'
  : '考生 S03（710 分）。交换第三批的两个志愿，其余输入保持一致，两次均从第一批开始运行。')

function selectCase(value: 1 | 2) {
  if (activeCase.value === value) return
  activeCase.value = value
  rows.value = []
  error.value = ''
}

async function compare() {
  pending.value = true
  error.value = ''
  rows.value = []
  try {
    const runner = activeCase.value === 1 ? runCaseOne : runCase
    const original = await runner(false)
    const adjusted = await runner(true)
    rows.value = [
      { label: '原始志愿', choices: '乙 → 甲', result: original },
      { label: '调整志愿', choices: '甲 → 乙', result: adjusted },
    ]
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '运行失败，请重试。'
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section class="card">
    <h2>{{ title }}</h2>
    <div class="case-tabs" role="group" aria-label="选择滑档案例">
      <button type="button" :class="{ active: activeCase === 1 }" :aria-pressed="activeCase === 1" @click="selectCase(1)">
        案例一：某批次未录取
      </button>
      <button type="button" :class="{ active: activeCase === 2 }" :aria-pressed="activeCase === 2" @click="selectCase(2)">
        案例二：全部批次未录取
      </button>
    </div>
    <p>{{ description }}</p>
    <button type="button" class="run" :disabled="pending" @click="compare">
      {{ pending ? '正在运行四批投档…' : '运行两组对照' }}
    </button>
    <p v-if="error" role="alert" class="error">{{ error }}</p>
    <div v-if="rows.length" class="results" aria-live="polite">
      <table>
        <thead><tr>
          <th scope="col">版本</th><th scope="col">运行编号</th><th scope="col">第三批志愿</th>
          <th scope="col">S03 结果</th><th scope="col">第三批甲校录取顺序</th>
        </tr></thead>
        <tbody>
          <tr v-for="row in rows" :key="row.result.runCode">
            <th scope="row">{{ row.label }}</th>
            <td>{{ row.result.runCode }}</td>
            <td>{{ row.choices }}</td>
            <td>
              <template v-if="row.result.outcome">
                {{ row.result.outcome.schoolName }}（第 {{ row.result.outcome.batch }} 批，
                志愿 {{ row.result.outcome.seq }}）
              </template>
              <template v-else>全批未录取</template>
              <ul v-if="row.result.logs.length">
                <li v-for="log in row.result.logs" :key="[log.batch, log.choiceSeq, log.reasonCode].join('-')">
                  第 {{ log.batch }} 批<span v-if="log.choiceSeq">、志愿 {{ log.choiceSeq }}</span>
                  {{ log.schoolCode ?? '' }} {{ reasons[log.reasonCode] ?? log.reasonCode }}
                </li>
              </ul>
            </td>
            <td>{{ row.result.competitors.map(item => item.studentCode + '（' + item.score + ' 分）').join(' → ') }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 10px; font-size: 18px; }
.case-tabs { display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px; }
.case-tabs button { background: #f8fafc; border: 1px solid #cbd5e1; border-radius: 6px; color: #1e293b; padding: 7px 12px; cursor: pointer; }
.case-tabs button.active { background: #e0eaff; border-color: #60a5fa; color: #1e3a8a; font-weight: 600; }
.run { background: #1d4ed8; border: 0; border-radius: 6px; color: #fff; cursor: pointer; padding: 8px 14px; }
.run:disabled { cursor: wait; opacity: .6; }
.results { margin-top: 16px; overflow-x: auto; }
table { width: 100%; border-collapse: collapse; }
th, td { border-bottom: 1px solid #e5e7eb; padding: 10px; text-align: left; vertical-align: top; }
ul { margin: 6px 0 0; padding-left: 18px; }
.error { color: #b91c1c; }
</style>
