/*!
 * Tgu H5 · 纯逻辑层（不碰 DOM，可在 Node 里直接跑测试）
 */
(function (root) {
  'use strict';

  var DAY_MS = 86400000;
  var WEEK_CN = ['一', '二', '三', '四', '五', '六', '日'];
  var MONTH_EN = ['JAN', 'FEB', 'MAR', 'APR', 'MAY', 'JUN', 'JUL', 'AUG', 'SEP', 'OCT', 'NOV', 'DEC'];

  function pad2(n) { return String(n).padStart(2, '0'); }

  function toDate(v) {
    if (v instanceof Date) return new Date(v.getTime());
    if (typeof v === 'number') return new Date(v);
    if (typeof v === 'string') {
      var m = v.match(/(\d{4})-(\d{1,2})-(\d{1,2})(?:[T ](\d{1,2}):(\d{1,2}))?/);
      if (m) return new Date(+m[1], +m[2] - 1, +m[3], +(m[4] || 0), +(m[5] || 0), 0, 0);
    }
    return new Date(NaN);
  }

  function startOfDay(v) { var d = toDate(v); d.setHours(0, 0, 0, 0); return d; }
  function addDays(v, n) { var d = toDate(v); d.setDate(d.getDate() + n); return d; }
  function ymd(v) { var d = toDate(v); return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate()); }
  function sameDay(a, b) { return ymd(a) === ymd(b); }

  /* 0 = 周一 … 6 = 周日 */
  function isoWeekday(v) { return (toDate(v).getDay() + 6) % 7; }
  function mondayOf(v) { return addDays(startOfDay(v), -isoWeekday(v)); }

  /** 教学周：第 1 周 = semesterStart 所在周的周一 */
  function weekOf(v, semesterStart) {
    var diff = mondayOf(v).getTime() - mondayOf(semesterStart).getTime();
    return Math.round(diff / (7 * DAY_MS)) + 1;
  }

  /** week(1 起) + day(1 = 周一) → 具体日期 */
  function dateOfWeek(semesterStart, week, day) {
    return addDays(mondayOf(semesterStart), (week - 1) * 7 + (day - 1));
  }

  function toMinutes(hhmm) {
    var p = String(hhmm).split(':');
    return (+p[0]) * 60 + (+p[1] || 0);
  }
  function fmtMin(min) { return pad2(Math.floor(min / 60)) + ':' + pad2(min % 60); }

  function periodOf(periods, i) {
    for (var k = 0; k < periods.length; k++) if (periods[k].i === i) return periods[k];
    return null;
  }

  /** 课程的时间区间（分钟）；没配节次时间时 known=false */
  function courseRange(course, periods) {
    var a = periodOf(periods, course.start), b = periodOf(periods, course.end) || a;
    if (!a || !a.start) return { start: 0, end: 0, known: false };
    return { start: toMinutes(a.start), end: toMinutes(b.end), known: true };
  }

  function courseTimeLabel(course, periods) {
    var r = courseRange(course, periods);
    return r.known ? (fmtMin(r.start) + '-' + fmtMin(r.end)) : '';
  }

  /** 课程是否在某教学周上课：优先用 ranges（6-11,14-18 这种），否则用 weeks 区间 */
  function inWeek(course, week) {
    if (course.ranges && course.ranges.length) {
      return course.ranges.some(function (r) { return week >= r[0] && week <= r[1]; });
    }
    var w = course.weeks || [1, 99];
    return week >= w[0] && week <= w[1];
  }

  function byStart(a, b) { return a.start - b.start; }

  function coursesOfDay(courses, week, day) {
    return courses.filter(function (c) { return c.day === day && inWeek(c, week); }).sort(byStart);
  }

  /** 整周的课，按 day、start 排序 */
  function coursesOfWeek(courses, week) {
    return courses.filter(function (c) { return inWeek(c, week); }).sort(function (a, b) {
      return a.day - b.day || a.start - b.start;
    });
  }

  function nowMinutes(v) { var d = toDate(v); return d.getHours() * 60 + d.getMinutes(); }

  /** 今天某一节课的状态：done / live / upcoming / none(没有时间表) */
  function courseState(course, periods, now) {
    var r = courseRange(course, periods), m = nowMinutes(now);
    if (!r.known) return 'none';
    if (m >= r.end) return 'done';
    if (m >= r.start) return 'live';
    return 'upcoming';
  }

  /** 今天还没结束的下一节课（没有时间表时返回 null） */
  function nextCourse(list, periods, now) {
    var m = nowMinutes(now);
    for (var i = 0; i < list.length; i++) {
      var r = courseRange(list[i], periods);
      if (r.known && r.end > m) return list[i];
    }
    return null;
  }

  /** 同名课程在整周里出现几次、这是第几次（对应原 App 的“第1/2节”） */
  function occurrence(courses, course, week) {
    var same = coursesOfWeek(courses, week).filter(function (c) { return c.name === course.name; });
    var idx = same.findIndex(function (c) { return c.id === course.id; });
    return { index: idx + 1, total: same.length };
  }

  /** 按当前钟点问好：早上好 / 上午好 / 中午好 / 下午好 / 晚上好 / 夜深了 */
  function greeting(hour) {
    if (hour < 5) return '夜深了';
    if (hour < 9) return '早上好';
    if (hour < 11) return '上午好';
    if (hour < 13) return '中午好';
    if (hour < 18) return '下午好';
    if (hour < 23) return '晚上好';
    return '夜深了';
  }

  function countdown(ms) {
    if (ms <= 0) return '马上开始';
    var min = Math.round(ms / 60000);
    if (min < 1) return '不到 1 分钟';
    if (min < 60) return '还有 ' + min + ' 分钟';
    var h = Math.floor(min / 60), m = min % 60;
    return m ? '还有 ' + h + ' 小时 ' + m + ' 分' : '还有 ' + h + ' 小时';
  }

  function durationText(min) {
    if (min < 60) return min + ' 分钟';
    var h = Math.floor(min / 60), m = min % 60;
    return m ? h + ' 小时 ' + m + ' 分' : h + ' 小时';
  }

  function dayLabel(v) {
    var d = toDate(v);
    return (d.getMonth() + 1) + '月' + d.getDate() + '日 周' + WEEK_CN[isoWeekday(d)];
  }

  function shortDayLabel(v) {
    var d = toDate(v);
    return (d.getMonth() + 1) + '/' + d.getDate();
  }

  function clockLabel(v) { var d = toDate(v); return pad2(d.getHours()) + ':' + pad2(d.getMinutes()); }

  function monthOf(v) { return toDate(v).getMonth() + 1; }
  function monthEn(v) { return MONTH_EN[toDate(v).getMonth()]; }
  function dayNum(v) { return toDate(v).getDate(); }
  function weekdayCN(v) { return WEEK_CN[isoWeekday(v)]; }

  /** 2026-11-21T20:57 → 11月21日 20:57 */
  function dueLabel(v) {
    var d = toDate(v);
    return (d.getMonth() + 1) + '月' + d.getDate() + '日 ' + clockLabel(d);
  }

  function minutesBetween(a, b) { return Math.round((toDate(b).getTime() - toDate(a).getTime()) / 60000); }

  /** 相对时间：2分钟前抓取 */
  function agoLabel(ts, now) {
    var min = Math.max(0, Math.round((toDate(now).getTime() - toDate(ts).getTime()) / 60000));
    if (min < 1) return '刚刚抓取';
    if (min < 60) return min + '分钟前抓取';
    var h = Math.round(min / 60);
    if (h < 24) return h + '小时前抓取';
    return Math.round(h / 24) + '天前抓取';
  }

  /* 4.0 制绩点（常用换算，可在设置里改口径） */
  var GP_TABLE = [
    [90, 4.0], [85, 3.7], [82, 3.3], [78, 3.0], [75, 2.7],
    [72, 2.3], [68, 2.0], [64, 1.5], [60, 1.0], [0, 0]
  ];
  function gradePoint(score) {
    for (var i = 0; i < GP_TABLE.length; i++) if (score >= GP_TABLE[i][0]) return GP_TABLE[i][1];
    return 0;
  }

  function weighted(scores) {
    var credit = 0, sum = 0, gpSum = 0;
    scores.forEach(function (s) {
      var c = Number(s.credit) || 0;
      credit += c;
      sum += (Number(s.score) || 0) * c;
      gpSum += gradePoint(Number(s.score) || 0) * c;
    });
    return {
      credit: credit,
      average: credit ? sum / credit : 0,
      gpa: credit ? gpSum / credit : 0
    };
  }

  function daysUntil(target, now) {
    return Math.ceil((startOfDay(target).getTime() - startOfDay(now).getTime()) / DAY_MS);
  }

  root.TGU_LOGIC = {
    DAY_MS: DAY_MS, WEEK_CN: WEEK_CN,
    toDate: toDate, startOfDay: startOfDay, addDays: addDays, ymd: ymd, sameDay: sameDay,
    isoWeekday: isoWeekday, mondayOf: mondayOf, weekOf: weekOf, dateOfWeek: dateOfWeek,
    toMinutes: toMinutes, fmtMin: fmtMin, periodOf: periodOf,
    courseRange: courseRange, courseTimeLabel: courseTimeLabel, inWeek: inWeek,
    coursesOfDay: coursesOfDay, coursesOfWeek: coursesOfWeek,
    courseState: courseState, nextCourse: nextCourse, occurrence: occurrence,
    greeting: greeting, countdown: countdown, durationText: durationText,
    dayLabel: dayLabel, shortDayLabel: shortDayLabel, clockLabel: clockLabel,
    monthOf: monthOf, monthEn: monthEn, dayNum: dayNum, weekdayCN: weekdayCN,
    dueLabel: dueLabel, minutesBetween: minutesBetween, agoLabel: agoLabel,
    gradePoint: gradePoint, weighted: weighted, daysUntil: daysUntil
  };

  if (typeof module !== 'undefined' && module.exports) module.exports = root.TGU_LOGIC;
})(typeof window !== 'undefined' ? window : globalThis);
