<script setup lang="ts">
// 4.3 投档执行编排：分批/完整运行、进度、余额与结转展示、输入快照。
// 负责人：庞华杰。骨架先占位，接口就绪后在这里实现。
</script>

<template>
  <section class="card">
    <h2>投档执行</h2>
    <p class="muted">本页用于选择数据版本、创建运行、分批或完整投档，并展示进度、计划余额与结转流水。</p>
    <ul class="plan">
      <li>选择 dataVersion，创建运行（POST /runs）</li>
      <li>按批执行或完整执行（POST /runs/{runCode}/execute）</li>
      <li>展示各计划余额（/balances）与结转流水（/transfers）</li>
      <li>对账入口（/reconcile）</li>
    </ul>
    <p class="todo">状态：骨架占位，未实现。</p>
  </section>
</template>

<style scoped>
.card { background: #fff; border: 1px solid #e5e7eb; border-radius: 10px; padding: 18px 20px; }
h2 { margin: 0 0 10px; font-size: 18px; }
.muted { color: #475569; }
.plan { margin: 10px 0; color: #334155; line-height: 1.7; }
.todo { margin-top: 10px; color: #92400e; }
</style>
