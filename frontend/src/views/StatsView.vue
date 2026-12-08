<script setup lang="ts">
// 4.7 统计与导出：计划数、录取数、完成率、未录取数、分数分布、最低录取分、末位考生。
// 负责人：何奕佳。最低分与末位考生必须分开计算，无人录取显示"无"。
</script>

<template>
  <section class="card">
    <h2>统计与导出</h2>
    <p class="muted">本页用于按学校、批次、计划查看统计指标，并导出结果。</p>
    <ul class="plan">
      <li>计划数、录取数、完成率、未录取人数</li>
      <li>分数分布（按梯度分档）</li>
      <li>各计划最低录取分与末位考生（分别计算，无录取显示"无"）</li>
      <li>导出 CSV / XLSX</li>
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
