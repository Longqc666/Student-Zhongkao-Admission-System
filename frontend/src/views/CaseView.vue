<script setup lang="ts">
// 5.3 / 5.4 滑档案例对照：至少两个高分滑档案例，只调整目标考生志愿后重跑对比。
// 负责人：庞华杰、何奕佳（案例一）；庞延新、廖浩廷（案例二）。
</script>

<template>
  <section class="card">
    <h2>滑档对照</h2>
    <p class="muted">本页用于展示高分滑档案例，并对比"仅调整该考生志愿、重新完整投档"前后的结果。</p>
    <ul class="plan">
      <li>案例一：某批次未录取（S1 的 C02 可作原型）</li>
      <li>案例二：全部批次结束后仍未录取（S2 的 C15 可作原型）</li>
      <li>同梯度低分靠前志愿录取、高分靠后落选的过程还原</li>
      <li>前后两次运行的录取结果与原因对照</li>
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
