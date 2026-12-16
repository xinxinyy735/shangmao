/**
 * 纯逻辑冒烟测试：node test/logic.test.mjs
 * data.js 现在只提供学期/节次配置（课表靠抓取），课程相关用本地 fixture 验证。
 */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const read = (p) => readFileSync(resolve(root, p), 'utf8');

globalThis.window = globalThis;
vm.runInThisContext(read('assets/logic.js').replace("typeof window !== 'undefined' ? window : globalThis", 'globalThis'));
vm.runInThisContext(read('assets/data.js'));

const L = globalThis.TGU_LOGIC;
const D = globalThis.TGU_DATA;
let n = 0;
const ok = (name) => { n++; console.log('  ✓ ' + name); };

/* --- 学期与周次（江苏商贸：第 1 周 = 2026-09-07，11/23 属第 12 周） --- */
assert.equal(D.semester.start, '2026-09-07');
assert.equal(L.weekOf('2026-11-23', D.semester.start), 12);
ok('11-23 是第 12 周');
assert.equal(L.ymd(L.dateOfWeek(D.semester.start, 12, 1)), '2026-11-23');
assert.equal(L.ymd(L.dateOfWeek(D.semester.start, 12, 7)), '2026-11-29');
ok('第 12 周 = 11/23 - 11/29');
assert.equal(L.weekdayCN('2026-11-26'), '四');
assert.equal(L.ymd(L.mondayOf('2026-11-26')), '2026-11-23');
ok('11-26 周四，所在周周一 11-23');
assert.equal(D.courses.length, 0);
ok('初始课表为空（等抓取）');

/* --- 有时间的节次表 --- */
const P = [
  { i: 1, start: '08:00', end: '08:45' },
  { i: 2, start: '08:55', end: '09:40' },
  { i: 3, start: '10:00', end: '10:45' },
  { i: 4, start: '10:55', end: '11:40' }
];
const C = [
  { id: 'pe', name: '体育与健康（1）', teacher: '叶相梅', room: '', day: 1, start: 2, end: 3, weeks: [1, 18] },
  { id: 'py', name: 'Python程序设计', teacher: '葛绮涵', room: '', day: 1, start: 4, end: 4, weeks: [1, 8] },
  { id: 'cn', name: '中国共产党历史', teacher: '杨雅婷', room: '', day: 2, start: 1, end: 2, weeks: [1, 18] }
];

assert.equal(L.coursesOfDay(C, 12, 1).length, 1);
assert.equal(L.coursesOfDay(C, 12, 1)[0].name, '体育与健康（1）');
assert.equal(L.courseTimeLabel(C[0], P), '08:55-10:45');
ok('第 12 周周一只有体育（08:55-10:45），Python 已结课');
assert.equal(L.coursesOfWeek(C, 12).length, 2);
assert.equal(L.coursesOfWeek(C, 8).length, 3);
ok('第 12 周 2 门；第 8 周还有 Python，共 3 门');

/* --- 状态与倒计时 --- */
assert.equal(L.courseState(C[0], P, '2026-11-23T09:00:00'), 'live');
assert.equal(L.courseState(C[0], P, '2026-11-23T11:00:00'), 'done');
assert.equal(L.courseState(C[0], P, '2026-11-23T07:30:00'), 'upcoming');
ok('09:00 上课中 / 11:00 已结束 / 07:30 未开始');

const next = L.nextCourse(L.coursesOfDay(C, 12, 1), P, '2026-11-23T10:00:00');
assert.equal(next.name, '体育与健康（1）');
assert.equal(L.countdown((10 * 60 + 45 - (10 * 60)) * 60000), '还有 45 分钟');
ok('10:00 的下一节是体育，倒计时 45 分钟');

const occ = L.occurrence([{ id: 'x', name: '形势与政策', day: 1, start: 1, end: 2, weeks: [1, 18] },
  { id: 'y', name: '形势与政策', day: 3, start: 1, end: 2, weeks: [1, 18] }],
{ id: 'y', name: '形势与政策' }, 12);
assert.deepEqual(occ, { index: 2, total: 2 });
ok('同名课本周第 2/2 次');

/* --- 没有节次时间时（正方课表就是这种） --- */
const P0 = [{ i: 1, start: '', end: '' }, { i: 2, start: '', end: '' }];
assert.equal(L.courseTimeLabel(C[0], P0), '');
assert.equal(L.courseRange(C[0], P0).known, false);
assert.equal(L.courseState(C[0], P0, '2026-11-23T09:00:00'), 'none');
assert.equal(L.nextCourse([C[0]], P0, '2026-11-23T09:00:00'), null);
ok('没配时间 → 不编造时间、不算状态');

/* --- 文字 --- */
assert.equal(L.greeting(8), '早安');
assert.equal(L.greeting(12), '午安');
assert.equal(L.greeting(20), '晚上好');
assert.equal(L.daysUntil('2026-12-19', '2026-11-26'), 23);
ok('问候语 / 倒计时天数');

/* --- 绩点 --- */
assert.equal(L.gradePoint(92), 4.0);
assert.equal(L.gradePoint(59), 0);
const w = L.weighted([{ credit: 3, score: 90 }, { credit: 2, score: 80 }]);
assert.equal(w.average, 86);
assert.equal(w.gpa.toFixed(2), '3.60');
ok('4.0 绩点换算 + 加权平均');

console.log('\n全部 ' + n + ' 组断言通过');
