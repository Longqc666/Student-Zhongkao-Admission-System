<script setup lang="ts">
// 4.6 结果查询：按考生查去向与志愿处理、按学校/初中/批次/计划查名单与余额、未录取原因。
// 负责人：何奕佳。
</script>

<template>
  <section class="card">
    <h2>结果查询</h2>
    <p class="muted">本页用于按考生或按计划查询录取结果、志愿处理过程与未录取原因。</p>
    <ul class="plan">
      <li>按考生：录取批次、学校、计划、各志愿处理结果</li>
      <li>按高中/初中/批次/计划：录取名单、余额、结转来源去向</li>
      <li>未录取原因：低于控制线、名额已满、资格不符、前批已录取、本校无名额</li>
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
