#!/usr/bin/env node
/**
 * 15 万考生测试数据生成器（6.2 性能测试前置，4.4 任务）
 *
 * 规模（对齐任务书 6.2 / 需求清单 4.x）：
 *   初中 1000 所、高中 300 所（第三批 240 + 第四批 60）、考生 150000、
 *   招生计划 ~3180、志愿 ~105 万（三批 4 个 + 四批 3 个）。
 *
 * 数据必须通过 DatasetValidator（backend validation/DatasetValidator.java）：
 *   - V-08 计划分解：第三批高中 总计划 200 = 自招 10% + 名额 50%(10 子计划×10) + 统招 40%
 *   - V-07 控制线：第一、二批有控制线且 >= L(600)；第三、四批为 NULL
 *   - V-05 批次匹配：三批高中只设一、二、三批计划；四批高中只设四批计划
 *   - V-04 志愿：序号 1..N 连续、同批不重复高中
 *   - V-03 并列：同分内 tie_seq 唯一（每分数档 500 人，tie_seq 1..500）
 *   - V-01/02：外键存在、分数 0~810
 *
 * 输出：单文件 SQL（批量 INSERT，每 1000 行一条语句），供 MySQL 执行：
 *   node scripts/gen_15w.js D:\temp\gen_15w.sql
 *   mysql -h127.0.0.1 -P<port> -uroot <db> < gen_15w.sql
 */
'use strict';

const fs = require('fs');

const OUT = process.argv[2] || 'D:\\temp\\gen_15w.sql';
const N_STUDENT = 150000;
const N_JUNIOR = 1000;
const N_S3 = 240;
const N_S4 = 60;
const DV = 'gen15w';
const YEAR = 2026;
const L_MIN = 600;
const MAX_SCORE = 810;
const S3_QUOTA = 200; // 第三批高中总计划
const S4_QUOTA = 120; // 第四批高中总计划
const QUOTA_CHILDREN = 10; // 每所第三批高中二批子计划数

const JUNIOR_BASE = 1; // 初中 id 1..1000
const S3_BASE = 1001; // 第三批高中 id 1001..1240
const S4_BASE = S3_BASE + N_S3; // 第四批高中 id 1241..1300

const pad = (n, w) => String(n).padStart(w, '0');
const rows = [];

/* ---------- school ---------- */
const schoolRows = [];
for (let i = 0; i < N_JUNIOR; i++) {
  const id = JUNIOR_BASE + i;
  schoolRows.push(`(${id},'J${pad(i + 1, 4)}','初中${pad(i + 1, 4)}','${DV}','JUNIOR',0,0,0,0)`);
}
for (let i = 0; i < N_S3; i++) {
  const id = S3_BASE + i;
  schoolRows.push(`(${id},'S${pad(i + 1, 4)}','第三批高中${pad(i + 1, 4)}','${DV}','SENIOR',1,1,1,0)`);
}
for (let i = 0; i < N_S4; i++) {
  const id = S4_BASE + i;
  schoolRows.push(`(${id},'S${pad(N_S3 + i + 1, 4)}','第四批高中${pad(i + 1, 4)}','${DV}','SENIOR',0,0,0,1)`);
}
rows.push(`-- school ${schoolRows.length} 行`);
emitBatches('school (id, school_no, name, data_version, school_type, has_batch1, has_batch2, has_batch3, has_batch4)', schoolRows);

/* ---------- student ---------- */
// 分数 480 + (i*7919 mod 300) 均匀分布；同分内 tie_seq 1..500 唯一
const tieCount = new Map();
const studentRows = [];
for (let i = 0; i < N_STUDENT; i++) {
  const id = i + 1;
  const score = 480 + ((i * 7919) % 300);
  const tie = (tieCount.get(score) || 0) + 1;
  tieCount.set(score, tie);
  const junior = JUNIOR_BASE + ((i * 37) % N_JUNIOR);
  studentRows.push(`(${id},'Z${pad(id, 6)}','考生${pad(id, 6)}',${YEAR},'${DV}',${junior},${score},${tie})`);
}
rows.push(`-- student ${studentRows.length} 行`);
emitBatches('student (id, student_no, name, year, data_version, junior_school_id, total_score, tie_seq)', studentRows);

/* ---------- plan ---------- */
// plan 无 plan_no：唯一键为 uk_plan(data_version, school_id, batch, category, junior_key)
// 三批高中：一 20 / 二 10×10 / 三 80；四批高中：四 120
const planRows = [];
for (let i = 0; i < N_S3; i++) {
  const sid = S3_BASE + i;
  planRows.push(`(${YEAR},'${DV}',${sid},1,'SELF_ENROLL',${Math.floor(S3_QUOTA * 0.10)},640,NULL)`);
  for (let j = 0; j < QUOTA_CHILDREN; j++) {
    const junior = JUNIOR_BASE + ((i * 37 + j * 97) % N_JUNIOR);
    planRows.push(`(${YEAR},'${DV}',${sid},2,'QUOTA',${Math.floor(S3_QUOTA * 0.50 / QUOTA_CHILDREN)},640,${junior})`);
  }
  planRows.push(`(${YEAR},'${DV}',${sid},3,'UNIFIED',${Math.floor(S3_QUOTA * 0.40)},NULL,NULL)`);
}
for (let i = 0; i < N_S4; i++) {
  const sid = S4_BASE + i;
  planRows.push(`(${YEAR},'${DV}',${sid},4,'UNIFIED',${S4_QUOTA},NULL,NULL)`);
}
rows.push(`-- plan ${planRows.length} 行`);
emitBatches('plan (year, data_version, school_id, batch, category, capacity, control_line, junior_school_id)', planRows);

/* ---------- qualification ---------- */
// 每所第三批高中 20 个自招资格，考核排名同校内 1..20 唯一
const qualRows = [];
for (let i = 0; i < N_S3; i++) {
  const sid = S3_BASE + i;
  const picked = new Set();
  let rank = 0;
  let probe = 0;
  while (rank < 20) {
    const student = 1 + ((i * 7919 + probe * 37) % N_STUDENT);
    probe++;
    if (picked.has(student)) continue;
    picked.add(student);
    rank++;
    qualRows.push(`(${YEAR},'${DV}',${sid},${student},${rank})`);
  }
}
rows.push(`-- qualification ${qualRows.length} 行`);
emitBatches('qualification (year, data_version, school_id, student_id, exam_rank)', qualRows);

/* ---------- choice ---------- */
// 每生：三批 4 个不同高中 + 四批 3 个不同高中；序号连续、同批不重复
const choiceRows = [];
for (let i = 0; i < N_STUDENT; i++) {
  const student = i + 1;
  const seen3 = new Set();
  let seq = 0;
  for (let k = 0; k < 4; k++) {
    const idx = (i * 37 + k * 53) % N_S3;
    if (seen3.has(idx)) continue;
    seen3.add(idx);
    seq++;
    choiceRows.push(`(${YEAR},'${DV}',${student},3,${seq},${S3_BASE + idx})`);
  }
  let seq4 = 0;
  const seen4 = new Set();
  for (let k = 0; k < 3; k++) {
    const idx = (i * 29 + k * 41) % N_S4;
    if (seen4.has(idx)) continue;
    seen4.add(idx);
    seq4++;
    choiceRows.push(`(${YEAR},'${DV}',${student},4,${seq4},${S4_BASE + idx})`);
  }
}
rows.push(`-- choice ${choiceRows.length} 行`);
emitBatches('choice (year, data_version, student_id, batch, seq, target_school_id)', choiceRows);

/* ---------- 输出 ---------- */
const lines = [];
lines.push('SET NAMES utf8mb4;');
lines.push('SET FOREIGN_KEY_CHECKS=0;');
for (const r of rows) {
  lines.push(r);
}
lines.push('SET FOREIGN_KEY_CHECKS=1;');
lines.push(`SELECT 'school', COUNT(*) FROM school WHERE data_version='${DV}';`);
lines.push(`SELECT 'student', COUNT(*) FROM student WHERE data_version='${DV}';`);
lines.push(`SELECT 'plan', COUNT(*) FROM plan WHERE data_version='${DV}';`);
lines.push(`SELECT 'qualification', COUNT(*) FROM qualification WHERE data_version='${DV}';`);
lines.push(`SELECT 'choice', COUNT(*) FROM choice WHERE data_version='${DV}';`);
fs.writeFileSync(OUT, lines.join('\n'), 'utf8');

function emitBatches(prefix, list) {
  const CHUNK = 1000;
  for (let i = 0; i < list.length; i += CHUNK) {
    const part = list.slice(i, i + CHUNK);
    rows.push(`INSERT INTO ${prefix} VALUES\n${part.join(',\n')};`);
  }
}

const stat = fs.statSync(OUT);
console.log(`已生成 ${OUT}  (${(stat.size / 1024 / 1024).toFixed(1)} MB)`);
console.log(`考生 ${N_STUDENT} / 初中 ${N_JUNIOR} / 高中 ${N_S3 + N_S4} / 计划 ${planRows.length} / 志愿 ${choiceRows.length}`);
