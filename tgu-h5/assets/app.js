/*!
 * Tgu 手机版 · 应用层
 * 单个 H5 = 课表 + 日程 + 生活 + 我的，数据只写 localStorage，不联网。
 */
(function () {
  'use strict';

  var L = window.TGU_LOGIC;
  var BASE = window.TGU_DATA;
  var KEY = 'tgu.h5.state.v1';
  /* App 版本号，由原生壳在页面加载完后注入（window.TGU_SETVER） */
  var APP_VER = '1.0.0';
  /* 我的页头像：默认校徽，用户在「换 Logo」里选过图后由原生注入 data URL */
  var LOGO_SRC = 'school-logo.png';

  /* 取快递身份码的两个官方入口 */
  var TB_CODE = 'https://pages-fast.m.taobao.com/wow/z/uniapp/1100333/last-mile-fe/m-end-school-tab/home?ut_sk=1.ZxDgjH4NzXgDACiBbMr7mlv8_21380790_1795858037136.AliPay.NewMiniapp&x-ssr=true&spm=a2141.1.iconsv5.10&subSource=HOME_ICON&miniappSourceChannel=homepage&sourceType=other&suid=11297F33-E780-433B-B0D1-BF46F327666C&skeleton=true&source=ST_HOME_ICON&utparam=%7B%22ranger_buckets_native%22%3A%22tsp6443_32421_standardVersion%22%7D&forceThemis=true&scm=1007.home_icon.3000000091151181.d&ssr=true&asac=2A24C032ASAUX2BUE25HHF';
  /* 没装 App 时的网页兜底 */
  var PDD_LINKS = {
    taobao: 'https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true',
    pinduoduo: 'https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0',
    cainiao: 'https://market.m.taobao.com/app/cn-yz/multi-activity/authCode.html?bizEntry=ALIPAY_GUOGUO',
    jd: 'https://order.jd.com/center/list.action'
  };
  var PDD_CODE = 'https://mobile.yangkeduo.com/login.html?from=https%3A%2F%2Fmobile.yangkeduo.com%2Fdown_download.html%3Fneed_popover%3Dtrue%26activity_params_keys%3Durl_params%26add_download_task%3D1%26android_browser_download%3D1%26campaign%3Dmdkd%26entry_source%3D%26ios_fast_download%3D1%26jump_url%3Dhttps%253A%252F%252Fm.pinduoduo.net%252Fmdkd%252Fpackage%253Fentry_source%253D%2526extra_params%253Dfrom_wx_jump%25253D1%2526station_code%253DA092922028%26src%3Dweixin%26station_code%3DA092922028%26task_apk_tag%3D3%26url_params%3Dstation_code%253DA092922028%2526entry_source%253D%26weixin_package_url%3Dhttp%253A%252F%252Fmdkd.pinduoduo.com%252Fweixin%252Fpackage%253Fentry_source%253D24%2526station_code%253DA092922028%26window_id%3D30469%26is_market_download%3D1%26pass_check_hostname%3D1%26no_server_track%3D0%26download_path%3Ddown_download.html%26should_click_download%3Dtrue%26should_download%3Dtrue%26refer_page_name%3Dmarket_download%26refer_page_id%3D10119_1795858501940_by7vi2jpk0%26refer_page_sn%3D10119%26_p_launch_id%3D10119_1795858502496_tp4ub03nl4&refer_page_name=download&refer_page_id=10238_1795858506785_7er0l8bzj6&refer_page_sn=10238';

  /* 预设考试日期：以准考证为准，只做倒计时参考 */
  var CET_DATE = '2026-12-19T09:00:00';
  var KAOYAN_DATE = '2026-12-26T08:30:00';

  var state = loadState();
  var backupCourses = null;
  var ui = { tab: 'course', week: null, selDay: null, agendaAll: false, study: 'work', sheet: null, arg: null, q: '', ntab: 'todo' };
  var rf = { phone: '', type1: '', type2: '', area1: '', area2: '', place: '', desc: '', note: '' };

  /* ================= 状态 ================= */
  function clone(o) { return JSON.parse(JSON.stringify(o)); }
  function normalizePeriods(p) {
    if (Array.isArray(p)) return { winter: p, spring: clone(p) };
    return { winter: (p && p.winter) || [], spring: (p && p.spring) || (p && p.winter) || [] };
  }
  function mix(a, b) {
    var o = clone(a || {});
    if (b) Object.keys(b).forEach(function (k) { o[k] = b[k]; });
    return o;
  }
  function loadState() {
    var raw = null;
    try { raw = JSON.parse(localStorage.getItem(KEY) || 'null'); } catch (e) { raw = null; }
    var s = raw || {};
    return {
      profile: mix(BASE.profile, s.profile),
      semester: mix(BASE.semester, s.semester),
      periods: normalizePeriods(s.periods || BASE.periods),
      links: mix(BASE.links, s.links),
      courses: s.courses || clone(BASE.courses),
      todos: s.todos || clone(BASE.todos),
      notes: s.notes || clone(BASE.notes),
    courseNotes: s.courseNotes || {},
      exams: s.exams || [],
      scores: s.scores || [],
      dorm: s.dorm || [],
      homework: s.homework || [],
      unscheduled: s.unscheduled || [],
      pickup: s.pickup || { pdd: '', tb: '' },
      settings: mix(BASE.settings, s.settings),
      lastSync: s.lastSync || (Date.now() - 2 * 60000)
    };
  }
  function save() {
    try {
      var _s = JSON.stringify(state);
      localStorage.setItem(KEY, _s);
      try { if (window.TguNative && window.TguNative.saveState) window.TguNative.saveState(_s); } catch (e2) { }
    }
    catch (e) { toast('浏览器存储已满，改动只在本次生效'); }
  }
  function persist() { save(); render(); }

  /* ================= 工具 ================= */
  function esc(v) {
    return String(v == null ? '' : v).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }
  function el(id) { return document.getElementById(id); }
  function qs(sel) { return document.querySelector(sel); }
  function byId(id) {
    for (var i = 0; i < state.courses.length; i++) if (state.courses[i].id === id) return state.courses[i];
    return null;
  }
  function toast(msg) {
    var t = el('toast');
    t.textContent = msg;
    t.classList.add('on');
    clearTimeout(toast._t);
    toast._t = setTimeout(function () { t.classList.remove('on'); }, 2000);
  }
  function currentWeek() { return L.weekOf(new Date(), state.semester.start); }
  function activeWeek() { return ui.week == null ? currentWeek() : ui.week; }
  /** 当前作息（冬季 / 春季）的节次表 */
  function P() {
    var t = state.settings.term === 'spring' ? 'spring' : 'winter';
    return state.periods[t] || state.periods.winter || [];
  }
  function nowMinutes(d) { return d.getHours() * 60 + d.getMinutes(); }

  /**
   * 「玻璃液态效果」：0 关掉，100 最通透。
   * 只调两个 CSS 变量——模糊半径和底色透明度，浮动按钮、卡片、底部导航一起跟着变。
   */
  /**
   * 液态玻璃：一个滑杆（0–100）驱动整套参数。
   * 0 = 关掉（纯白实心、无模糊）；100 = 最通透、最糊、高光最强。
   */
  /**
   * 液态玻璃滑杆：0 = 全透明（只有一层很淡的边缘），100 = 纯白实心；默认 50。
   * 越透明模糊越强（隔着玻璃看后面的内容），越白越不依赖模糊。
   */
  function applyGlass() {
    var g = state.settings.glass;
    if (g == null) g = 50;
    g = Math.max(0, Math.min(100, Number(g) || 0));
    var t = g / 100;
    var root = document.documentElement;
    root.style.setProperty('--glass-alpha', (g <= 0 ? 0 : t).toFixed(3));                    // 0 → 1，白色不透明度
    root.style.setProperty('--glass-blur', (t >= 0.995 ? 0 : (g <= 0 ? 44 : 26 * (1 - t) + 2)).toFixed(1) + 'px'); // 0% 最糊
    root.style.setProperty('--glass-sat', (1.85 - 0.85 * t).toFixed(2));       // 透明时更艳
    root.style.setProperty('--glass-bright', (1.08 - 0.08 * t).toFixed(2));
    root.style.setProperty('--glass-sheen', (0.22 * (1 - t) + 0.1).toFixed(3));
    root.style.setProperty('--glass-edge', (0.14 + 0.55 * t).toFixed(3));
    root.style.setProperty('--glass-shadow', (0.04 + 0.14 * t).toFixed(3));
    // 太透明时给文字加一点投影，避免在浅底上看不清
    root.classList.toggle('glass-clear', t < 0.12);
    root.classList.remove('glass-off');
  }
  /** 让滑动指示块贴住选中的 tab（切换 tab、转屏、重渲染之后都要重算） */
  function layoutTabInd() {
    var nav = el('tabbar'), ind = el('tabInd');
    if (!nav || !ind) return;
    var on = nav.querySelector('button.on');
    if (!on) { ind.style.width = '0px'; return; }
    var navRect = nav.getBoundingClientRect();
    var r = on.getBoundingClientRect();
    if (!r.width) return;
    ind.style.width = Math.round(r.width) + 'px';
    ind.style.transform = 'translateX(' + Math.round(r.left - navRect.left) + 'px)';
  }
  /** 同一门课连着上（节次相接或重叠）就合成一个块，避免出现「6-7」「8-9」两截 */
  function mergeConsecutive(list) {
    var groups = {};
    list.forEach(function (c) {
      var key = [c.day, c.name, c.teacher || '', c.color || ''].join('|');
      (groups[key] = groups[key] || []).push(c);
    });
    var out = [];
    Object.keys(groups).forEach(function (k) {
      var arr = groups[k].slice().sort(function (a, b) { return a.start - b.start; });
      var cur = null;
      arr.forEach(function (c) {
        if (cur && c.start <= cur.end + 1) {
          cur.end = Math.max(cur.end, c.end);
          cur.mergedIds.push(c.id);
        } else {
          cur = {
            id: c.id, name: c.name, teacher: c.teacher, room: c.room,
            day: c.day, start: c.start, end: c.end, color: c.color,
            weeks: c.weeks, mergedIds: [c.id]
          };
          out.push(cur);
        }
      });
    });
    return out.sort(function (a, b) { return a.day - b.day || a.start - b.start; });
  }
  /** 「崇德楼106」→ ['崇德楼','106']，楼名与房号分两行显示（参考图就是这样） */
  function splitRoom(text) {
    var m = String(text || '').match(/^(.*?[楼栋馆舍])(.*)$/);
    if (!m) return [String(text || ''), ''];
    return [m[1], String(m[2] || '').trim()];
  }
  /** 切周动画：像翻书一样，新的一周从侧边带一点 3D 转场滑进来 */
  function animateWeek(dir) {
    try {
      var tt = document.querySelector('.tt');
      var bar = document.querySelector('.weekbar');
      if (!tt || !tt.animate) return;
      var from = dir > 0 ? 26 : -26;
      var rot = dir > 0 ? 9 : -9;
      tt.style.transformOrigin = dir > 0 ? 'left center' : 'right center';
      tt.animate([
        { transform: 'perspective(900px) translateX(' + from + '%) rotateY(' + rot + 'deg)', opacity: 0.25 },
        { transform: 'perspective(900px) translateX(0) rotateY(0)', opacity: 1 }
      ], { duration: 340, easing: 'cubic-bezier(.22,1,.3,1)' });
      if (bar && bar.animate) {
        bar.animate([
          { transform: 'translateX(' + (from / 2) + '%)', opacity: 0.3 },
          { transform: 'none', opacity: 1 }
        ], { duration: 260, easing: 'cubic-bezier(.22,1,.3,1)' });
      }
    } catch (e) { }
  }
  /* 课表格子里位置太窄，楼名用简称；详情页仍是全称 */
  function shortRoom(room) {
    var t = String(room || '')
      .replace('第二公共教学楼', '二公教')
      .replace('第一公共教学楼', '一公教')
      .replace('公共教学楼', '公教楼');
    // 只留「楼名 + 房号」：「崇德楼1-503嵌入式技术实训室」→「崇德楼1-503」
    var m = t.match(/^(.*?[楼栋馆舍])[^0-9]{0,6}(\d{1,4}(?:[-－]\d{1,4})?[A-Za-z]?)/);
    if (m) {
      var short = m[1] + m[2];
      if (short.length >= 4 && short.length < t.length) return short;
    }
    return t;
  }

  /* ================= 渲染 ================= */
  function render(opts) {
    var now = new Date();
    var week = activeWeek();
    var view = el('view');
    var keep = view.scrollTop;
    var html;

    if (ui.tab === 'course') html = viewCourse(now, week);
    else if (ui.tab === 'agenda') html = viewAgenda(now);
    else if (ui.tab === 'study') html = viewStudy(now);
    else if (ui.tab === 'life' || ui.tab === 'dorm') html = viewLife(now);
    else html = viewMe();

    view.innerHTML = html;
    view.scrollTop = (opts && opts.top) ? 0 : keep;

    Array.prototype.forEach.call(document.querySelectorAll('#tabbar button'), function (b) {
      b.classList.toggle('on', b.getAttribute('data-tab') === ui.tab);
    });
    // 指示块要在布局完成后量位置；下一帧再算一次，避免字体/图标还没落位
    layoutTabInd();
    requestAnimationFrame(function () { layoutTabInd(); });
    pushWidget(now, week);
  }

  /** 把下一节课 / 今日概览写给原生桌面小组件（没有原生壳时静默跳过） */
  /** 组装小组件要的数据（H5 与原生都能取） */
  function widgetPayload(now, week) {
    var info = nextCourseInfo(now, week);
    var payload;
    if (info.live) {
      payload = { state: 'live', title: info.live.c.name, room: shortRoom(info.live.c.room) || '',
        time: L.fmtMin(info.live.r.start) + '-' + L.fmtMin(info.live.r.end),
        left: L.fmtMin(info.live.r.end - info.nowM) + ' 后下课' };
    } else if (info.next) {
      payload = { state: 'soon', title: info.next.c.name, room: shortRoom(info.next.c.room) || '',
        time: L.fmtMin(info.next.r.start) + '-' + L.fmtMin(info.next.r.end),
        left: '还有 ' + (info.next.r.start - info.nowM) + ' 分钟' };
    } else {
      var ahead = firstCourseAhead(now, week);
      payload = { state: 'idle', title: ahead ? ahead.c.name : '今天没课',
        room: ahead ? (shortRoom(ahead.c.room) || '') : '',
        time: ahead ? (ahead.label + ' ' + L.fmtMin((L.courseRange(ahead.c, P()) || {}).start)) : '',
        left: info.list.length ? '今天的课已上完' : '好好休息' };
    }
    payload.count = info.list.length;
    payload.week = week;
    // 当日课表（小组件列表版直接用这个，最多 4 条）
    payload.items = (info.list || []).slice(0, 4).map(function (c) {
      var r = L.courseRange(c, P()) || {};
      return {
        t: r.known ? L.fmtMin(r.start) : '',
        n: c.name,
        r: shortRoom(c.room) || '',
        c: c.color || 'sky'
      };
    });
    payload.day = info.dayLabel || '今天';
    payload.date = info.dateLabel || '';
    payload.updated = L.fmtMin(now.getHours() * 60 + now.getMinutes());
    payload.hint = '学校系统 06:00–23:00 开放';
    // 倒计时：live=还剩多久下课；soon=距上课多久；idle=0
    payload.remain = 0;
    payload.endAt = 0;
    payload.startAt = 0;
    payload.prog = 0;
    if (info.live) {
      payload.remain = Math.max(0, info.live.r.end - info.nowM);
      payload.endAt = now.getTime() + payload.remain * 60000;
      var span = Math.max(1, info.live.r.end - info.live.r.start);
      payload.prog = Math.min(100, Math.round((info.nowM - info.live.r.start) * 100 / span));
    } else if (info.next) {
      payload.remain = Math.max(0, info.next.r.start - info.nowM);
      payload.startAt = now.getTime() + payload.remain * 60000;
    }
    return payload;
  }

  /** 原生侧（Java）直接调的入口，返回字符串 */
  window.__tguWidget = function () {
    try { return JSON.stringify(widgetPayload(new Date(), activeWeek())); } catch (e) { return ''; }
  };

  function pushWidget(now, week) {
    try {
      if (!window.TguNative || !window.TguNative.updateWidget) return;
      window.TguNative.updateWidget(JSON.stringify(widgetPayload(now, week)));
    } catch (e) { }
  }
  function setTab(tab) {
    if (tab === 'study') syncCxStatus();
    if (tab === 'dorm') tab = 'life';   // 老入口兼容
    if (ui.tab === tab) { render({ top: true }); return; }
    var dir = tabIndex(tab) > tabIndex(ui.tab) ? 'to-left' : 'to-right';
    ui.tab = tab;
    ui.selDay = null;
    render({ top: true });
    animTab(dir);
  }

  function tabIndex(tab) {
    var order = ['course', 'agenda', 'study', 'life', 'me'];
    var i = order.indexOf(tab);
    return i < 0 ? 0 : i;
  }

  /** 切页动画：内容淡入 + 轻微横移，方向跟 tab 位置一致 */
  function animTab(dir) {
    try {
      var v = el('view');
      if (!v || !v.animate) return;
      var dx = dir === 'to-left' ? 18 : -18;
      v.animate([
        { opacity: 0, transform: 'translateX(' + dx + 'px)' },
        { opacity: 1, transform: 'translateX(0)' }
      ], { duration: 260, easing: 'cubic-bezier(.22,1,.36,1)' });
    } catch (e) { }
  }

  /* ---------- 课程 ---------- */

  /** 今天/下一节课的摘要，给课程页顶部状态卡用 */
  function nextCourseInfo(now, week) {
    var today = L.isoWeekday(now) + 1;
    var list = L.coursesOfDay(state.courses, week, today);
    var nowM = nowMinutes(now);
    var live = null, next = null;
    list.forEach(function (c) {
      var r = L.courseRange(c, P());
      if (!r.known) return;
      if (nowM >= r.start && nowM < r.end) live = { c: c, r: r };
      else if (nowM < r.start && (!next || r.start < next.r.start)) next = { c: c, r: r };
    });
    return { list: list, live: live, next: next, nowM: nowM,
      dayLabel: ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][now.getDay()],
      dateLabel: (now.getMonth() + 1) + '月' + now.getDate() + '日' };
  }

  /** 找往后 7 天里的第一节课（跨周也算） */
  function firstCourseAhead(now, week) {
    var today = L.isoWeekday(now) + 1;
    var w = week;
    for (var i = 1; i <= 7; i++) {
      var d = today + i;
      if (d > 7) { d -= 7; w += 1; }
      var list = L.coursesOfWeek(state.courses, w).filter(function (c) { return c.day === d; })
        .sort(function (x, y) { return x.start - y.start; });
      if (list.length) {
        var days = ['一', '二', '三', '四', '五', '六', '日'];
        return { c: list[0], label: (i === 1 ? '明天' : '周' + days[d - 1]) };
      }
    }
    return null;
  }

  /** 顶部状态卡：上课中 / 下一节课倒计时 / 今天上完了 / 今天没课 */
  function statusCard(now, week) {
    var info = nextCourseInfo(now, week);
    var count = info.list.length;
    var tag, head, title, sub;

    if (info.live) {
      tag = '上课中';
      head = '还剩 ' + L.fmtMin(info.live.r.end - info.nowM);
      title = info.live.c.name;
      sub = [info.live.c.teacher, shortRoom(info.live.c.room)].filter(Boolean).join(' · ') || '正在上课';
    } else if (info.next) {
      var mins = info.next.r.start - info.nowM;
      tag = mins <= 45 ? '马上上课' : '下一节课';
      head = mins >= 60 ? ('还有 ' + Math.floor(mins / 60) + ' 小时 ' + (mins % 60) + ' 分') : ('还有 ' + mins + ' 分钟');
      title = info.next.c.name;
      sub = [info.next.c.teacher, shortRoom(info.next.c.room)].filter(Boolean).join(' · ');
    } else {
      var ahead = firstCourseAhead(now, week);
      tag = '今天';
      head = count ? ('今天 ' + count + ' 节 · 已上完') : '没有课';
      title = count ? '今天的课都上完了' : '今天没有课';
      sub = ahead ? (ahead.label + ' ' + L.fmtMin((L.courseRange(ahead.c, P()) || {}).start) + ' · ' + ahead.c.name)
        : '这一周都没有课，好好休息';
    }

    return '<button class="status-card" data-act="tab" data-tab="agenda">' +
      '<div class="sc-top"><span class="sc-tag">' + tag + '</span>' +
        '<span class="sc-count">今天 ' + count + ' 节</span>' +
        '<span class="sc-head">' + esc(head) + '</span></div>' +
      '<div class="sc-title">' + esc(title) + '</div>' +
      (sub ? '<div class="sc-sub">' + esc(sub) + '</div>' : '') +
      '</button>';
  }

  function viewCourse(now, week) {
    var today = L.isoWeekday(now) + 1;
    var weekCourses = mergeConsecutive(L.coursesOfWeek(state.courses, week));
    // 时间轴固定按作息节数铺满（多数是 13 节），没有课的节次也照常显示，
    // 避免「第 13 节没课就被截掉」这种看起来时间不统一的问题
    var periods = P();
    var rows = Math.max(periods.length, 13);
    weekCourses.forEach(function (c) { rows = Math.max(rows, c.end); });
    rows = Math.min(rows, Math.max(periods.length, 13));

    var monday = L.dateOfWeek(state.semester.start, week, 1);
    var head = '<div class="tt-head"><div class="tt-month"><b>' + L.monthOf(monday) + '</b><span>' + L.monthEn(monday) + '</span></div>';
    for (var d = 1; d <= 7; d++) {
      var dt = L.dateOfWeek(state.semester.start, week, d);
      var on = L.sameDay(dt, now);
      var has = L.coursesOfWeek(state.courses, week).some(function (c) { return c.day === d; });
      head += '<div class="tt-day' + (on ? ' on' : '') + '"><span>' + (on ? '今' : '一二三四五六日'.charAt(d - 1)) + '</span><b>' + L.dayNum(dt) + '</b>' +
        '<i' + (has ? ' class="has"' : '') + '></i></div>';
    }
    head += '</div>';

    var bg = '<div class="tt-grid bg"><div class="today-col" style="grid-area:1/' + (today + 1) + '/' + (rows + 1) + '/' + (today + 2) + '"></div>';
    for (var r = 1; r <= rows; r++) {
      var p = L.periodOf(P(), r);
      var tl = (p && p.start) ? '<span>' + p.start + '</span><span>' + p.end + '</span>' : '';
      bg += '<div class="tt-t" style="grid-area:' + r + '/1"><b>' + r + '</b>' + tl + '</div>';
      for (var c = 1; c <= 7; c++) {
        bg += '<i class="cell c' + c + '" style="grid-area:' + r + '/' + (c + 1) + '"></i>';
      }
    }
    bg += '</div>';

    var cards = '<div class="tt-grid cards">';
    weekCourses.forEach(function (co) {
      // 正在上的课：今天 + 当前时间落在这一节里
      var nowM = now.getHours() * 60 + now.getMinutes();
      var range = L.courseRange(co, P()) || {};
      var live = (co.day === today && range.start != null && nowM >= range.start && nowM < range.end);
      cards += '<button class="tt-card c-' + (co.color || 'sky') + (live ? ' now' : '') + '" data-act="course" data-id="' + esc(co.id) + '"' +
        ' style="grid-area:' + co.start + '/' + (co.day + 1) + '/' + (co.end + 1) + '/' + (co.day + 2) + '">' +
        '<b class="tt-name">' + esc(co.name) + '</b>' +
        '<small class="tt-meta">' +
          (co.teacher ? '<i class="tt-tch">' + esc(co.teacher) + '</i>' : '') +
          (co.room ? (function () {
            var r = splitRoom(shortRoom(co.room));
            return '<i class="tt-room"><i class="tt-bld">' + esc(r[0]) + '</i>' +
              (r[1] ? '<i class="tt-num">' + esc(r[1]) + '</i>' : '') + '</i>';
          })() : '') +
        '</small>' +
        '</button>';
    });
    cards += '</div>';

    // 顶部待办卡：优先用学习通的作业/通知，没有就用本地待办
    var task = state.todos.filter(function (x) { return !x.done; })[0] || state.todos[0];
    var cxNotices = (state.cx && state.cx.notices) || [];
    var cxUnread = cxNotices.filter(function (n) { return n.unread; });
    var cxTop = cxUnread[0] || cxNotices[0];
    var taskHtml = '';
    if (cxTop) {
      var dl = deadlineText(cxTop);
      taskHtml = '<button class="task" data-act="cx-notices">' +
        '<div class="top"><span class="tag">作业</span><span class="course">' + esc(cxTop.sender || '学习通') + '</span>' +
          (dl ? '<span class="cx-dl">' + dl + '</span>' : '') + '</div>' +
        '<div class="title">' + esc(cxTop.title || '') + '</div>' +
        '<div class="foot"><span class="pill">' + cxUnread.length + ' 项待办 · ' + cxNotices.length + ' 条通知</span>' +
          '<span class="up">上滑看下节课 ↑</span></div>' +
        '</button>';
    } else if (task) {
      taskHtml = '<button class="task" data-act="notify">' +
        '<div class="top"><span class="tag">作业</span><span class="course">' + esc(task.course) + '</span></div>' +
        '<div class="title">《' + esc(task.course) + '》' + esc(task.title) + '</div>' +
        '<div class="foot"><span class="pill">' + L.agoLabel(state.lastSync, now) + '</span><span class="up">上滑看下节课 ↑</span></div>' +
        '</button>';
    }

    var statusHtml = statusCard(now, week);

    var greetText = L.greeting(now.getHours()) + '，'
      + (state.profile.name ? esc(state.profile.name) + '同学' : '同学');
    var greet = '<div class="greet"><span class="leaf">🍃</span><div>' +
        '<h1>' + greetText + '</h1>' +
        '<div class="meta"><span>' + L.dayLabel(now) + ' · ' + esc(state.profile.city) + '</span></div>' +
        (state.quote ? '<div class="quote">「' + esc(state.quote) + '」</div>' : '') +
      '</div><div class="fab-row">' +
        '<button class="fab" data-act="jw" data-mode="admin" data-refresh="1" aria-label="刷新课表">⟳</button>' +
        '<button class="fab" data-act="quick" aria-label="更多">+</button>' +
      '</div></div>';

    if (!state.courses.length) {
      return greet +
        '<div class="card" style="text-align:center;padding:28px 18px">' +
          '<div style="font-size:34px">🗓️</div>' +
          '<div style="font-weight:750;font-size:18px;margin-top:10px">还没有课表</div>' +
          '<p class="card-desc" style="margin-top:6px">登录学校门户，进到「学期理论课表」页，点右上角「获取」，课表会自动排进来。</p>' +
          '<button class="btn block blue" data-act="jw" data-mode="admin" style="margin-top:16px">登录门户同步</button>' +
          '<button class="btn block" data-act="open" data-url="' + esc((state.links && state.links.timetable) || '') + '" style="margin-top:9px">直接打开教务课表</button>' +
        '</div>' +
        '<div class="foot">也可以点右上角 + 手动加课</div>';
    }

    var backChip = week !== currentWeek()
      ? '<div style="margin:-2px 0 10px"><button class="chip" data-act="week-now">回到第 ' + currentWeek() + ' 周</button></div>'
      : '';

    // 学校系统服务时间提示（23:00 关，06:00 开）
    var svcNote = '<div class="svc-note">学校系统服务时间 06:00–23:00，其余时段登录/同步会失败</div>';

    var isSample = weekCourses.length > 0 && weekCourses.every(function (c) {
      return String(c.id).indexOf('jw') !== 0;
    });
    // 每周自动同步的提示；点一下可以立刻获取
    var syncAge = state.lastSync ? (Date.now() - state.lastSync) : Infinity;
    var syncDays = Math.floor(syncAge / 86400000);
    var syncText = isSample ? '示例课表 · 点这里登录教务同步'
      : (syncDays <= 0 ? '今天已同步 · 点这里刷新'
        : (syncDays < 7 ? (syncDays + ' 天前同步 · 每周自动更新') : '本周还没同步 · 点这里获取'));
    var syncChip = '<div class="sync-row"><button class="chip" data-act="jw" data-refresh="1">⟳ ' + syncText + '</button></div>';

    return greet +
      statusHtml +
      '<div class="weekbar"><div class="wk"><b>第 <em>' + week + '</em> 周</b><span>' + esc(state.semester.label) + '</span></div>' +
        '<div class="wk-nav">' +
          '<button data-act="search" aria-label="搜索课程">⌕</button>' +
          '<button data-act="arrange" aria-label="排课" class="' + (ui.arrange ? 'on' : '') + '">＋</button>' +
        '</div></div>' +
      (ui.arrange ? '<div class="arrange-tip">在网格上按住往上下拖，圈出节次；松手后填课程名</div>' : '') +
      backChip +
      svcNote +
      syncChip +
      '<div class="tt' + (ui.arrange ? ' arranging' : '') + '" data-week="' + week + '">' + head +
        '<div class="tt-body" data-rows="' + rows + '" style="--rows:' + rows + '">' + bg + cards +
        '<div class="tt-draft" id="ttDraft" hidden></div></div></div>' +
      (weekCourses.length ? '' : '<div class="empty"><div class="em">🏖️</div><p>第 ' + week + ' 周没有课</p></div>') +
      '<button class="fab-now" data-act="week-now" aria-label="回到今天">今</button>' +
      '<div class="foot">点课程看详情，详情里可编辑或删除</div>';
  }

  /** 无课表课程（军训 / 网课 / 实践这类排不进网格的），单独列一块，免得看起来"少了课" */
  function unscheduledCard() {
    var list = state.unscheduled || [];
    if (!list.length) return '';
    var rows = list.map(function (u) {
      return '<div class="row"><span class="ic">📌</span><div class="lb"><b>' + esc(u.name) + '</b>' +
        '<span>' + esc([u.teacher, u.cls].filter(Boolean).join(' · ') || '没有排进课表网格') + '</span></div></div>';
    }).join('');
    return '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">📌</span>无课表课程 · ' +
      list.length + ' 门</div>' + rows + '</div>';
  }

  /* ---------- 日程 ---------- */
  function viewAgenda(now) {
    // 日程只跟"今天"走：不随课表翻周、不记上次选的星期
    var week = currentWeek();
    var today = L.isoWeekday(now) + 1;
    var sel = today;
    var selDate = L.dateOfWeek(state.semester.start, week, sel);
    var isToday = L.sameDay(selDate, now);
    var list = L.coursesOfDay(state.courses, week, sel);
    var nowM = nowMinutes(now);
    var next = isToday ? L.nextCourse(list, P(), now) : null;

    // 固定显示"今天"，不给切换（翻周是课表页的事）
    var strip = '<div class="agenda-today"><b>' + L.weekdayCN(now) + ' · ' + L.dayNum(now) + '</b>' +
      '<span>第 ' + week + ' 周 · 只看今天</span></div>';

    // 只放大「正在进行」的那节；没在上课就不放大，未来课一律不进大卡
    var liveCourse = null;
    if (isToday) {
      list.forEach(function (c) {
        var r0 = L.courseRange(c, P());
        if (r0.known && nowM >= r0.start && nowM < r0.end) liveCourse = c;
      });
    }

    var hero = '';
    if (liveCourse) {
      var rg = L.courseRange(liveCourse, P());
      var occ = L.occurrence(state.courses, liveCourse, week);
      var timeTxt = L.courseTimeLabel(liveCourse, P());
      hero = '<button class="hero-card" data-act="course" data-id="' + esc(liveCourse.id) + '">' +
        '<div class="r1"><span><i class="dot"></i>正在进行</span>' +
          '<span>还剩 ' + L.durationText(Math.max(1, rg.end - nowM)) + ' 下课</span></div>' +
        '<h2>' + esc(liveCourse.name) + '</h2>' +
        '<div class="r2">' + (timeTxt ? '<span>' + timeTxt + '</span>' : '') +
          '<span class="badge">第 ' + liveCourse.start + '-' + liveCourse.end + ' 节</span>' +
          (occ.total > 1 ? '<span class="badge">本周第 ' + occ.index + '/' + occ.total + ' 次</span>' : '') + '</div>' +
        '<div class="r3">📍 ' + esc(liveCourse.room || '地点待定') + (liveCourse.teacher ? '<span class="sep">·</span>' + esc(liveCourse.teacher) : '') + '</div>' +
        '</button>';
    }

    var tl = '', inserted = false;
    var hasTimes = false;
    list.forEach(function (c) { if (L.courseRange(c, P()).known) hasTimes = true; });

    list.forEach(function (co) {
      var st = L.courseState(co, P(), now);
      if (isToday && hasTimes && !inserted && st !== 'done' && st !== 'none') {
        tl += '<div class="now-line">现在</div>';
        inserted = true;
      }
      tl += timelineRow(co, st, !!(next && next.id === co.id), week);
    });
    if (isToday && hasTimes && !inserted && list.length) tl += '<div class="now-line">现在</div>';

    var wrap = function (key, title, desc) {
      return '<div class="row"><div class="lb"><b>' + title + '</b><span>' + desc + '</span></div>' +
        '<span class="switch"><input type="checkbox" data-toggle="' + key + '"' + (state.settings[key] ? ' checked' : '') + '><i></i></span></div>';
    };

    // 今天 / 本周 两个切换（默认今天）
    var rangeChips = '<div class="range-chips">' +
      '<button data-act="agenda-range" data-all="0" class="' + (ui.agendaAll ? '' : 'on') + '">今天</button>' +
      '<button data-act="agenda-range" data-all="1" class="' + (ui.agendaAll ? 'on' : '') + '">本周</button>' +
      '</div>';

    if (ui.agendaAll) {
      var weekTl = '';
      for (var dd = 1; dd <= 7; dd++) {
        var dayDate = L.dateOfWeek(state.semester.start, week, dd);
        var dayList = L.coursesOfDay(state.courses, week, dd) || [];
        var isNow = L.sameDay(dayDate, now);
        weekTl += '<div class="day-sec' + (isNow ? ' today' : '') + '"><div class="day-hd">' +
          '<b>' + L.weekdayCN(dayDate) + '</b><span>' + L.dayNum(dayDate) + ' 号' +
          (isNow ? ' · 今天' : '') + ' · ' + dayList.length + ' 节</span></div>';
        if (!dayList.length) {
          weekTl += '<div class="day-empty">没课</div>';
        } else {
          weekTl += '<div class="tl">';
          dayList.forEach(function (co) {
            // 只有「今天」这一列才可能有进行中/已结束；别的日期一律中性显示
            weekTl += timelineRow(co, isNow ? L.courseState(co, P(), now) : 'none', false, week);
          });
          weekTl += '</div>';
        }
        weekTl += '</div>';
      }
      return '<div class="page-title">日程</div>' +
        '<div class="page-sub">第 ' + week + ' 周 · 本周全部课程</div>' +
        rangeChips + weekTl +
        '<div class="sec-title">上课提醒</div>' +
        '<div class="rows">' +
          wrap('remind', '开启上课提醒', '课前与上课时通过通知提醒') +
          wrap('notifyBefore', '课前提醒', '提前 ' + (state.settings.remindMinutes || 10) + ' 分钟提醒') +
          wrap('notifyOnStart', '上课时刻提醒', '打铃时提醒一次') +
        '</div>' +
        '<div class="foot">提醒走系统通知；后台也能收到。</div>';
    }

    return '<div class="page-title">日程</div>' +
      '<div class="page-sub">' + L.dayLabel(selDate) + ' · 第 ' + week + ' 周 · ' + list.length + ' 节课</div>' +
      rangeChips + strip + hero +
      (list.length ? '<div class="tl">' + tl + '</div>'
        : '<div class="empty"><div class="em">🌤️</div><p>这天没课，去图书馆坐坐</p></div>') +
      '<div class="sec-title">上课提醒</div>' +
      '<div class="rows">' +
        wrap('remind', '开启上课提醒', '课前与上课时通过通知提醒') +
        wrap('notifyBefore', '课前提醒', '提前 ' + (state.settings.remindMinutes || 10) + ' 分钟提醒') +
        wrap('notifyOnStart', '上课时刻提醒', '打铃时提醒一次') +
      '</div>' +
      '<div class="foot">网页版通知需保持页面在前台；后台推送要装成 App。</div>';
  }

  function timelineRow(co, st, isNext, week) {
    var r = L.courseRange(co, P());
    var occ = L.occurrence(state.courses, co, week);
    var badge = st === 'live' ? '<span class="badge">进行中</span>'
      : (isNext ? '<span class="badge">下一节</span>' : '');
    return '<div class="tl-row ' + st + '">' +
      '<div class="tl-time">' + (r.known
        ? '<b>' + L.fmtMin(r.start) + '</b><span>' + L.fmtMin(r.end) + '</span>'
        : '<b>' + co.start + '-' + co.end + '</b><span>节</span>') + '</div>' +
      '<div class="tl-rail"><i></i></div>' +
      '<button class="tl-card" data-act="course" data-id="' + esc(co.id) + '">' +
        '<div class="hd"><b>' + esc(co.name) + '</b>' + badge + '</div>' +
        '<div class="meta"><span>📍 ' + esc(co.room || '待定') + '</span>' +
          (co.teacher ? '<span>👤 ' + esc(co.teacher) + '</span>' : '') + '</div>' +
        '<div class="weeks">第 ' + co.start + '-' + co.end + ' 节 · 第 ' + co.weeks[0] + '-' + co.weeks[1] + ' 周' +
          (occ.total > 1 ? ' · 本周第 ' + occ.index + '/' + occ.total + ' 次' : '') + '</div>' +
      '</button></div>';
  }

  /* ---------- 宿舍 ---------- */
  function viewDorm() {
    var list = state.dorm || [];
    var rows = list.map(function (d) {
      var src = d.source === 'student' ? '门户' : '门户';
      var sub = [src, d.date, d.level, d.note].filter(Boolean).join(' · ');
      return '<div class="row"><span class="lb"><b>' + esc(d.room) + '</b><span>' + esc(sub) + '</span></span>' +
        '<span class="rt">' + (d.score == null ? '—' : esc(d.score) + ' 分') + '</span></div>';
    }).join('');

    return '<div class="page-title">宿舍</div>' +
      '<div class="page-sub">宿舍卫生</div>' +
      '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">🧹</span>宿舍卫生</div>' +
      '<p class="card-desc">' + (list.length
        ? ('最新一条：' + esc(list[0].room) + ' · ' + (list[0].score == null ? '—' : list[0].score + ' 分') + (list[0].date ? ' · ' + esc(list[0].date) : ''))
        : '还没有记录。在门户「宿舍服务 → 宿舍卫生」页点抓取。') + '</p>' +
      '<div style="margin-top:12px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="jw" data-mode="dorm">获取最新数据</button>' +
        (list.length ? '<button class="btn ghost" data-act="dorm">看明细</button>' : '') +
      '</div></div>' +
      
      (list.length ? '<div class="sec-title">卫生记录</div><div class="rows">' + rows + '</div>' : '');
  }

  /* ---------- 学习 ---------- */
  /** 生活：四级倒计时 + 一卡通/图书馆 + 取快递身份码 */
  function viewLife(now) {
    var cardUrl = (state.links && state.links.card) || '';
    var libUrl = (state.links && state.links.library) || '';

    var lifeRows = row('💳', '一卡通', '余额与消费（门户直达）', 'open', 'data-url="' + esc(cardUrl) + '"') +
      row('📚', '图书馆', '借阅与续借（门户直达）', 'open', 'data-url="' + esc(libUrl) + '"');

    // 两个身份码直接跳各自的官方入口（系统浏览器 → 唤起 App）。
    // 淘宝/拼多多的取件身份码是它们自己的小程序页，WebView 里打不开。
    

    // 直接按 App 的 scheme 唤起（移植自 pickup-code-launcher）：
    // taobao://…/tbopen?h5Url=<身份码页>、pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE
    // 两段式：先「快速打开取件码」，再「查看待取」——和 pickup-code-launcher 的分组一致
    var pickupRow = function (key, mark, title, sub) {
      return '<button class="pk-row ' + mark + '" data-act="pickup" data-key="' + key + '">' +
        '<span class="pk-badge">' + title.slice(0, 1) + '</span>' +
        '<span class="pk-lb"><b>' + title + '</b><span>' + sub + '</span></span>' +
        '<span class="chev">›</span></button>';
    };

    var pickupInner = '<div class="pk-grid2">' +
      pkMini('cainiao', 'cn', '菜鸟取件', '身份码') +
      pkMini('taobao', 'tb', '淘宝取件', '身份码') +
      pkMini('pinduoduo', 'pdd', '拼多多取件', '身份码') +
      pkMini('taobao_pending', 'tb', '淘宝待取', '待取列表') +
      pkMini('pinduoduo_pending', 'pdd', '拼多多待取', '待取列表') +
      pkMini('jd', 'jd', '京东待取', '订单列表') +
      '</div>';

    // 生活页：宿舍（原「宿舍」页整块搬过来）→ 校园生活 → 快递
    return '<div class="page-title">生活</div>' +
      '<div class="page-sub">' + esc(state.profile.school) + ' · 第 ' + currentWeek() + ' 周</div>' +
      dormSection() +
      '<div class="card" style="margin-top:16px">' +
        '<div class="card-hd"><span class="ic">🏫</span>校园生活</div>' +
        '<div class="rows">' + lifeRows + '</div>' +
      '</div>' +
      pgCard() +
      '<div class="card" style="margin-top:18px">' +
        '<div class="card-hd"><span class="ic">📦</span>快递</div>' +
        '<p class="card-desc">没装对应 App 时会退回它自己的网页</p>' +
        pickupInner +
      '</div>';
  }

  /** 洗衣（胖乖生活）：扫码/机器码 → 设备状态 + 套餐，纯接口，不开网页 */
  function pgCard() {
    var pg = state.pg || {};
    var d = pg.device || null;
    var statusMap = {
      idle: ['空闲', '#1f9d55'], running: ['使用中', '#c2410c'], reserved: ['已预约', '#2563eb'],
      offline: ['离线', '#6b7280'], fault: ['故障', '#b91c1c'], disabled: ['停用', '#6b7280'], unknown: ['未知', '#6b7280']
    };
    var st = d ? (statusMap[d.status] || statusMap.unknown) : null;
    var head = '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">🧺</span>洗衣（胖乖）' +
      (d && st ? '<span class="cx-badge" style="background:' + st[1] + '22;color:' + st[1] + '">' + st[0] +
        (d.status === 'running' && d.remain ? ' ' + d.remain + ' 分钟' : '') + '</span>' : '') + '</div>';

    var logged = true;
    try { logged = !(window.TguNative && window.TguNative.pgLogged) || window.TguNative.pgLogged(); } catch (e) { logged = true; }
    if (!logged) {
      return head +
        '<p class="card-desc">第一次用要绑一次手机号（只用来查设备，不会外传）。</p>' +
        '<input class="cx-in" id="pg-phone" placeholder="手机号" inputmode="numeric" style="margin-top:10px">' +
        '<div style="display:flex;gap:9px;margin-top:10px">' +
          '<input class="cx-in" id="pg-code2" placeholder="短信验证码" inputmode="numeric" style="flex:1">' +
          '<button class="btn ghost" style="width:120px" data-act="pg-send">发验证码</button>' +
        '</div>' +
        '<button class="btn primary block" style="margin-top:10px" data-act="pg-login">登录胖乖</button>' +
        '</div>';
    }

    var body;
    if (!d) {
      body = '<p class="card-desc">扫洗衣机上的码，把整条链接粘进来，或直接填机器码，就能看这台机现在空不空。</p>';
    } else {
      var skuRows = (d.skus || []).slice(0, 4).map(function (s) {
        var price = s.discountPrice || s.price || '';
        var act = '<button class="chip" data-act="pg-buy" data-goods="' + esc(d.goodsId || '') +
          '" data-sku="' + esc(s.skuId || '') + '" data-org="' + esc(d.orgId || '') +
          '" data-name="' + esc(d.name || '') + '">下单</button>';
        return '<div class="row"><span class="lb"><b>' + esc(s.name || '套餐') + '</b><span>' + esc(s.feature || '') +
          '</span></span><span class="rt">¥' + esc(price) + ' ' + act + '</span></div>';
      }).join('');
      body = '<div class="rows">' +
        '<div class="row"><span class="lb"><b>' + esc(d.name || '设备') + '</b><span>' + esc(d.orgName || '') + '</span></span>' +
        '<span class="rt">' + (st ? st[0] : '') + '</span></div>' +
        (d.status === 'running' && d.remain ? '<div class="row"><span class="lb"><b>还剩 ' + d.remain + ' 分钟</b><span>洗完记得及时取</span></span></div>' : '') +
        (d.errMsg ? '<div class="row"><span class="lb"><b>设备提示</b><span>' + esc(d.errMsg) + '</span></span></div>' : '') +
        (d.tel ? '<div class="row"><span class="lb"><b>客服</b><span>' + esc(d.tel) + '</span></span></div>' : '') +
        '</div>' +
        (skuRows ? '<div class="card-desc" style="margin:10px 0 6px">可选套餐</div><div class="rows">' + skuRows + '</div>' : '');
    }

    return head +
      '<input class="cx-in" id="pg-code" placeholder="粘贴扫码链接 / 机器码" value="' + esc(pg.code || '') + '" style="margin-top:10px">' +
      '<div style="display:flex;gap:9px;margin-top:10px">' +
        '<button class="btn primary" style="flex:1" data-act="pg-query">查这台机器</button>' +
        '<button class="btn ghost" style="flex:1" data-act="pg-scan">扫码</button>' +
        (d ? '<button class="btn ghost" style="flex:1" data-act="pg-clear">清空</button>' : '') +
      '</div>' +
      '<div id="pg-result" style="margin-top:12px">' + body + '</div>' +
      (pg.order && pg.order.orderNo ?
        '<div style="margin-top:12px;padding:10px 12px;border-radius:12px;background:rgba(47,107,221,.07);border:1px solid rgba(47,107,221,.16)">' +
          '<div style="font-size:12.5px;color:#2f4a7a;margin-bottom:8px">订单 ' + esc(pg.order.orderNo) + ' · 待支付/进行中</div>' +
          '<div style="display:flex;gap:9px">' +
            '<button class="btn primary" style="flex:1" data-act="pg-pay" data-pt="2">余额支付</button>' +
            '<button class="btn ghost" style="flex:1" data-act="pg-pay" data-pt="13">支付宝</button>' +
          '</div>' +
          '<div style="display:flex;gap:9px;margin-top:8px">' +
            '<button class="btn ghost" style="flex:1" data-act="pg-paid">我付好了</button>' +
          '</div>' +
        '</div>'
        : '') +
      '</div>';
  }

  window.__pgSend = function (json) {
    var r = {}; try { r = JSON.parse(json || '{}'); } catch (e) { }
    toast(r.msg || (r.ok ? '验证码已发送' : '发送失败'));
  };
  window.__pgLogin = function (json) {
    var r = {}; try { r = JSON.parse(json || '{}'); } catch (e) { }
    toast(r.msg || (r.ok ? '登录成功' : '登录失败'));
    if (r.ok) { render({ top: false }); }
  };
  window.__pgBuy = function (json) {
    var r = {}; try { r = JSON.parse(json || '{}'); } catch (e) { }
    if (!r.ok) {
      if (r.incompleteOrderId) toast('你有一笔未支付的订单，先去付或撤销');
      else toast(r.msg || '下单失败');
      return;
    }
    state.pg = state.pg || {};
    state.pg.order = { orderNo: r.orderNo, payType: 13, goodsId: (state.pg.pending || {}).goodsId,
      name: (state.pg.pending || {}).name };
    save();
    render({ top: false });
    toast('订单已创建，选支付方式');
  };

  window.__pgPay = function (json) {
    var r = {}; try { r = JSON.parse(json || '{}'); } catch (e) { }
    var o = (state.pg && state.pg.order) || {};
    if (r.ok && o.payType === 2) {
      toast('余额支付成功');
      window.__pgPaid(JSON.stringify({ ok: true, paid: true }));
      return;
    }
    if (r.ok && o.payType === 13 && r.prepayParam) {
      var url = 'alipays://platformapi/startapp?appId=20000125&orderSuffix=' + encodeURIComponent(r.prepayParam);
      try { window.TguNative.pgOpen(url); } catch (e) { }
      toast('已拉起支付宝，付完回来点「我付好了」');
      return;
    }
    toast(r.msg || '支付没成功');
  };

  window.__pgPaid = function (json) {
    var r = {}; try { r = JSON.parse(json || '{}'); } catch (e) { }
    if (!r.paid) { toast(r.msg || '还没收到支付'); return; }
    toast('支付成功，开始计时，洗完会通知你');
    var o = (state.pg && state.pg.order) || {};
    if (o.goodsId) { try { window.TguNative.pgWatch(o.goodsId, o.name || '洗衣机'); } catch (e) { } }
    setTimeout(function () {
      try { window.TguNative.pgQuery(o.goodsId || ''); } catch (e) { }
    }, 1500);
    render({ top: false });
  };

  window.__pgWashDone = function (label) {
    toast('「' + (label || '洗衣机') + '」洗好了，记得去取');
  };
  /** 原生查完回调 */
  window.__pgScanResult = function (text) {
    if (!text) return;
    state.pg = state.pg || {};
    state.pg.code = text;
    save();
    render({ top: false });
    try { window.TguNative.pgQuery(text); toast('已识别二维码，正在查这台机器…'); } catch (e) { }
  };
  window.__pgDone = function (json) {
    var r = {};
    try { r = JSON.parse(json || '{}'); } catch (e) { r = {}; }
    state.pg = state.pg || {};
    if (r.ok) {
      state.pg.device = r;
      toast('设备：' + (r.name || '') + ' · ' + (r.status === 'idle' ? '空闲' : (r.status === 'running' ? ('使用中 ' + r.remain + ' 分钟') : r.status)));
    } else {
      state.pg.device = null;
      toast(r.msg || '查不到这台机器');
    }
    save();
    render({ top: false });
  };
  /** 宿舍：卫生 + 报修 + 记录（从原「宿舍」Tab 迁移过来） */
  function dormSection() {
    var list = state.dorm || [];
    var open = !!(state.life && state.life.dormOpen);
    var show = open ? list : list.slice(0, 1);          // 默认只显示最新一天，其余折叠
    var rows = show.map(function (d) {
      var sub = ['门户', d.date, d.level, d.note].filter(Boolean).join(' · ');
      return '<div class="row"><span class="lb"><b>' + esc(d.room) + '</b><span>' + esc(sub) + '</span></span>' +
        '<span class="rt">' + (d.score == null ? '—' : esc(d.score) + ' 分') + '</span></div>';
    }).join('');
    var more = '';
    if (list.length > 1) {
      more = '<div style="margin-top:10px"><button class="btn ghost block" data-act="dorm-toggle">' +
        (open ? '收起' : ('展开全部 ' + list.length + ' 条')) + '</button></div>';
    }

    return '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">🧹</span>宿舍卫生' +
        (list.length ? '<span class="cx-badge">' + (list[0].score == null ? '—' : list[0].score + ' 分') + '</span>' : '') +
      '</div>' +
      '<p class="card-desc">' + (list.length
        ? ('最新一条：' + esc(list[0].room) + ' · ' + (list[0].score == null ? '—' : list[0].score + ' 分') + (list[0].date ? ' · ' + esc(list[0].date) : ''))
        : '还没有记录。在门户「宿舍服务 → 宿舍卫生」页点抓取。') + '</p>' +
      '<div style="margin-top:12px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="jw" data-mode="dorm">获取最新数据</button>' +
        (list.length ? '<button class="btn ghost" data-act="dorm">看明细</button>' : '') +
      '</div></div>' +
      
      (list.length ? '<div class="sec-title">卫生记录</div><div class="rows">' + rows + '</div>' + more : '');
  }
  /** 拉学习通课程列表（原生走 API，不需要链接） */
  function loadCxCourses(force) {
    if (!(window.TguNative && window.TguNative.cxCourses)) return false;
    if (force && window.TguNative.refreshCourses) { try { window.TguNative.refreshCourses(); } catch (e) { } }
    try { applyCourses(window.TguNative.cxCourses()); } catch (e) { }
    return true;
  }

  /** 原生把课程 JSON 推回来（异步） */
  window.onCxCourses = function (raw) { applyCourses(raw); };

  function applyCourses(raw) {
    var arr = [];
    try { arr = JSON.parse(raw || '[]'); } catch (e) { return; }
    if (!arr || !arr.length) return;
    // 内容没变就不重绘，避免「加载 → 重绘 → 再加载」的闪屏循环
    var key = '';
    try { key = arr.map(function (c) { return c.courseId + ':' + (c.name || '') + ':' + (c.prog ? 'p' : '') + (c.tb || 0); }).join('|'); } catch (e) { return; }
    if (window.__cxKey === key) return;
    window.__cxKey = key;
    window.__cxLoaded = true;
    state.cx = state.cx || {};
    state.cx.studyList = arr;
    save();
    render({ top: false });
  }

  function signCard() {
    var list = (state.cx && state.cx.notices) || [];
    var signs = list.filter(function (n) { return /签到|活动|手势|位置|二维码|签退/.test((n.title || '') + (n.content || '')); });
    var rows = signs.slice(0, 4).map(function (n) {
      return '<div class="row"><span class="lb"><b>' + esc(n.title || '签到') + '</b><span>' + esc(agoText(n.time) || '') + '</span></span>' +
        (n.url ? '<span class="rt"><button class="chip" data-act="cx-sign-open" data-url="' + esc(n.url) + '">去签到</button></span>' : '') + '</div>';
    }).join('');
    var pasted = (state.cx && state.cx.signUrl) || '';
    return '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">✅</span>签到' +
        (signs.length ? '<span class="cx-badge">' + signs.length + ' 个</span>' : '') + '</div>' +
        '<div class="card-desc" id="cx-run-line" style="margin:0 0 6px">准备中…</div>' +
        '<div class="cx-bar"><i id="cx-run-bar" style="width:0%"></i></div>' +
      '</div>' +
      (rows ? '<div class="rows">' + rows + '</div>'
        : '<p class="card-desc">没发现进行中的签到。收到签到通知会自动出现在这里；' +
          '也可以把老师发的签到链接粘到下面。</p>') +
      '<input class="cx-in" data-cx="sign" placeholder="粘贴签到链接（可选）" value="' + esc(pasted) + '" style="margin-top:10px">' +
      '<div style="display:flex;gap:9px;margin-top:12px">' +
        '<button class="btn primary" style="flex:1" data-act="cx-sign">打开签到页</button>' +
        '<button class="btn ghost" style="flex:1" data-act="cx-sign-save">保存链接</button>' +
      '</div>' +
      '<p class="card-desc" style="margin-top:8px">打开后会自动点「签到 / 立即签到」；手势、位置、二维码签到都能跟着走。</p>' +
      '</div>';
  }
  // —— 刷课实时进度（接口刷课，不跳网页）——
  var cxRunTimer = 0;

  // 常驻监听：只要原生在刷课，就把面板亮出来（不依赖按钮点击路径）
  function watchCxRun() {
    if (cxRunTimer) return;
    cxRunTimer = setInterval(function () {
      var st = null;
      try {
        if (window.TguNative && window.TguNative.cxRunState) st = JSON.parse(window.TguNative.cxRunState() || '{}');
      } catch (e) { st = null; }
      if (!st) return;
      var box = document.getElementById('cx-run');
      var line = document.getElementById('cx-run-line');
      var bar = document.getElementById('cx-run-bar');
      if (st.running) {
        if (box && box.style.display === 'none') box.style.display = 'block';
        var pct = st.total > 0 ? Math.min(100, Math.round((st.done || 0) * 100 / st.total)) : 0;
        var kind = st.kind === 'video' ? '🎬 ' : (st.kind === 'doc' ? '📄 ' : '');
        if (line) line.textContent = kind + (st.item || '执行中') + ' · ' + (st.done || 0) + '/' + (st.total || 0) + ' 任务点';
        if (bar) bar.style.width = pct + '%';
      } else if (box && box.style.display !== 'none') {
        box.style.display = 'none';
        try { refreshCxProgress(); } catch (e) { }
      }
    }, 1200);
  }

  function startCxRun(rate) {
    state.cx = state.cx || {};
    state.cxRun = { on: true, rate: rate || 1.5, t0: Date.now() };
    var box = document.getElementById('cx-run');
    if (box) box.style.display = 'block';
    if (cxRunTimer) clearInterval(cxRunTimer);
    cxRunTimer = setInterval(pollCxRun, 1000);
    pollCxRun();
  }

  function stopCxRun() {
    if (cxRunTimer) { clearInterval(cxRunTimer); cxRunTimer = 0; }
    if (state.cxRun) state.cxRun.on = false;
    var box = document.getElementById('cx-run');
    if (box) box.style.display = 'none';
  }

  function pollCxRun() {
    var st = null;
    try {
      if (window.TguNative && window.TguNative.cxRunState) st = JSON.parse(window.TguNative.cxRunState() || '{}');
    } catch (e) { st = null; }
    if (!st) return;
    var line = document.getElementById('cx-run-line');
    var bar = document.getElementById('cx-run-bar');
    var pct = st.total > 0 ? Math.min(100, Math.round((st.done || 0) * 100 / st.total)) : 0;
    if (line) {
      var kind = st.kind === 'video' ? '🎬 ' : (st.kind === 'doc' ? '📄 ' : '');
      line.textContent = st.running
        ? (kind + (st.item || '执行中') + ' · ' + (st.done || 0) + '/' + (st.total || 0) + ' 任务点')
        : '刷课结束';
    }
    if (bar) bar.style.width = pct + '%';
    if (!st.running) {
      stopCxRun();
      try { refreshCxProgress(); loadCxCourses(true); } catch (e) { }
    }
  }
  /** 刷课进度：直接改 DOM，不整页重绘（避免闪屏） */
  var cxProgTimer = 0;

  function fmtSec(s) {
    s = Math.max(0, Math.round(s || 0));
    var m = Math.floor(s / 60), r = s % 60;
    return m + ':' + (r < 10 ? '0' + r : r);
  }

    /** 原生接口刷课结束后回调：刷新进度并重绘（新出现的课也能上图） */
  window.__tguAfterStudy = function () {
    try {
      refreshCxProgress();
      render({ top: false });
    } catch (e) { }
  };
function refreshCxProgress() {
    window.__pgDbg = (window.TguNative && window.TguNative.cxProgress) ? 'bridge-ok' : 'no-bridge';
    if (!(window.TguNative && window.TguNative.cxProgress)) return;
    var map = {};
    try { map = JSON.parse(window.TguNative.cxProgress() || '{}'); } catch (e) { window.__pgDbg = 'err:' + e; return; }
    window.__pgDbg = 'keys-' + Object.keys(map).length;
    var list = (state.cx && state.cx.studyList) || [];
    list.forEach(function (c) {
      var id = String(c.courseId);
      var st = document.getElementById('cg-' + id);
      var bar = document.getElementById('cb-' + id);
      if (!st) return;
      var rec = map[id];
      if (!rec) { st.textContent = c.teacher || '未开始'; if (bar) bar.style.width = '0%'; return; }
      var p = {};
      try { p = JSON.parse(rec.raw || '{}'); } catch (e) { p = {}; }
      var chapters = p.chapters || 0, unf = p.unfinished;
      var t = p.t || 0, d = p.d || 0;
      if (unf === 0 && chapters > 0) {
        st.textContent = '已完成';
        st.className = 'cx-st done';
        if (bar) bar.style.width = '100%';
        return;
      }
      st.className = 'cx-st';
      if (d > 0) {
        var pct = Math.min(100, Math.round(t * 100 / d));
        st.textContent = (p.chap ? p.chap + ' · ' : '') + fmtSec(t) + ' / ' + fmtSec(d) + ' (' + pct + '%)';
        if (bar) bar.style.width = pct + '%';
      } else if (unf > 0) {
        st.textContent = '未完成 ' + unf + ' 个任务点';
        if (bar) bar.style.width = '0%';
      } else {
        st.textContent = c.teacher || '未开始';
      }
    });
  }

  function startCxProgressPoll() {
    watchCxRun();
    if (cxProgTimer) return;
    cxProgTimer = setInterval(function () {
      if (ui.tab !== 'study') return;
      refreshCxProgress();
    }, 2000);
    refreshCxProgress();
  }
  function studyCard() {
    var rate = (state.cx && state.cx.studyRate) || 1.5;
    var list = (state.cx && state.cx.studyList) || [];
    var chips = [1.0, 1.5, 2.0].map(function (r) {
      return '<button class="chip' + (Math.abs(r - rate) < 0.01 ? ' on' : '') + '" data-act="cx-rate" data-rate="' + r + '">' + r.toFixed(1) + '×</button>';
    }).join(' ');
    var pgMap = {};
    try { if (window.TguNative && window.TguNative.cxProgress) pgMap = JSON.parse(window.TguNative.cxProgress() || '{}'); } catch (e) { pgMap = {}; }
    // 只保留「确实有任务点」的课：tb>0 或探测到 taskDot>0
    var all = list;
    var need = list.filter(function (c) {
      if ((c.tb || 0) > 0) return true;
      var r0 = pgMap[String(c.courseId)] || (c.prog ? { raw: c.prog } : null);
      var p0 = {};
      try { p0 = r0 ? JSON.parse(r0.raw || '{}') : {}; } catch (e) { p0 = {}; }
      return (p0.taskDot || 0) > 0;
    });
    var unprobed = all.length - need.length;
    list = need;                       // 没探测到任务点的课不再混进来
    var rows = list.map(function (c) {
      var rec = pgMap[String(c.courseId)] || (c.prog ? { raw: c.prog } : null);
      var pr = {};
      try { pr = rec ? JSON.parse(rec.raw || '{}') : {}; } catch (e) { pr = {}; }
      // 任务点进度：优先用课堂页探测到的 taskDot / unfinished（a/b = 已完成/总数）
      var tb = (pr.taskDot || 0) || (c.tb || 0);
      var tg = pr.taskDot ? Math.max(0, (pr.taskDot || 0) - (pr.unfinished || 0)) : (c.tg || 0);
      var pct = tb > 0 ? Math.round(tg * 100 / tb) : ((pr.d > 0) ? Math.min(100, Math.round((pr.t || 0) * 100 / pr.d)) : 0);
      var done = tb > 0 && tg >= tb;
      var status = c.teacher || '';
      if (tb > 0) status = done ? '已完成' : ('任务点 ' + tg + '/' + tb + ' (' + pct + '%)');
      else if (pr.d > 0) status = (pr.chap ? pr.chap + ' · ' : '') + fmtSec(pr.t || 0) + ' / ' + fmtSec(pr.d) + ' (' + pct + '%)';
      else if (pr.unfinished > 0) status = '未完成 ' + pr.unfinished + ' 个任务点';
      return '<div class="row cx-row" data-cid="' + esc(c.courseId) + '">' +
        '<span class="lb"><b>' + esc(c.name || '课程') + '</b><span>' +
        '<i class="cx-st' + (done ? ' done' : '') + '" id="cg-' + esc(c.courseId) + '">' + esc(status) + '</i></span></span>' +
        '<span class="rt">' + (done
          ? '<button class="chip" disabled style="opacity:.55">已完成</button>'
          : '<button class="chip" data-act="cx-auto" data-cid="' + esc(c.courseId) +
            '" data-clz="' + esc(c.clazzid) + '" data-name="' + esc(c.name || '') + '">自动刷</button>') +
        '</span>' +
        '<div class="cx-bar"><i id="cb-' + esc(c.courseId) + '" style="width:' + pct + '%"></i></div></div>';
    }).join('');
    return '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">⏩</span>刷课' +
        (list.length ? '<span class="cx-badge">' + list.length + ' 门课</span>' : '') + '</div>' +
      '<div id="cx-run" style="display:none;margin:12px 0 6px;padding:10px 12px;border-radius:12px;background:rgba(74,124,89,.07);border:1px solid rgba(74,124,89,.14)">' +
        '<div id="cx-run-line" style="font-size:12.5px;line-height:1.45;color:#41604a;margin:0 0 8px;word-break:break-all">准备中…</div>' +
        '<div style="height:6px;border-radius:4px;overflow:hidden;background:rgba(74,124,89,.12)">' +
          '<i id="cx-run-bar" style="display:block;height:100%;width:0%;border-radius:4px;background:linear-gradient(90deg,#5aa06f,#8fd0a3);transition:width .5s ease"></i>' +
        '</div>' +
      '</div>' +
      (list.length
        ? '<div class="rows">' + rows + '</div>'
        : '<p class="card-desc">登录学习通后自动读取你的课程，点「自动刷」就从头开始，不用粘链接。</p>') +
      '<div class="cx-rate-row" style="margin-top:10px">' + chips + '</div>' +
      '<div style="display:flex;gap:9px;margin-top:12px">' +
        '<button class="btn primary" style="flex:1" data-act="cx-auto-all">全部自动刷</button>' +
        '<button class="btn ghost" style="flex:1" data-act="cx-courses">刷新课程</button>' +
        '<button class="btn ghost" style="flex:1" data-act="cx-probe">探测任务点</button>' +
        '<button class="btn ghost" style="flex:1" data-act="cx-relogin">重登学习通</button>' +
      '</div>' +
      '<div style="display:flex;gap:9px;margin-top:9px">' +
        '<button class="btn ghost" style="flex:1" data-act="cx-api">接口刷课（快）</button>' +
      '</div>' +
      '<p class="card-desc" style="margin-top:8px">视频自动播、弹题自动答、测验自动切电脑版作答、播完自动下一节。</p>' +
      '<p class="card-desc" style="font-size:11px;opacity:.7">pg: ' + esc(window.__pgDbg || 'na') + '</p>' +
      '</div>';
  }
  /** 学习通卡片：登录 / 同步课表 / 待办 */
  function cxCard() {
    var cx = state.cx || {};
    var notices = cx.notices || [];
    var unread = notices.filter(function (n) { return n.unread; }).length;

    var head = '<div class="card-hd"><span class="ic">📚</span>学习通' +
      (cx.loggedIn ? '<span class="cx-badge">' + (unread ? unread + ' 条待办' : '已连接') + '</span>' : '') +
      '</div>';

    if (!cx.loggedIn) {
      return '<div class="card cx-card" style="margin-top:16px">' + head +
        '<p class="card-desc">登录后可以直接取课表、作业与通知，不用再打开学习通 App。</p>' +
        '<div class="cx-form">' +
          '<input class="cx-in" data-cx="user" type="tel" placeholder="学习通手机号 / 账号" value="' + esc(cx.user || '') + '">' +
          '<input class="cx-in" data-cx="pass" type="password" placeholder="学习通密码">' +
          '<button class="btn primary" data-act="cx-login">登录学习通</button>' +
        '</div></div>';
    }

    var list = notices.slice(0, 6).map(function (n, i) {
      var dl = deadlineText(n);
      var kind = n.kind === 'exam' ? '考试' : (/考试/.test(n.title || '') ? '考试' : '作业');
      return '<div class="cx-item tap" data-act="cx-detail" data-i="' + i + '">' +
        '<div class="cx-t">' + (n.unread ? '<i class="dot"></i>' : '') + esc(n.title || '') + '</div>' +
        '<div class="cx-s"><span>' + kind + ' · ' + esc(n.sender || '学习通') + '</span>' +
          (dl ? '<b>' + dl + '</b>' : '<span>' + esc((n.time || '').slice(0, 16)) + '</span>') + '</div>' +
        '</div>';
    }).join('');

    return '<div class="card cx-card" style="margin-top:16px">' + head +
      '<p class="card-desc">' + esc(cx.user || '') + ' · ' +
        (cx.lastSync ? '上次同步 ' + agoText(cx.lastSync) : '还没同步') + '</p>' +
      '<div style="display:flex;gap:9px;margin-top:10px">' +
        '<button class="btn primary" data-act="cx-sync">同步课表</button>' +
        '<button class="btn ghost" data-act="cx-notices">刷新待办</button>' +
      '</div>' +
      (list ? '<div class="cx-list">' + list + '</div>' : '') +
      '</div>';
  }

  /** 从通知里猜截止时间（"6月30日 23:59"、"截止：2026-06-30" 等） */
  function deadlineText(n) {
    var text = (n.title || '') + ' ' + (n.content || '');
    var m = text.match(/(\d{1,2})\s*月\s*(\d{1,2})\s*日\s*(\d{1,2}:\d{2})?/);
    if (!m) return '';
    var now = new Date();
    var d = new Date(now.getFullYear(), parseInt(m[1], 10) - 1, parseInt(m[2], 10),
      m[3] ? parseInt(m[3].split(':')[0], 10) : 23, m[3] ? parseInt(m[3].split(':')[1], 10) : 59);
    if (d.getTime() < now.getTime()) d.setFullYear(d.getFullYear() + 1);
    var ms = d.getTime() - now.getTime();
    var days = Math.floor(ms / 86400000);
    var hours = Math.floor((ms % 86400000) / 3600000);
    if (days > 0) return '还剩 ' + days + ' 天' + (hours ? ' ' + hours + ' 小时' : '');
    return hours > 0 ? '还剩 ' + hours + ' 小时' : '即将截止';
  }

  function agoText(ts) {
    var diff = Date.now() - ts;
    if (diff < 60000) return '刚刚';
    if (diff < 3600000) return Math.floor(diff / 60000) + ' 分钟前';
    if (diff < 86400000) return Math.floor(diff / 3600000) + ' 小时前';
    return Math.floor(diff / 86400000) + ' 天前';
  }

  /** 快递小方块：两列一行，窄屏自动省略文字而不是撑破布局 */
  function pkMini(key, mark, title, sub) {
    return '<button class="pk-mini ' + mark + '" data-act="pickup" data-key="' + key + '">' +
      '<span class="pk-badge">' + title.slice(0, 1) + '</span>' +
      '<span class="lb"><b>' + title + '</b><span>' + sub + '</span></span>' +
      '</button>';
  }

  /** 学习页（放在中间）：学习通 + 作业考试 + 成绩绩点 + CET */
  function viewStudy(now) {
    // 只在第一次进学习页时拉课程（避免每次重绘都拉一遍导致闪屏）
    if (!window.__cxLoaded && !window.__cxTried) {
      window.__cxTried = true;
      setTimeout(function () { try { loadCxCourses(false); } catch (e) { } }, 120);
    }
    // 学习页只接学习通：优先用学习通通知里的作业/考试，没有才回落到本地记录
    var homework = [];
    if (state.cx && (state.cx.notices || []).length) {
      homework = state.cx.notices.filter(function (n) {
        return /作业|考试|任务|测试/.test(n.title || '');
      }).slice(0, 5).map(function (n) {
        return { type: /考试/.test(n.title) ? '考试' : '作业', title: n.title, course: n.sender,
          due: '', status: (n.time || '').slice(0, 10) };
      });
    }
    if (!homework.length) {
      homework = (state.homework || []).slice().sort(function (a, b) {
        return window_parseDue(a.due) - window_parseDue(b.due);
      }).slice(0, 5);
    }

    var hwRows = homework.length ? homework.map(function (h) {
      var t = window_parseDue(h.due);
      var left = t ? Math.ceil((t - Date.now()) / 86400000) : null;
      var right = left === null ? '' : (left < 0 ? '已过期' : (left === 0 ? '今天' : left + ' 天'));
      var sub = [h.course, h.due, h.status].filter(Boolean).join(' · ');
      return '<div class="row"><span class="lb"><b>' + esc((h.type === '考试' ? '考试 · ' : '作业 · ') + h.title) + '</b>' +
        '<span>' + esc(sub || '学习通') + '</span></span><span class="rt">' + right + '</span></div>';
    }).join('') : '';

    // 学习通课表概览（数据来自 kb.chaoxing.com，不走学校门户）
    var cxCourses = (state.cx && state.cx.studyList && state.cx.studyList.length) ? state.cx.studyList : ((state.cx && state.cx.courses) || []);
    var thisWeek = cxCourses.filter(function (c) {
      var wk = c.weeks || [];
      return !wk.length || wk.indexOf(currentWeek()) >= 0;
    });
    var courseCard = '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">📚</span>学习通课表' +
        (thisWeek.length ? '<span class="cx-badge">本周 ' + thisWeek.length + ' 节</span>' : '') + '</div>' +
        (thisWeek.length
          ? '<div class="rows">' + thisWeek.slice(0, 6).map(function (c) {
              var _meta = [];
              if (c.day) _meta.push('周' + '一二三四五六日'.charAt((c.day || 1) - 1));
              if (c.start && c.start > 0) _meta.push('第 ' + c.start + ' 节' + (c.span > 1 ? ' (连' + c.span + ')' : ''));
              if (c.room) _meta.push(c.room);
              if (!_meta.length && c.teacher) _meta.push(c.teacher);
              return '<div class="row"><span class="lb"><b>' + esc(c.name) + '</b><span>' +
                esc(_meta.join(' · ')) +
                '</span></span><span class="rt">' + esc(c.teacher || '') + '</span></div>';
            }).join('') + '</div>'
          : '<p class="card-desc">学习通里还没有课表数据（学校没把课表同步到学习通）。课表照样看「课程」页，那里是门户课表。</p>') +
        '<button class="btn ghost block" data-act="cx-sync" style="margin-top:12px">从学习通同步课表</button>' +
      '</div>';

    return '<div class="page-title">学习</div>' +
      '<div class="page-sub">学习通 · 第 ' + currentWeek() + ' 周</div>' +
      cxCard() +
      studyCard() +
      '<div class="card" style="margin-top:14px"><div class="card-hd"><span class="ic">📝</span>作业与考试' +
        (hwRows ? '<span class="cx-badge">' + homework.length + ' 项</span>' : '') + '</div>' +
        (hwRows ? '<div class="rows">' + hwRows + '</div>'
          : '<p class="card-desc">登录学习通后自动同步作业与考试通知。</p>') +
        '<button class="btn ghost block" data-act="cx-notices" style="margin-top:12px">刷新学习通待办</button>' +
      '</div>'
  }

  function studyScore() {
    // 从教务直接抓成绩（走正方「成绩查询」那张表）
    // 成绩在学习通里（不在学校正方教务），所以直接打开学习通；登录态会记住
    var grabBtn = '<div style="margin:12px 0"><button class="btn block blue" data-act="jw" data-mode="cx">打开学习通看成绩</button></div>';
    if (!state.scores.length) {
      return grabBtn + '<div class="card"><div class="card-hd"><span class="ic">📊</span>绩点计算</div>' +
        '<p class="hint">录入学分和成绩，自动算加权平均分与 4.0 绩点。只在本机计算，不上传。</p>' +
        '<div style="margin-top:14px"><button class="btn block blue" data-act="add-score">＋ 添加一门成绩</button></div></div>' +
        '<div class="empty"><div class="em">🧮</div><p>还没有成绩记录</p></div>';
    }
    var w = L.weighted(state.scores);
    var list = state.scores.map(function (s, i) {
      return '<button class="row" data-act="del-score" data-i="' + i + '">' +
        '<div class="lb"><b>' + esc(s.name) + '</b><span>' + s.credit + ' 学分 · 绩点 ' + L.gradePoint(+s.score).toFixed(1) + '</span></div>' +
        '<div class="rt">' + esc(s.score) + '</div><span class="chev">×</span></button>';
    }).join('');
    return '<div class="card"><div class="score-big"><b>' + w.average.toFixed(1) + '</b><span>加权平均分</span></div>' +
      '<div class="kv3"><div><b>' + w.gpa.toFixed(2) + '</b><span>绩点 / 4.0</span></div>' +
      '<div><b>' + w.credit + '</b><span>总学分</span></div>' +
      '<div><b>' + state.scores.length + '</b><span>门课程</span></div></div></div>' +
      '<div class="sec-title"><span>明细</span><button class="btn sm ghost" data-act="add-score">＋ 添加</button></div>' +
      '<div class="rows">' + list + '</div>' + grabBtn;
  }

  /* 学习通：作业 / 考试 */
  function studyWork() {
    var list = (state.homework || []).slice().sort(function (a, b) {
      return window_parseDue(a.due) - window_parseDue(b.due);
    });

    var rows = list.map(function (h) {
      var t = window_parseDue(h.due);
      var left = t ? Math.ceil((t - Date.now()) / 86400000) : null;
      var right = left === null ? '' : (left < 0 ? '已过期' : (left === 0 ? '今天' : left + ' 天'));
      var sub = [h.course, h.due, h.status].filter(Boolean).join(' · ');
      return '<div class="row"><span class="lb"><b>' + esc((h.type === '考试' ? '考试 · ' : '作业 · ') + h.title) + '</b>' +
        '<span>' + esc(sub || '学习通') + '</span></span>' +
        '<span class="rt">' + right + '</span></div>';
    }).join('');

    return '<div class="card"><div class="card-hd"><span class="ic">📚</span>学习通 · 作业考试</div>' +
      '<p class="card-desc">打开学习通自己的登录页，账号密码或短信验证码都可以；登录后自动抓取作业、考试、成绩。</p>' +
      '<div style="margin-top:12px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="jw" data-mode="cx">打开学习通</button>' +
        '<button class="btn ghost" data-act="notify-test">测试通知</button>' +
      '</div></div>' +
      (list.length
        ? '<div class="sec-title"><span>共 ' + list.length + ' 条</span><button class="btn sm ghost" data-act="jw" data-mode="cx">更新</button></div>' +
          '<div class="rows">' + rows + '</div>'
        : '<div class="empty"><div class="em">📝</div><p>还没有作业记录<br>打开学习通抓一次</p></div>');
  }

  function studyExam() {
    var exams = '';
    if (state.exams.length) {
      exams = '<div class="rows" style="margin-top:12px">' + state.exams.map(function (e, i) {
        return '<div class="row"><div class="lb"><b>' + esc(e.name) + '</b><span>' + esc(e.time || '') + ' · ' + esc(e.room || '') + '</span></div>' +
          '<button class="btn sm ghost" data-act="del-exam" data-i="' + i + '">删</button></div>';
      }).join('') + '</div>';
    }
    var notes = state.notes.map(function (n, i) {
      return '<div class="note" data-act="del-note" data-i="' + i + '"><b>' + esc(n.text) + '</b><span>' + shortStamp(n.at) + '</span></div>';
    }).join('');

    return '<div class="card"><div class="card-hd"><span class="ic">🎓</span>考试安排</div>' +
      '<div class="card-title">读取考试安排</div>' +
      '<p class="card-desc">在 App 内登录江苏商贸教务系统后，点「读取考试」抓取；网页版只能手动添加或粘贴 JSON。</p>' +
      '<div style="margin-top:13px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="read-exams">登录并读取</button>' +
        '<button class="btn ghost" data-act="add-exam">手动添加</button>' +
      '</div>' + exams + '</div>' +
      '<div class="sec-title"><span>考试便签 ' + state.notes.length + ' 张</span>' +
        '<button class="btn sm ghost" data-act="add-note">＋ 便签</button></div>' +
      (state.notes.length ? '<div class="note-grid">' + notes + '</div>'
        : '<div class="empty"><div class="em">📝</div><p>写张便签给自己</p></div>');
  }

  function studyCountdown(date, title, desc, emoji) {
    var days = L.daysUntil(date, new Date());
    return '<div class="card"><div class="card-hd"><span class="ic">' + emoji + '</span>' + title + '</div>' +
      '<div class="score-big" style="margin-top:16px"><b>' + (days >= 0 ? days : 0) + '</b><span>天后</span></div>' +
      '<p class="hint">' + desc + ' · ' + L.dayLabel(date) + '</p>' +
      '<div class="hr"></div>' +
      '<p class="hint">日期按常规考试周预设，具体场次以准考证为准；倒计时用本机时间计算。</p></div>';
  }

  /** 生活页用的紧凑倒计时：一行放完，不再占大半屏 */
  function cetMini(date, title, desc, emoji) {
    var days = Math.max(0, L.daysUntil(date, new Date()));
    return '<div class="card cet-mini">' +
      '<span class="ic">' + emoji + '</span>' +
      '<div class="cet-lb"><b>' + title + '</b><span>' + L.dayLabel(date) + ' · ' + desc + '</span></div>' +
      '<b class="cet-days">' + days + '<i>天</i></b></div>';
  }

  /* ---------- 我的 ---------- */
  function viewMe() {
    var me = '<div class="me-head"><div class="avatar avatar-logo"><img src="' + esc(LOGO_SRC) + '" alt="logo"></div><div>' +
      '<b>' + esc(state.profile.name) + '</b>' +
      '<span>' + esc(state.profile.school) + (state.profile.studentId ? ' · ' + esc(state.profile.studentId) : '') + '</span>' +
      '</div></div>';

    return me +
      '<div class="sec-title" style="margin-top:2px">课程与同步</div>' +
      '<div class="rows">' +
      row('📤', '数据导入 / 导出', '课表、成绩、便签都存本机', 'import') +
      row('🗓', '学期设置', esc(state.semester.label) + ' · 第 ' + currentWeek() + ' 周', 'term') +
      row('✏️', '改名字', state.profile.name ? ('当前：' + esc(state.profile.name)) : '还没设置', 'rename') +
      row('🖼️', '换 Logo', '只改这里的头像（默认校徽）', 'logo') +
      row('👋', '欢迎页', '再看一次「欢迎同学」', 'welcome') +
      row('🔔', '提醒设置', state.settings.remind ? '已开启' : '已关闭', 'remind') +
      row('🔋', '后台运行权限', bgStatusText(), 'background') +
      row('📁', '存储权限', storageRowText(), 'storage') +
      glassRow() +
      row('📊', '学业统计', '学期进度 · 周课时 · 考试周', 'stats') +
      row('🎓', '成绩与绩点', state.scores && state.scores.length ? (state.scores.length + ' 门 · 加权 ' + L.weighted(state.scores).avg.toFixed(1)) : '手动录入或从教务导入', 'grades') +
      row('🧩', '模块', '课表 · 绩点 · 考试倒计时', 'modules') +
      row('🧩', '接口功能（测试）', '用户信息 / 消息 / 通知 / 待办 一次拉取', 'api-test') + row('🧪', '接口直连（测试）', '纯 HTTP 登录后拉取教务课表', 'jsbc-test') + row('🔄', '检查更新', '当前 v' + esc(APP_VER) + ' · 对比 GitHub 最新版', 'check-update') + row('ℹ️', '关于商贸助手', 'v' + esc(APP_VER), 'about') +
      row('🐞', '向开发者报告问题', '生成加密报告，发给开发者排查', 'report') +
      '</div>' +
      '<div class="foot">商贸助手 v' + esc(APP_VER) + '<br>数据只存这台设备</div>';
  }

  /** 「我的」里的玻璃液态效果滑杆 */
  function glassRow() {
    var g = state.settings.glass == null ? 50 : state.settings.glass;
    // 单独一块：标题不挤成竖排，滑杆独占下一行
    return '<div class="glass-block">' +
      '<div class="gb-top"><span class="ic">🫧</span><b>玻璃液态效果</b>' +
        '<span class="gb-val">' + g + '</span></div>' +
      '<div class="gb-desc">0 全透明 · 50 默认 · 100 纯白</div>' +
      '<div class="gb-ctl">' +
        '<span class="glass-preview" aria-hidden="true"></span>' +
        '<input type="range" min="0" max="100" value="' + g + '" data-glass>' +
      '</div></div>';
  }

  function row(icon, title, sub, act, extra) {
    return '<button class="row" data-act="' + act + '"' + (extra ? ' ' + extra : '') + '><span class="ic">' + icon + '</span>' +
      '<span class="lb"><b>' + title + '</b><span>' + sub + '</span></span><span class="chev">›</span></button>';
  }

  function shortStamp(iso) {
    var d = L.toDate(iso);
    return (d.getMonth() + 1) + '-' + d.getDate() + ' ' + L.clockLabel(d);
  }

  /* ================= 弹层 ================= */
  function openSheet(name, arg) {
    ui.sheet = name;
    ui.arg = arg === undefined ? null : arg;
    renderSheet();
  }
  function closeSheet() {
    ui.sheet = null;
    ui.arg = null;
    var root = el('sheetRoot');
    root.hidden = true;
    root.innerHTML = '';
    try { var _a = document.querySelector('.app'); if (_a) _a.classList.remove('sheet-open'); } catch (e) { } try { document.body.style.overflow = ''; var _vv = el('view'); if (_vv) _vv.style.overflow = ''; } catch (e) { }
  }
  function handle() { return '<div class="handle"></div>'; }
  function hd(title, right) {
    return '<div class="sheet-hd"><h3>' + title + '</h3>' +
      (right || '<button data-act="sheet-close">关闭</button>') + '</div>';
  }

  function renderSheet() {
    var root = el('sheetRoot');
    if (!ui.sheet) { root.hidden = true; root.innerHTML = ''; return; }
    var html = '';
    if (ui.sheet === 'apiTest' && window.__sheetApiTest) html = window.__sheetApiTest(); else if (ui.sheet === 'update' && window.__sheetUpdate) html = window.__sheetUpdate(); else if (ui.sheet === 'notify') html = sheetNotify();
    else if (ui.sheet === 'quick') html = sheetQuick();
    else if (ui.sheet === 'course') html = sheetCourse();
    else if (ui.sheet === 'courseEdit') html = sheetCourseEdit();
    else if (ui.sheet === 'import') html = sheetImport();
    else if (ui.sheet === 'term') html = sheetTerm();
    else if (ui.sheet === 'modules') html = sheetModules();
    else if (ui.sheet === 'stats') html = sheetStats();
    else if (ui.sheet === 'search') html = sheetSearch();
    else if (ui.sheet === 'grades') html = sheetGrades();
    else if (ui.sheet === 'arrange') html = sheetArrange();
    else if (ui.sheet === 'about') html = sheetAbout();
    else if (ui.sheet === 'note') html = sheetNote();
    else if (ui.sheet === 'cxnotice') html = sheetCxNotice();
    else if (ui.sheet === 'cxask') html = sheetCxAsk();
    else if (ui.sheet === 'score') html = sheetScore();
    else if (ui.sheet === 'exam') html = sheetExam();
    else if (ui.sheet === 'logo') html = sheetLogo();
    else if (ui.sheet === 'rename') html = sheetRename();
    else if (ui.sheet === 'remind') html = sheetRemind();
    else if (ui.sheet === 'dorm') html = sheetDorm();
    else if (ui.sheet === 'capture') html = sheetCapture();
    root.hidden = false;
    root.innerHTML = '<div class="sheet" role="dialog" aria-modal="true">' + html + '</div>';
    try { var _a = document.querySelector('.app'); if (_a) _a.classList.add('sheet-open'); } catch (e) { } try { document.body.style.overflow = 'hidden'; var _vv = el('view'); if (_vv) _vv.style.overflow = 'hidden'; } catch (e) { }
  }

  function sheetLogo() {
    return handle() + hd('换 Logo') +
      '<p class="hint" style="margin:0 0 12px">这张图只用于「我的」页这个圆形头像。欢迎页和登录页固定显示 App 图标。</p>' +
      '<div style="text-align:center;margin-bottom:14px">' +
        '<img src="' + esc(LOGO_SRC) + '" alt="logo" style="width:88px;height:88px;border-radius:22px;object-fit:contain;background:#fff;box-shadow:0 6px 18px rgba(0,0,0,.14)">' +
      '</div>' +
      '<div style="display:flex;gap:9px">' +
        '<button class="btn primary" data-act="logo-pick">从相册选一张</button>' +
        '<button class="btn ghost" data-act="logo-reset">恢复默认</button>' +
      '</div>';
  }
  function sheetRename() {
    var cur = state.profile.name || '';
    return handle() + hd('改名字') +
      '<p class="hint" style="margin:0 0 10px">课表页会这样跟你打招呼：「早上好，' + (cur ? esc(cur) : '小明') + '同学」</p>' +
      '<input class="rf rf-lg" id="renameInput" placeholder="比如：小明" value="' + esc(cur) + '" onkeydown="if(event.key==&#39;Enter&#39;&&window.__tguRenameSave){window.__tguRenameSave();}">' +
      '<div style="margin-top:14px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="rename-save" onclick="window.__tguRenameSave&&window.__tguRenameSave()">保存</button>' +
        '<button class="btn ghost" data-act="sheet-close">取消</button>' +
      '</div>';
  }
  function sheetNotify() {
    var tabs = [['todo', '待办'], ['diff', '课表异动'], ['raw', '通知原文 40']];
    return handle() + hd('通知中心', '<button data-act="sheet-close">完成</button>') +
      '<div class="search"><span class="muted">🔍</span><input data-input="q" value="' + esc(ui.q) + '" placeholder="搜索课程、作业或关键字"></div>' +
      '<div class="tabs2">' + tabs.map(function (t) {
        return '<button data-act="ntab" data-ntab="' + t[0] + '" class="' + (ui.ntab === t[0] ? 'on' : '') + '">' + t[1] + '</button>';
      }).join('') + '</div>' +
      '<div id="notifyList">' + notifyList() + '</div>' +
      '<div class="foot">数据来自本地缓存 · ' + L.agoLabel(state.lastSync, new Date()) + '</div>';
  }

  function notifyList() {
    if (ui.ntab === 'diff') return '<div class="empty"><div class="em">🔀</div><p>暂无课表异动</p></div>';
    if (ui.ntab === 'raw') return '<div class="empty"><div class="em">📨</div><p>通知原文需登录教务系统抓取<br>网页版不做代登录</p></div>';
    var q = ui.q.trim();
    var list = state.todos.filter(function (t) {
      return !q || (t.course + t.title).indexOf(q) >= 0;
    });
    if (!list.length) return '<div class="empty"><div class="em">🔍</div><p>没有匹配的作业</p></div>';
    return list.map(function (t) {
      return '<button class="todo' + (t.done ? ' done' : '') + '" data-act="todo" data-id="' + esc(t.id) + '">' +
        '<div class="c"><i></i>' + esc(t.course) + '</div>' +
        '<h4>' + esc(t.title) + '</h4>' +
        '<div class="ft"><span>' + L.dueLabel(t.due) + '</span>' +
        '<span class="ok' + (t.done ? '' : ' undone') + '">' + (t.done ? '✓ 已完成' : '标记完成') + '</span></div></button>';
    }).join('');
  }

  function sheetQuick() {
    return handle() + hd('快捷操作') +
      '<div class="rows">' +
        '<button class="row" data-act="new-course"><span class="ic">➕</span><span class="lb"><b>添加课程</b><span>手动加一节课</span></span><span class="chev">›</span></button>' +
        '<button class="row" data-act="notify"><span class="ic">🔔</span><span class="lb"><b>通知中心</b><span>作业与课表异动</span></span><span class="chev">›</span></button>' +
        '<button class="row" data-act="import"><span class="ic">📤</span><span class="lb"><b>导入 / 导出</b><span>JSON 备份与恢复</span></span><span class="chev">›</span></button>' +
        '<button class="row" data-act="modules"><span class="ic">🧩</span><span class="lb"><b>模块</b><span>课表 · 绩点 · 倒计时</span></span><span class="chev">›</span></button>' +
      '</div>';
  }

  function sheetCourse() {
    var co = byId(ui.arg);
    if (!co) return handle() + hd('课程详情') + '<div class="empty">课程不存在</div>';
    var r = L.courseRange(co, P());
    var key = String(co.id);
    var note = (state.courseNotes && state.courseNotes[key]) || '';
    var wk = co.weeks && co.weeks.length
      ? '第 ' + co.weeks[0] + '-' + co.weeks[co.weeks.length - 1] + ' 周'
      : '未设置周次';
    var times = '周' + L.WEEK_CN[co.day - 1] + ' · 第 ' + (co.start === co.end ? co.start : co.start + '-' + co.end) + ' 节';
    var clock = r.known ? (L.fmtMin(r.start) + ' - ' + L.fmtMin(r.end)) : '';
    var initial = (co.name || '课').trim().charAt(0);

    return handle() + hd('课程详情') +
      '<div class="cd-head">' +
        '<span class="cd-ico c-' + esc(co.color || 'sky') + '">' + esc(initial) + '</span>' +
        '<span class="cd-hd-txt"><b>' + esc(co.name) + '</b>' +
          '<span>' + esc([co.teacher, co.room].filter(Boolean).join(' · ') || '未填写教师与教室') + '</span></span>' +
      '</div>' +
      '<div class="cd-rows">' +
        kv('时间', times + (clock ? ' · ' + clock : '')) +
        kv('周次', wk) +
        kv('地点', co.room || '未填写') +
        kv('教师', co.teacher || '未填写') +
      '</div>' +
      '<div class="cd-note">' +
        '<div class="cd-note-hd"><b>课程笔记</b><span>' + (note ? '已记 ' + note.length + ' 字' : '作业 / 考点 / 提醒都记这里') + '</span></div>' +
        '<textarea class="cd-note-input" data-note="' + esc(key) + '" rows="3" placeholder="记点什么，比如：周三交作业 / 考点在第 4 章">' + esc(note) + '</textarea>' +
        '<button class="btn block" data-act="save-course-note" data-id="' + esc(key) + '">保存笔记</button>' +
      '</div>' +
      '<div style="display:flex;gap:9px;margin-top:14px">' +
        '<button class="btn block" data-act="edit-course" data-id="' + esc(co.id) + '">编辑</button>' +
        '<button class="btn block primary" data-act="sheet-close">完成</button></div>' +
      '<div style="margin-top:9px"><button class="btn block" style="color:var(--red)" data-act="del-course" data-id="' + esc(co.id) + '">删除这门课</button></div>';
  }

  function kv(k, v) {
    return '<div style="display:flex;align-items:baseline;gap:10px;padding:7px 0;border-bottom:1px solid var(--line)">' +
      '<span class="muted" style="font-size:12.5px;width:44px;flex:none">' + k + '</span>' +
      '<span style="font-size:14px">' + esc(v) + '</span></div>';
  }

  function sheetCourseEdit() {
    var co = ui.arg || { day: 1, start: 1, end: 2, weeks: [1, 16], name: '', teacher: '', room: '' };
    var dayOpts = [1, 2, 3, 4, 5, 6, 7].map(function (d) {
      return opt(d, '周' + L.WEEK_CN[d - 1], co.day === d);
    }).join('');
    var startOpts = P().map(function (p) { return opt(p.i, '第 ' + p.i + ' 节 ' + p.start, co.start === p.i); }).join('');
    var endOpts = P().map(function (p) { return opt(p.i, '第 ' + p.i + ' 节 ' + p.end, co.end === p.i); }).join('');
    var isNew = !co.id;
    return handle() + hd(isNew ? '添加课程' : '编辑课程') +
      '<div class="card">' +
      field('课程名', 'name', co.name, '如：概率论与数理统计') +
      '<div class="grid2">' + field('教师', 'teacher', co.teacher) + field('地点', 'room', co.room) + '</div>' +
      '<div class="grid2">' +
        '<div class="field"><label>星期</label><select data-f="day">' + dayOpts + '</select></div>' +
        '<div class="field"><label>开始节次</label><select data-f="start">' + startOpts + '</select></div>' +
      '</div>' +
      '<div class="grid2">' +
        '<div class="field"><label>结束节次</label><select data-f="end">' + endOpts + '</select></div>' +
        '<div class="field"><label>周次（起 / 止）</label>' +
          '<div class="grid2"><input data-f="w1" inputmode="numeric" value="' + (co.weeks ? co.weeks[0] : 1) + '">' +
          '<input data-f="w2" inputmode="numeric" value="' + (co.weeks ? co.weeks[1] : 16) + '"></div></div>' +
      '</div>' +
      '<button class="btn block blue" data-act="save-course" data-id="' + esc(co.id || '') + '">保存</button>' +
      '</div>';
  }

  function opt(v, label, on) {
    return '<option value="' + v + '"' + (on ? ' selected' : '') + '>' + label + '</option>';
  }
  function field(label, name, value, ph) {
    return '<div class="field"><label>' + label + '</label>' +
      '<input data-f="' + name + '" value="' + esc(value || '') + '" placeholder="' + esc(ph || '') + '"></div>';
  }

  function sheetImport() {
    var data = {
      courses: state.courses, todos: state.todos, notes: state.notes, courseNotes: state.courseNotes,
      scores: state.scores, exams: state.exams, dorm: state.dorm, homework: state.homework,
      semester: state.semester, profile: state.profile
    };
    return handle() + hd('数据导入 / 导出') +
      '<div class="card"><p class="card-desc">整份数据都在这里，复制走就是备份；粘贴一份 JSON 点「导入」即覆盖本机。不含任何账号密码。</p>' +
      '<div class="field"><label>JSON</label><textarea data-f="json" spellcheck="false">' + esc(JSON.stringify(data, null, 2)) + '</textarea></div>' +
      '<div style="display:flex;gap:9px">' +
        '<button class="btn block" data-act="copy-json">复制</button>' +
        '<button class="btn block blue" data-act="apply-json">导入</button></div>' +
      '<div class="hr"></div>' +
      '<button class="btn block" style="color:var(--red)" data-act="reset-demo">恢复示例数据</button></div>';
  }

  function sheetTerm() {
    var isSpring = state.settings.term === 'spring';
    return handle() + hd('学期设置') +
      '<div class="card">' +
      '<div class="field"><label>作息时间</label>' +
        '<div class="seg" style="margin:0">' +
          '<button data-act="term-set" data-term="winter" class="' + (isSpring ? '' : 'on') + '">冬季</button>' +
          '<button data-act="term-set" data-term="spring" class="' + (isSpring ? 'on' : '') + '">春季</button>' +
        '</div>' +
        '<p class="card-desc" style="margin-top:6px">冬季：第1节 07:50，第6节 13:45，第10节 18:30。春季时间待学校公布，暂同冬季。</p>' +
      '</div>' +
      field('昵称', 'name', state.profile.name) +
      field('学校', 'school', state.profile.school) +
      field('学号（可留空）', 'studentId', state.profile.studentId) +
      field('第 1 周周一（YYYY-MM-DD）', 'start', state.semester.start) +
      '<div class="field"><label>学期名称</label><input data-f="label" value="' + esc(state.semester.label) + '"></div>' +
      '<div class="field"><label>总周数</label><input data-f="totalWeeks" inputmode="numeric" value="' + state.semester.totalWeeks + '"></div>' +
      '<button class="btn block blue" data-act="save-term">保存</button></div>';
  }

  function sheetModules() {
    var items = [
      ['🗓', '课表 / 日程 / 通知', '已接入', '按 Tgu 1.7.0 的界面重做，数据来自截图核对录入'],
      ['📊', '绩点计算（DS+ 位）', '已接入', '学习 → 成绩：录学分成绩，算加权均分与 4.0 绩点'],
      ['⏳', '考试倒计时（ETA 位）', '已接入', '学习 → 六级 / 考研：按预设考试日倒计时'],
      ['🔐', '教务系统同步', '未接入', '需要原生壳 + 学校授权接口，网页版不做代登录']
    ];
    return handle() + hd('模块') +
      '<div class="rows">' + items.map(function (it) {
        return '<div class="row"><span class="ic">' + it[0] + '</span>' +
          '<span class="lb"><b>' + it[1] + '</b><span>' + it[3] + '</span></span>' +
          '<span class="rt">' + it[2] + '</span></div>';
      }).join('') + '</div>' +
      '<div class="foot">「DS+」「ETA」若指别的 App，把功能说一句我就换掉。</div>';
  }

  function sheetDorm() {
    var list = state.dorm || [];
    var rows = list.map(function (d) {
      var src = d.source === 'student' ? '教务处' : '学校门户';
      var sub = [src, d.date, d.level, d.note].filter(Boolean).join(' · ');
      return '<div class="row"><span class="lb"><b>' + esc(d.room) + '</b><span>' + esc(sub) + '</span></span>' +
        '<span class="rt">' + (d.score == null ? '—' : esc(d.score) + ' 分') + '</span></div>';
    }).join('');

    return handle() + hd('宿舍卫生') +
      (list.length
        ? '<div class="rows">' + rows + '</div>'
        : '<div class="empty"><div class="em">🛏️</div><p>还没有卫生记录<br>从学校门户抓一次</p></div>') +
      '<div style="margin-top:14px"><button class="btn block primary" data-act="grab">打开学校门户并抓取</button></div>' +
      '<div class="foot">在门户里进到「宿舍卫生」页，再点右上角「抓取」。<br>门户数据含其他宿舍/同学的信息，这里只存你当前页看到的那几条。</div>';
  }

  function sheetCapture() {
    var data = ui.cap || {};
    var caps = data.caps || [];
    var urls = caps.map(function (c) { return '· ' + String(c.u || '').slice(0, 100); }).join('\n');
    var raw = String(data.raw || '').slice(0, 6000);

    return handle() + hd('没识别到，但抓到了原文') +
      '<div class="card"><p class="card-desc">自动识别没匹配上课表 / 作业 / 成绩 / 宿舍卫生。把下面两段复制发我，我按真实结构改。</p>' +
      '<div class="field"><label>接口 ' + caps.length + ' 条</label>' +
        '<textarea readonly style="min-height:80px">' + esc(urls || '（没捕获到接口）') + '</textarea></div>' +
      '<div class="field"><label>页面文字</label>' +
        '<textarea readonly style="min-height:120px">' + esc(raw || '（空）') + '</textarea></div>' +
      '<button class="btn block blue" data-act="copy-capture">复制全部</button></div>' +
      '<div class="foot">只读当前页面 + 你自己点出来的接口响应，不外发。</div>';
  }

  /** 复制一段文字（取件码用） */
  function copyText(text) {
    var ta = document.createElement('textarea');
    ta.value = text;
    ta.style.cssText = 'position:fixed;left:-9999px;top:0';
    document.body.appendChild(ta);
    ta.select();
    var ok = false;
    try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
    document.body.removeChild(ta);
    if (window.TguNative && window.TguNative.copy) {
      try { window.TguNative.copy(text); ok = true; } catch (e) { }
    }
    toast(ok ? '已复制：' + text : '复制失败，长按手动复制');
  }

  function copyCapture() {
    var areas = document.querySelectorAll('#sheetRoot textarea');
    var text = Array.prototype.map.call(areas, function (a) { return a.value; }).join('\n\n====\n\n');
    var ta = document.createElement('textarea');
    ta.value = text;
    ta.style.cssText = 'position:fixed;left:-9999px;top:0';
    document.body.appendChild(ta);
    ta.select();
    var ok = false;
    try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
    document.body.removeChild(ta);
    toast(ok ? '已复制，发给开发者' : '复制失败，长按全选复制');
  }


  /** 学业统计：学期进度、每周课时、每日分布、考试周倒计时 */


  /* ---------- 手动画布排课 ---------- */
  function gridPick(ev) {
    var tt = document.querySelector('.tt');
    var body = tt && tt.querySelector('.tt-body');
    if (!body) return null;
    var r = body.getBoundingClientRect();
    var rows = Number(body.getAttribute('data-rows')) || 13;
    var timecol = parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--timecol')) || 34;
    var colW = (r.width - timecol) / 7;
    var rowH = r.height / rows;
    var x = ev.clientX - r.left - timecol;
    var y = ev.clientY - r.top;
    if (x < 0 || x > colW * 7 || y < 0 || y > r.height) return null;
    var day = Math.min(7, Math.max(1, Math.floor(x / colW) + 1));
    var per = Math.min(rows, Math.max(1, Math.floor(y / rowH) + 1));
    return { day: day, period: per, colW: colW, rowH: rowH, timecol: timecol };
  }

  function paintDraft() {
    var d = ui.draft, box = el('ttDraft');
    if (!box) return;
    if (!d) { box.hidden = true; return; }
    var start = Math.min(d.start, d.end), end = Math.max(d.start, d.end);
    box.hidden = false;
    box.style.left = 'calc(var(--timecol) + ' + ((d.day - 1) * d.colW) + 'px)';
    box.style.top = ((start - 1) * d.rowH) + 'px';
    box.style.width = d.colW + 'px';
    box.style.height = ((end - start + 1) * d.rowH) + 'px';
    box.textContent = start === end ? ('第 ' + start + ' 节') : ('第 ' + start + '-' + end + ' 节');
  }

  function arrangeTouchStart(ev) {
    if (!ui.arrange || ui.sheet) return;
    var pick = gridPick(ev);
    if (!pick) return;
    ui.draft = { day: pick.day, start: pick.period, end: pick.period, colW: pick.colW, rowH: pick.rowH };
    paintDraft();
    ev.preventDefault();
  }
  function arrangeTouchMove(ev) {
    if (!ui.draft) return;
    var pick = gridPick(ev);
    if (!pick) return;
    ui.draft.end = pick.period;
    ui.draft.colW = pick.colW;
    ui.draft.rowH = pick.rowH;
    paintDraft();
    ev.preventDefault();
  }
  function arrangeTouchEnd() {
    if (!ui.draft) return;
    // 松手后浏览器还会补一个 click，直接开弹窗会被它点到遮罩上立刻关掉，所以延后一拍
    setTimeout(function () {
      if (ui.draft && ui.arrange && !ui.sheet) openSheet('arrange');
    }, 120);
  }

  /** 排课草稿是否存在冲突 */
  function draftConflict(d) {
    var start = Math.min(d.start, d.end), end = Math.max(d.start, d.end);
    return (state.courses || []).some(function (c) {
      if (c.day !== d.day) return false;
      var cs = c.start, ce = c.end || c.start;
      return !(end < cs || start > ce);
    });
  }

  function sheetArrange() {
    var d = ui.draft;
    if (!d) return handle() + hd('手动排课') + '<div class="empty">先在第一周的网格上拖出节次</div>';
    var start = Math.min(d.start, d.end), end = Math.max(d.start, d.end);
    var conflict = draftConflict(d);
    return handle() + hd('手动排课') +
      '<div class="arrange-sum">' + L.WEEK_CN[d.day - 1] + ' · 第 ' + start + (end > start ? '-' + end : '') + ' 节' +
        (conflict ? '<span class="arrange-warn">和已有课程冲突</span>' : '') + '</div>' +
      field('课程名', 'name', '', '如：高等数学') +
      '<div class="grid2">' + field('教室', 'room', '', '如：崇德楼305') + field('教师', 'teacher', '', '如：张老师') + '</div>' +
      field('周次', 'weeks', '1-' + (state.semester.totalWeeks || 18), '如：1-16') +
      '<div style="display:flex;gap:9px;margin-top:14px">' +
        '<button class="btn block" data-act="arrange-cancel">取消</button>' +
        '<button class="btn block primary" data-act="arrange-save">加入课表</button></div>';
  }

  function saveArrange() {
    var d = ui.draft;
    if (!d) { toast('先在网格上拖出节次'); return; }
    var name = formVal('name');
    if (!name) { toast('课程名不能为空'); return; }
    var start = Math.min(d.start, d.end), end = Math.max(d.start, d.end);
    var range = formVal('weeks') || ('1-' + (state.semester.totalWeeks || 18));
    var m = range.match(/(\d+)\s*-\s*(\d+)/);
    var w0 = m ? +m[1] : 1, w1 = m ? +m[2] : (state.semester.totalWeeks || 18);
    var colors = ['sky', 'mint', 'sand', 'rose', 'violet', 'green', 'leaf'];
    state.courses.push({
      id: 'my' + Date.now(),
      name: name,
      teacher: formVal('teacher'),
      room: formVal('room'),
      day: d.day,
      start: start,
      end: end,
      weeks: [w0, w1],
      ranges: [[w0, w1]],
      color: colors[state.courses.length % colors.length]
    });
    save();
    ui.arrange = false;
    ui.draft = null;
    closeSheet();
    render({ top: false });
    toast('已加入课表');
  }

  /** 课表搜索：按课程名 / 教师 / 教室过滤 */
  function sheetSearch() {
    var q = (ui.query || '').trim().toLowerCase();
    var all = state.courses.slice().sort(function (a, b) {
      return (a.day - b.day) || (a.start - b.start);
    });
    var hit = all.filter(function (c) {
      if (!q) return true;
      return [c.name, c.teacher, c.room].join(' ').toLowerCase().indexOf(q) >= 0;
    });
    var rows = hit.slice(0, 40).map(function (c) {
      var wk = c.weeks && c.weeks.length
        ? '第 ' + c.weeks[0] + '-' + c.weeks[c.weeks.length - 1] + ' 周'
        : '未设置周次';
      return '<button class="search-row" data-act="search-open" data-id="' + esc(c.id) + '">' +
        '<span class="sr-day">' + L.WEEK_CN[c.day - 1] + '</span>' +
        '<span class="sr-lb"><b>' + esc(c.name) + '</b>' +
          '<span>' + esc([c.teacher, shortRoom(c.room)].filter(Boolean).join(' · ') || '未填写') + ' · ' + wk + '</span></span>' +
        '<span class="sr-per">第 ' + c.start + '-' + c.end + ' 节</span></button>';
    }).join('');

    return handle() + hd('搜索课程') +
      '<input class="search-input" data-search value="' + esc(ui.query || '') + '" placeholder="课程名 / 教师 / 教室">' +
      '<div class="search-list">' + (rows || '<div class="empty" style="padding:22px 0">没有匹配的课程</div>') + '</div>';
  }

  /** 成绩与绩点：加权平均、绩点、逐门列表，支持手动录入与从教务导入 */
  function sheetGrades() {
    var list = state.scores || [];
    var w = list.length ? L.weighted(list) : { avg: 0, gpa: 0, credit: 0 };
    var rows = list.map(function (s, i) {
      var gp = L.gradePoint(+s.score) || 0;
      return '<button class="gr-row" data-act="del-grade" data-i="' + i + '">' +
        '<span class="gr-lb"><b>' + esc(s.name) + '</b><span>' + s.credit + ' 学分 · 绩点 ' + gp.toFixed(1) + '</span></span>' +
        '<span class="gr-score">' + esc(String(s.score)) + '</span></button>';
    }).join('');

    return handle() + hd('成绩与绩点') +
      '<div class="gr-kpis">' +
        '<div><b>' + (w.avg ? w.avg.toFixed(1) : '—') + '</b><span>加权平均</span></div>' +
        '<div><b>' + (w.gpa ? w.gpa.toFixed(2) : '—') + '</b><span>平均绩点</span></div>' +
        '<div><b>' + (w.credit ? w.credit.toFixed(1) : '0') + '</b><span>已修学分</span></div>' +
      '</div>' +
      '<div style="display:flex;gap:9px;margin:12px 0">' +
        '<button class="btn block blue" data-act="add-score">＋ 手动录入</button>' +
        '<button class="btn block" data-act="grade-import">从教务导入</button>' +
      '</div>' +
      '<div class="search-list">' + (rows || '<div class="empty" style="padding:20px 0">还没有成绩，先录一门试试</div>') + '</div>' +
      '<p class="hint" style="margin:10px 2px 0">点条目可删除；数据只存本机，不上传。</p>';
  }

  function sheetStats() {
    var week = currentWeek();
    var totalWeeks = Math.max(1, state.semester.totalWeeks || 18);
    var periodsPerWeek = [];
    var sum = 0;
    for (var w = 1; w <= totalWeeks; w++) {
      var n = L.coursesOfWeek(state.courses, w).reduce(function (acc, c) {
        return acc + Math.max(1, (c.end || c.start) - c.start + 1);
      }, 0);
      periodsPerWeek.push(n);
      sum += n;
    }
    var done = periodsPerWeek.slice(0, Math.max(0, week - 1)).reduce(function (x, y) { return x + y; }, 0);
    var pct = sum ? Math.round(done / sum * 100) : 0;

    // 本周每日节数
    var days = [];
    for (var d = 1; d <= 7; d++) {
      var list = L.coursesOfDay(state.courses, week, d);
      var cnt = list.reduce(function (acc, c) { return acc + Math.max(1, (c.end || c.start) - c.start + 1); }, 0);
      days.push({ day: d, cnt: cnt });
    }
    var maxDay = Math.max.apply(null, days.map(function (x) { return x.cnt; }).concat([1]));

    var dayBars = days.map(function (x) {
      var isToday = L.isoWeekday(new Date()) + 1 === x.day;
      var h = Math.round(x.cnt / maxDay * 100);
      return '<div class="st-day' + (isToday ? ' on' : '') + '">' +
        '<span>' + L.WEEK_CN[x.day - 1] + '</span>' +
        '<i><em style="height:' + Math.max(4, h) + '%"></em></i>' +
        '<b>' + x.cnt + '</b></div>';
    }).join('');

    // 周课时最多的几门课
    var byName = {};
    L.coursesOfWeek(state.courses, week).forEach(function (c) {
      var k = c.name || '未命名';
      byName[k] = (byName[k] || 0) + Math.max(1, (c.end || c.start) - c.start + 1);
    });
    var top = Object.keys(byName).map(function (k) { return { k: k, v: byName[k] }; })
      .sort(function (x, y) { return y.v - x.v; }).slice(0, 5);
    var maxTop = top.length ? top[0].v : 1;
    var rowsHtml = top.map(function (it) {
      return '<div class="st-bar"><span>' + esc(it.k) + '</span>' +
        '<i><em style="width:' + Math.round(it.v / maxTop * 100) + '%"></em></i>' +
        '<b>' + it.v + ' 节</b></div>';
    }).join('') || '<div class="empty" style="padding:14px 0">本周还没有课</div>';

    var examIn = Math.max(0, totalWeeks - week);

    return handle() + hd('学业统计') +
      '<div class="st-hero">' +
        '<div class="st-hero-top"><b>学期进度</b><span>已上 ' + done + ' 节 · ' + pct + '%</span></div>' +
        '<div class="st-progress"><i style="width:' + pct + '%"></i></div>' +
        '<div class="st-hero-foot"><span>共 ' + sum + ' 节</span><span>还剩 ' + Math.max(0, sum - done) + ' 节</span></div>' +
      '</div>' +
      '<div class="st-kpis">' +
        '<div><b>' + (periodsPerWeek[week - 1] || 0) + '</b><span>本周节数</span></div>' +
        '<div><b>' + (days[L.isoWeekday(new Date())] ? days[L.isoWeekday(new Date())].cnt : 0) + '</b><span>今天节数</span></div>' +
        '<div><b>' + examIn + '</b><span>周后考试</span></div>' +
      '</div>' +
      '<div class="sec-title">本周每日</div>' +
      '<div class="st-days">' + dayBars + '</div>' +
      '<div class="sec-title">周课时排行</div>' +
      '<div class="st-bars">' + rowsHtml + '</div>' +
      '<div style="display:flex;gap:9px;margin-top:16px"><button class="btn block primary" data-act="sheet-close">完成</button></div>';
  }

  /** 学习通通知详情：标题 / 来源 / 时间 / 正文 / 直达按钮 */
  function sheetCxNotice() {
    var notices = (state.cx && state.cx.notices) || [];
    var n = notices[ui.arg] || {};
    var dl = deadlineText(n);
    var kind = n.kind === 'exam' ? '考试' : (/考试/.test(n.title || '') ? '考试' : '作业');
    return handle() + hd('学习通通知') +
      '<div class="card" style="padding:16px 16px 18px">' +
        '<div class="cx-detail-kind"><span class="pill">' + kind + '</span>' +
          (dl ? '<span class="cx-detail-dl">' + dl + '</span>' : '') + '</div>' +
        '<div class="cx-detail-title">' + esc(n.title || '(无标题)') + '</div>' +
        '<div class="cx-detail-meta">' + esc(n.sender || '学习通') + ' · ' + esc((n.time || '').slice(0, 16)) + '</div>' +
        (n.content ? '<div class="cx-detail-body">' + esc(n.content) + '</div>' : '') +
        '<div style="display:flex;gap:9px;margin-top:14px">' +
          (n.url ? '<button class="btn primary" style="flex:1" data-act="cx-open" data-url="' + esc(n.url) + '" data-title="' + esc(n.title || '') + '">去作答 / 提交</button>' : '') +
          '<button class="btn ghost" style="flex:1" data-act="sheet-close">关闭</button>' +
        '</div>' +
      '</div>' +
      '<div class="foot">内容来自学习通通知接口，正文为节选</div>';
  }
  function sheetAbout() {
    return handle() + hd('关于') +
      '<div class="card" style="text-align:center">' +
        '<img src="app-logo.png" alt="logo" style="width:76px;height:76px;border-radius:20px;margin:2px auto 12px;display:block;box-shadow:0 6px 18px rgba(0,0,0,.14)">' +
        '<div style="font-size:22px;font-weight:800;letter-spacing:-.02em">商贸助手</div>' +
        '<div class="muted" style="font-size:12.5px;margin-top:6px;text-align:center;letter-spacing:.01em">v' + esc(APP_VER) + '</div>' +
      '</div>' +
      '<div class="card" style="margin-top:12px">' +
        '<div class="card-hd"><span class="ic">🔗</span>项目开源地址</div>' +
        '<div class="row" style="padding:10px 0">' +
          '<span class="lb"><b>github.com/xinxinyy735/shangmao</b><span>源码与安装包都在这个仓库</span></span>' +
          '<span class="rt"><button class="chip" data-act="copy-repo">复制地址</button></span>' +
        '</div>' +
        '<div style="display:flex;gap:9px;margin-top:10px">' +
          '<button class="btn primary" style="flex:1" data-act="open-repo">打开开源仓库</button>' +
        '</div>' +
        '<p class="card-desc" style="margin-top:10px">MIT 协议，欢迎查看和提 Issue。</p>' +
      '</div>' +
      '<div class="rows" style="margin-top:12px">' +
        '<div class="row"><span class="lb"><b>发布者</b><span>商贸助手 · 作者 Yxin</span></span></div>' +
        '<div class="row"><span class="lb"><b>数据</b><span>全部存本机 localStorage，无自建服务端</span></span></div>' +
        '<div class="row"><span class="lb"><b>登录</b><span>在系统 WebView 里打开学校登录页，App 不读不存密码</span></span></div>' +
        (function () { __tguWidgetRow: try { if (window.TguNative && window.TguNative.widgetStatus) { var _w = JSON.parse(window.TguNative.widgetStatus() || '{}'); var _t = _w.loadable ? '已内置（去桌面长按添加）' : (_w.exists ? '扩展在包内但系统未加载' : '扩展未找到'); return '<div class="row"><span class="lb"><b>桌面小组件</b><span>' + _t + '</span></span></div>'; } } catch (e) { } return ''; })() +
      '</div>';
  }
  function sheetNote() {
    return handle() + hd('新建便签') +
      '<div class="card"><div class="field"><label>内容</label>' +
      '<textarea data-f="text" style="min-height:90px;font-family:inherit;font-size:15px" placeholder="写点想记的，比如：周三交实验报告"></textarea></div>' +
      '<button class="btn block blue" data-act="save-note">保存</button></div>';
  }

  function sheetScore() {
    return handle() + hd('添加成绩') +
      '<div class="card">' +
      field('课程名', 'name', '', '如：概率论与数理统计') +
      '<div class="grid2">' + field('学分', 'credit', '', '3') + field('成绩', 'score', '', '92') + '</div>' +
      '<button class="btn block blue" data-act="save-score">保存</button>' +
      '<p class="card-desc" style="margin-top:10px">绩点按常用 4.0 换算：90+ 4.0 / 85+ 3.7 / 82+ 3.3 / 78+ 3.0 / 75+ 2.7 / 72+ 2.3 / 68+ 2.0 / 64+ 1.5 / 60+ 1.0。</p></div>';
  }

  function sheetExam() {
    return handle() + hd('添加考试') +
      '<div class="card">' +
      field('科目', 'name', '', '如：大学物理') +
      field('时间', 'time', '', '2026-12-30 09:00') +
      field('地点', 'room', '', '第二公共教学楼A221') +
      '<button class="btn block blue" data-act="save-exam">保存</button></div>';
  }

  function sheetRemind() {
    var wrap = function (key, title, desc) {
      return '<div class="row"><div class="lb"><b>' + title + '</b><span>' + desc + '</span></div>' +
        '<span class="switch"><input type="checkbox" data-toggle="' + key + '"' + (state.settings[key] ? ' checked' : '') + '><i></i></span></div>';
    };
    return handle() + hd('提醒设置') +
      '<div class="rows">' +
        wrap('remind', '开启上课提醒', '课前与上课时通过通知提醒') +
        wrap('notifyBefore', '课前提醒', '提前 ' + (state.settings.remindMinutes || 10) + ' 分钟提醒') +
        wrap('notifyOnStart', '上课时刻提醒', '打铃时提醒一次') +
      '</div>' +
      '<div class="foot">浏览器只在页面打开时能弹通知；要后台提醒，需要把网页装成 App（加桌面）或使用原生版。</div>' +
      '<div style="margin-top:12px"><button class="btn block" data-act="notify-test">发一条系统通知测试</button></div>';
  }

  /* ================= 交互 ================= */
  function shiftWeek(delta) {
    var w = activeWeek() + delta;
    if (w < 1) w = 1;
    if (w > state.semester.totalWeeks) w = state.semester.totalWeeks;
    ui.week = w;
    render({ top: true });
  }

  function toggleTodo(id) {
    state.todos.forEach(function (t) { if (t.id === id) t.done = !t.done; });
    save();
    renderSheet();
    render();
  }

  function formVal(name) {
    var node = qs('[data-f="' + name + '"]');
    return node ? node.value.trim() : '';
  }

  function saveNote() {
    var text = formVal('text');
    if (!text) { toast('写点什么再保存'); return; }
    state.notes.unshift({ id: 'n' + Date.now(), text: text, at: new Date().toISOString() });
    save(); closeSheet(); render();
    toast('已保存');
  }

  function saveScore() {
    var name = formVal('name'), credit = parseFloat(formVal('credit')), score = parseFloat(formVal('score'));
    if (!name) { toast('课程名不能为空'); return; }
    if (!(credit > 0)) { toast('学分要大于 0'); return; }
    if (!(score >= 0 && score <= 100)) { toast('成绩填 0-100'); return; }
    state.scores.push({ name: name, credit: credit, score: score });
    save(); closeSheet(); render();
    toast('已添加');
  }

  function saveExam() {
    var name = formVal('name');
    if (!name) { toast('科目不能为空'); return; }
    state.exams.push({ name: name, time: formVal('time'), room: formVal('room') });
    save(); closeSheet(); render();
    toast('已添加');
  }

  function saveCourse(id) {
    var name = formVal('name');
    if (!name) { toast('课程名不能为空'); return; }
    var start = +formVal('start'), end = +formVal('end');
    if (end < start) { toast('结束节次要大于开始'); return; }
    var w1 = parseInt(formVal('w1'), 10) || 1, w2 = parseInt(formVal('w2'), 10) || 16;
    if (w2 < w1) { toast('周次范围不对'); return; }

    var payload = {
      name: name,
      teacher: formVal('teacher'),
      room: formVal('room'),
      day: +formVal('day'),
      start: start,
      end: end,
      weeks: [w1, w2]
    };

    if (id) {
      var co = byId(id);
      if (co) { Object.keys(payload).forEach(function (k) { co[k] = payload[k]; }); }
    } else {
      payload.id = 'c' + Date.now();
      payload.color = ['sky', 'mint', 'sand', 'green', 'violet', 'rose', 'leaf'][state.courses.length % 7];
      state.courses.push(payload);
    }
    save(); closeSheet(); render();
    toast('已保存');
  }

  function deleteCourse(id) {
    var co = byId(id);
    if (!co) return;
    if (!window.confirm('删除「' + co.name + '」？')) return;
    state.courses = state.courses.filter(function (c) { return c.id !== id; });
    save(); closeSheet(); render();
    toast('已删除');
  }

  function applyJson() {
    var raw = formVal('json');
    var data;
    try { data = JSON.parse(raw); } catch (e) { toast('JSON 格式不对：' + e.message); return; }
    if (Array.isArray(data)) data = { courses: data };
    if (!data || !Array.isArray(data.courses)) { toast('缺少 courses 数组'); return; }

    var ok = true;
    data.courses.forEach(function (c, i) {
      if (!c || !c.name || !c.day || !c.start || !c.end) ok = false;
    });
    if (!ok) { toast('第几门课缺 name / day / start / end'); return; }

    state.courses = data.courses.map(function (c, i) {
      return {
        id: c.id || ('c' + Date.now() + i),
        name: c.name,
        teacher: c.teacher || '',
        room: c.room || '',
        day: +c.day,
        start: +c.start,
        end: +c.end,
        weeks: c.weeks && c.weeks.length === 2 ? [+c.weeks[0], +c.weeks[1]] : [1, 16],
        color: c.color || ['sky', 'mint', 'sand', 'green', 'violet', 'rose', 'leaf'][i % 7]
      };
    });
    if (Array.isArray(data.todos)) state.todos = data.todos;
    if (Array.isArray(data.notes)) state.notes = data.notes;
    if (data.courseNotes && typeof data.courseNotes === 'object') state.courseNotes = data.courseNotes;
    if (Array.isArray(data.scores)) state.scores = data.scores;
    if (Array.isArray(data.exams)) state.exams = data.exams;
    if (Array.isArray(data.dorm)) state.dorm = data.dorm;
    if (Array.isArray(data.homework)) state.homework = data.homework;
    if (data.semester && data.semester.start) state.semester = mix(state.semester, data.semester);
    if (data.profile) state.profile = mix(state.profile, data.profile);

    save(); closeSheet(); render();
    toast('已导入 ' + state.courses.length + ' 门课');
  }

  function copyJson() {
    var node = qs('[data-f="json"]');
    if (!node) return;
    var text = node.value;
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(function () { toast('已复制'); }, function () { fallbackCopy(node); });
    } else fallbackCopy(node);
  }
  function fallbackCopy(node) {
    node.focus(); node.select();
    try { document.execCommand('copy'); toast('已复制'); } catch (e) { toast('复制失败，手动全选吧'); }
  }

  function saveTerm() {
    var start = formVal('start');
    if (!/^\d{4}-\d{2}-\d{2}$/.test(start)) { toast('日期写成 2026-08-31'); return; }
    state.profile.name = formVal('name') || '同学';
    state.profile.school = formVal('school');
    state.profile.studentId = formVal('studentId');
    state.semester.start = start;
    state.semester.label = formVal('label') || state.semester.label;
    state.semester.totalWeeks = parseInt(formVal('totalWeeks'), 10) || 20;
    save(); closeSheet(); render();
    toast('已保存');
  }

  function resetDemo() {
    if (!window.confirm('恢复示例数据？本机改动会被覆盖。')) return;
    try { localStorage.removeItem(KEY); } catch (e) {}
    state = loadState();
    ui.week = null; ui.selDay = null;
    closeSheet(); render({ top: true });
    toast('已恢复示例数据');
  }

  function askNotify() {
    if (!('Notification' in window)) { toast('这台浏览器不支持通知'); return; }
    if (Notification.permission === 'granted') { toast('通知已开启'); return; }
    if (Notification.permission === 'denied') { toast('通知被系统禁用，去设置里打开'); return; }
    Notification.requestPermission().then(function (p) {
      toast(p === 'granted' ? '通知已开启' : '未授权通知');
    });
  }

  /* ================= 教务同步（只在 Android 壳里可用） ================= */
  function openJw(mode, payload) {
    var m = mode === 'admin' ? 'admin' : (mode === 'cx' ? 'cx' : (mode === 'repair' ? 'repair' : (mode === 'dorm' ? 'dorm' : (mode === 'study' ? 'study' : 'student'))));
    if (window.TguNative && window.TguNative.openJw) {
      try { window.TguNative.openJw(m, payload ? JSON.stringify(payload) : ''); }
      catch (e) { window.TguNative.openJw(m); }
      return;
    }
    var name = m === 'admin' ? '学校门户' : (m === 'cx' ? '学习通' : '融合服务平台');
    toast('浏览器里登录不了' + name + '，请用 Tgu App');
  }

  /** 用内置浏览器直接打开某个地址（一卡通 / 图书 / 课表这类免登录链接） */
  function openUrl(url) {
    if (!url) { toast('没有配置地址'); return; }
    if (window.TguNative && window.TguNative.openUrl) { window.TguNative.openUrl(url); return; }
    toast('网页版打不开，请用 Tgu App');
  }

  /** 发一条系统通知，用来确认通知权限/通道是否正常 */
  function testNotify() {
    if (window.TguNative && window.TguNative.notify) {
      window.TguNative.notify('Tgu 课表 · 通知测试', '看到这条说明系统通知是通的');
      toast('已发送，看看通知栏');
      return;
    }
    toast('网页版没有系统通知，请用 App');
  }

  /* 由原生 WebLoginActivity 抓到课表后回调；传进来的是 JSON 字符串 */
  /* 报修下拉：按学工页面真实的两级选项树 */
  var RT = {
    '信息化类维修': ['网络相关','一卡通相关','行政办公计算机','电子屏','人脸识别','信息安全','电控、水控、门禁等','广播打铃'],
    '后勤类-电工': ['照明','插座','线路','其他'],
    '后勤类-瓦工': [], '后勤类-木工': [], '后勤类-空调': [], '后勤类-水工': [], '后勤类-金工': [],
    '后勤其他报修': [],
    '宿舍类-电工': [], '宿舍类-瓦工': [], '宿舍类-水工': [], '宿舍类-空调': [], '宿舍类-金工': [],
    '宿舍类-木工': ['桌椅','橱柜','床铺'],
    '宿舍其他报修': []
  };
  var RA = {
    '校本部-宿舍': ['4号楼','汇通1号楼','汇通2号楼','汇通3号楼'],
    '通州湾-宿舍': [],
    '行政办公区': [],
    '公共区域': [],
    '信息化': []
  };
  function opts(map, cur, head) {
    var keys = Array.isArray(map) ? map : Object.keys(map || {});
    var h = '<option value="">' + head + '</option>';
    keys.forEach(function (k) {
      h += '<option' + (cur === k ? ' selected' : '') + '>' + k + '</option>';
    });
    return h;
  }
  var PALETTE = ['sky', 'mint', 'sand', 'green', 'violet', 'rose', 'leaf'];
  /* 同一门课永远同一个颜色（按课名哈希），重新抓取后颜色不会乱跳 */
  function hashName(s) {
    var h = 0;
    for (var i = 0; i < s.length; i++) { h = (h * 131 + s.charCodeAt(i)) >>> 0; }
    return h;
  }

  function importCourses(list) {
    var ok = [];
    (list || []).forEach(function (c) {
      if (!c || !c.name || !c.day || !c.start) return;
      var start = Math.min(12, Math.max(1, +c.start));
      var maxP = Math.max(12, P().length);
      ok.push({
        id: 'jw' + ok.length + '-' + Date.now(),
        name: String(c.name).slice(0, 40),
        teacher: String(c.teacher || '').slice(0, 16),
        room: String(c.room || '').slice(0, 30),
        day: Math.min(7, Math.max(1, +c.day)),
        start: start,
        end: Math.min(maxP, Math.max(start, +c.end || start)),
        weeks: (c.weeks && c.weeks.length === 2) ? [+c.weeks[0], +c.weeks[1]] : [1, 18],
        ranges: Array.isArray(c.ranges) ? c.ranges.map(function (r) { return [+r[0], +r[1]]; }) : [],
        oneWeek: !!c.oneWeek,
        color: PALETTE[hashName(String(c.name)) % PALETTE.length]
      });
    });
    if (!ok.length) return 0;

    // 只去掉完全重复的（同一格被渲染成多份），不做相邻合并——
    // 相邻合并会把「1-2 节」和「3-5 节」并成「1-5 节」，时间就错了
    var seen = {}, out2 = [];
    ok.forEach(function (c) {
      var k = [c.day, c.name, c.start, c.end].join('|');
      if (seen[k]) return;
      seen[k] = 1;
      out2.push(c);
    });

    // 本次只拿到「本周」范围的课：优先沿用上次抓到的完整周次区间，别把未来周次冲掉
    var prevIdx = {};
    (state.courses || []).forEach(function (p) {
      if (!p || !p.ranges || p.ranges.length < 2) return;
      prevIdx[[p.day, p.name, p.start, p.end].join('|')] = p;
    });
    out2.forEach(function (c) {
      if (!c.oneWeek) return;
      var p = prevIdx[[c.day, c.name, c.start, c.end].join('|')];
      if (p) { c.ranges = p.ranges; c.weeks = p.weeks; c.oneWeek = false; }
    });
    // 重新抓取＝整份替换（旧课表直接清空）
    state.courses = out2;
    var noWeek = out2.filter(function (c) { return !c.ranges || !c.ranges.length; }).length;
    if (noWeek > 0) {
      setTimeout(function () {
        toast(noWeek + ' 门课没抓到周次，建议再点一次 ⟳');
      }, 600);
    }
    return out2.length;
  }

  /**
   * 「无课表课程」：教务那边有这门课，但课表网格里排不下（军训、网课、实践之类）。
   * 它们没有星期/节次，进不了课表，单独存一份列出来，免得看起来"少课程"。
   */
  function importUnscheduled(list) {
    if (!Array.isArray(list)) return 0;
    var ok = [];
    list.forEach(function (u) {
      if (!u || !u.name) return;
      ok.push({
        name: String(u.name).slice(0, 30),
        teacher: String(u.teacher || '').slice(0, 16),
        code: String(u.code || '').slice(0, 20),
        cls: String(u.cls || '').slice(0, 24)
      });
    });
    state.unscheduled = ok;
    return ok.length;
  }

  function importDorm(list, source) {
    var ok = [];
    (list || []).forEach(function (d) {
      if (!d || !d.room) return;
      var sc = (d.score === null || d.score === undefined || d.score === '') ? null : Number(d.score);
      ok.push({
        room: String(d.room).slice(0, 20),
        score: isNaN(sc) ? null : sc,
        level: String(d.level || '').slice(0, 12),
        date: String(d.date || '').slice(0, 16),
        note: String(d.note || '').slice(0, 40),
        source: source === 'student' ? 'student' : 'admin'
      });
    });
    if (!ok.length) return 0;
    state.dorm = ok;
    return ok.length;
  }

  function importHomework(list) {
    var ok = [];
    (list || []).forEach(function (h) {
      if (!h || !h.title) return;
      ok.push({
        title: String(h.title).slice(0, 60),
        course: String(h.course || '').slice(0, 24),
        due: String(h.due || '').slice(0, 24),
        status: String(h.status || '').slice(0, 16),
        type: h.type === '考试' ? '考试' : '作业'
      });
    });
    if (!ok.length) return 0;
    state.homework = ok;
    return ok.length;
  }

  function importScores(list) {
    var n = 0;
    (list || []).forEach(function (s) {
      if (!s || !s.name) return;
      var score = parseFloat(s.score);
      if (isNaN(score)) return;
      var credit = parseFloat(s.credit) || 0;
      var found = null;
      for (var i = 0; i < state.scores.length; i++) {
        if (state.scores[i].name === s.name) { found = state.scores[i]; break; }
      }
      if (found) {
        found.score = score;
        if (credit) found.credit = credit;
      } else {
        // 页面没给学分时按 1 记，避免加权算成 0
        state.scores.push({ name: String(s.name).slice(0, 30), score: score, credit: credit || 1 });
      }
      n++;
    });
    return n;
  }

  function window_parseDue(s) {
    var m = String(s || '').match(/(\d{4})?[-/.]?(\d{1,2})[-/.](\d{1,2})(?:\s+(\d{1,2}):(\d{2}))?/);
    if (!m) return 0;
    var y = m[1] ? +m[1] : new Date().getFullYear();
    return new Date(y, +m[2] - 1, +m[3], +(m[4] || 23), +(m[5] || 59)).getTime();
  }

  /** 今天每节课开始前 remindMinutes 分钟，用系统通知提醒一次（App 在前台时） */
  function notifyClasses() {
    if (!(window.TguNative && window.TguNative.notify)) return;
    var now = new Date(), week = currentWeek(), today = L.isoWeekday(now) + 1;
    var list = L.coursesOfDay(state.courses, week, today) || [];
    var nowM = nowMinutes(now);
    var k = 'notified:' + now.toDateString();
    var done = {};
    try { done = JSON.parse(localStorage.getItem(k) || '{}'); } catch (e) { done = {}; }
    var remind = state.settings.remindMinutes || 10;
    list.forEach(function (c) {
      var rg = L.courseRange(c, P());
      if (!rg.known) return;
      var before = rg.start - nowM;
      var id = c.id + '@' + rg.start;
      if (before <= remind && before >= -1 && !done[id]) {
        done[id] = 1;
        window.TguNative.notify('上课提醒 · ' + (L.courseTimeLabel(c, P()) || ''),
          c.name + ' · ' + (c.room || '地点待定') + (c.teacher ? ' · ' + c.teacher : ''));
      }
    });
    try { localStorage.setItem(k, JSON.stringify(done)); } catch (e) { }
  }

  /** 把「接下来 7 天每节课的开课时刻」交给原生，退到后台也能响 */
  function scheduleWeekAlarms() {
    if (!(window.TguNative && window.TguNative.scheduleAlarms)) return;
    var remind = state.settings.remindMinutes || 10;
    var out = [], base = new Date();
    for (var d = 0; d < 7; d++) {
      var day = new Date(base.getFullYear(), base.getMonth(), base.getDate() + d);
      var week = L.weekOf(day, state.semester.start);
      var wd = L.isoWeekday(day) + 1;
      var list = L.coursesOfDay(state.courses, week, wd) || [];
      list.forEach(function (c) {
        var rg = L.courseRange(c, P());
        if (!rg.known) return;
        var t = day.getTime() + rg.start * 60000 - remind * 60000;
        if (t <= Date.now() + 60000) return;
        out.push({
          at: t,
          title: '上课提醒 · ' + (L.courseTimeLabel(c, P()) || ''),
          body: c.name + ' · ' + (c.room || '地点待定')
        });
      });
    }
    try { window.TguNative.scheduleAlarms(JSON.stringify(out)); } catch (e) { }
  }

  /** 作业截止前 36 小时内，用系统通知提醒一次 */
  function notifyHomework() {
    if (!(window.TguNative && window.TguNative.notify)) return;
    var soon = [];
    (state.homework || []).forEach(function (h) {
      if (/已完成|已提交|已批阅/.test(h.status)) return;
      var t = window_parseDue(h.due);
      if (t && t > Date.now() && t - Date.now() < 36 * 3600 * 1000) soon.push(h);
    });
    if (!soon.length) return;
    window.TguNative.notify('作业快到期', soon[0].title + (soon[0].due ? ' · ' + soon[0].due : ''));
  }

  function storageRowText() {
    var st = storageState();
    return st.ok ? ('已授权 · ' + st.root) : '未授权，点这里去开启（日志/报告要写到 Yxin助手 文件夹）';
  }
  /** 存储权限状态与目标目录 */
  function storageState() {
    try {
      if (window.TguNative && window.TguNative.storageInfo) {
        var raw = window.TguNative.storageInfo() || '';
        var parts = raw.split('|');
        return { ok: parts[0] === '1', root: parts[1] || '' };
      }
    } catch (e) { }
    return { ok: false, root: '' };
  }
  /** 后台白名单状态（原生提供，网页版返回未知） */
  function bgStatusText() {
    try {
      if (window.TguNative && window.TguNative.isBackgroundAllowed) {
        return window.TguNative.isBackgroundAllowed() ? '已允许后台常驻' : '未允许，点这里去设置';
      }
    } catch (e) { }
    return '需要在 App 里设置';
  }
  /** 原生把自定义 logo（data URL）塞进来 */
  /* 调试钩子：自动化测试用，不影响界面 */
  window.__TGU_DEBUG = function () {
    return {
      tab: ui.tab, week: ui.week, arrange: ui.arrange, draft: ui.draft, sheet: ui.sheet,
      courses: (state.courses || []).length, scores: (state.scores || []).length
    };
  };

  window.TGU_SETLOGO = function (d) {
    if (!d) return '0';
    LOGO_SRC = String(d);
    if (ui.tab === 'me') render({ top: false });
    return '1';
  };
  /** 原生壳把 App 版本号传进来（显示在「我的 / 关于」里） */
  window.__tguRenameSave = function () {
    try {
      var _inp = el('renameInput');
      var _nv = (_inp && _inp.value || '').trim();
      if (!_nv) { toast('先写个名字'); return; }
      state.profile.name = _nv.slice(0, 8);
      save();
      closeSheet();
      render({ top: true });
      toast('好，' + state.profile.name + '同学');
    } catch (e) {
      try { toast('改名失败：' + e.message); } catch (e2) { }
    }
  };
  window.TGU_SETVER = function (v) {
    if (!v) return '0';
    APP_VER = String(v);
    if (ui.sheet === 'about') renderSheet();
    else if (ui.tab === 'me') render({ top: false });
    return '1';
  };

  /** 原生壳把欢迎页起的名字传进来 */
  window.TGU_SETNAME = function (n) {
    if (!n) return '0';
    state.profile.name = String(n).slice(0, 8);
    save();
    render({ top: true });
    return '1';
  };

  window.TguSync = function (payload, mode) {
    var data;
    try {
      data = typeof payload === 'string' ? JSON.parse(payload) : payload;
    } catch (e) {
      toast('同步失败：返回的不是 JSON');
      return '0';
    }
    var from = mode === 'admin' ? 'admin' : 'student';
    if (data && data.user && data.user.name) {
      state.profile.name = String(data.user.name).slice(0, 6);
    }
    var nC = importCourses(data && data.courses);
    var nD = importDorm(data && data.dorm, from);
    var nH = importHomework(data && data.homework);
    var nS = importScores(data && data.scores);
    var nU = importUnscheduled(data && data.unscheduled);

    if (!nC && !nD && !nH && !nS) {
      // 抓取失败：把清空前备份的课表恢复回来
      if (backupCourses && backupCourses.length) {
        state.courses = backupCourses;
        backupCourses = null;
        save();
        render({ top: true });
        toast('这次没抓到，已恢复原课表');
        return '0';
      }
      ui.cap = data || {};
      openSheet('capture');
      return '0';
    }

    if (nC) backupCourses = null;

    state.lastSync = Date.now();
    save();
    setTimeout(function () { scheduleWeekAlarms(); }, 800);
    ui.week = null;
    render({ top: true });
    toast('已同步' + (nC ? ' ' + nC + ' 门课' : '') + (nD ? ' ' + nD + ' 条卫生' : '') + (nH ? ' ' + nH + ' 条作业' : '') + (nS ? ' ' + nS + ' 门成绩' : '') + (nU ? '（另有无课表课程 ' + nU + ' 门）' : ''));
    if (nH) setTimeout(notifyHomework, 1200);
    return String(nC + nD + nH + nS);
  };

  /* ================= 事件 ================= */
  /* __tguActBridge: iOS 键盘弹起时首点被吞，touchend 直接派发 click */
document.addEventListener('touchend', function (e) {
  try {
    var _el = e.target && e.target.closest ? e.target.closest('[data-act]') : null;
    if (!_el) return;
    e.preventDefault();
    _el.click();
  } catch (err) { }
}, { passive: false });

document.addEventListener('click', function (e) {
    var t = e.target.closest ? e.target.closest('[data-act]') : null;
    if (!t) return;
    var act = t.getAttribute('data-act');

    switch (act) {
      case 'tab': setTab(t.getAttribute('data-tab')); break;
      case 'week': shiftWeek(parseInt(t.getAttribute('data-delta'), 10)); break;
      case 'week-now': ui.week = null; render({ top: true }); break;
      case 'agenda-range': ui.agendaAll = t.getAttribute('data-all') === '1'; render({ top: true }); break;
      case 'day': ui.selDay = parseInt(t.getAttribute('data-day'), 10); render({ top: true }); break;
      case 'study': ui.study = t.getAttribute('data-study'); render({ top: true }); break;
      case 'quick': openSheet('quick'); break;
      case 'notify': openSheet('notify'); break;
      case 'course': openSheet('course', t.getAttribute('data-id')); break;
      case 'save-course-note': {
        var id = t.getAttribute('data-id');
        var box = document.querySelector('[data-note="' + id + '"]');
        if (!state.courseNotes) state.courseNotes = {};
        var txt = box ? box.value.trim() : '';
        if (txt) state.courseNotes[id] = txt; else delete state.courseNotes[id];
        save();
        toast(txt ? '笔记已保存' : '笔记已清空');
        break;
      }
      case 'save-note': saveNote(); break;
      case 'sheet-close': closeSheet(); break;
      case 'todo': toggleTodo(t.getAttribute('data-id')); break;
      case 'ntab': ui.ntab = t.getAttribute('data-ntab'); renderSheet(); break;
      case 'new-course': openSheet('courseEdit', null); break;
      case 'edit-course': openSheet('courseEdit', byId(t.getAttribute('data-id'))); break;
      case 'save-course': saveCourse(t.getAttribute('data-id')); break;
      case 'del-course': deleteCourse(t.getAttribute('data-id')); break;
      case 'add-note': openSheet('note'); break;
      case 'save-note': saveNote(); break;
      case 'del-note':
        if (!window.confirm('删除这张便签？')) break;
        state.notes.splice(parseInt(t.getAttribute('data-i'), 10), 1);
        persist(); toast('便签已删除');
        break;
      case 'add-score': openSheet('score'); break;
      case 'save-score': saveScore(); break;
      case 'del-score':
        state.scores.splice(parseInt(t.getAttribute('data-i'), 10), 1);
        persist(); toast('已删除');
        break;
      case 'add-exam': openSheet('exam'); break;
      case 'save-exam': saveExam(); break;
      case 'del-exam':
        state.exams.splice(parseInt(t.getAttribute('data-i'), 10), 1);
        persist(); toast('已删除');
        break;
      case 'read-exams':
        openJw('student');
        break;
      case 'import': openSheet('import'); break;
      case 'copy-json': copyJson(); break;
      case 'apply-json': applyJson(); break;
      case 'reset-demo': resetDemo(); break;
      case 'term': openSheet('term'); break;
      case 'term-set':
        state.settings.term = t.getAttribute('data-term') === 'spring' ? 'spring' : 'winter';
        save(); closeSheet(); render({ top: true });
        toast(state.settings.term === 'spring' ? '已切到春季作息' : '已切到冬季作息');
        break;
      case 'save-term': saveTerm(); break;
      case 'pg-send': {
        var ph = (document.getElementById('pg-phone') || {}).value || '';
        ph = ph.trim();
        if (ph.length < 11) { toast('手机号不对'); break; }
        try { window.TguNative.pgSendCode(ph); toast('正在发送…'); } catch (e) { toast('发送失败'); }
        break;
      }
      case 'pg-login': {
        var ph2 = ((document.getElementById('pg-phone') || {}).value || '').trim();
        var cd2 = ((document.getElementById('pg-code2') || {}).value || '').trim();
        if (ph2.length < 11 || !cd2) { toast('手机号或验证码没填'); break; }
        try { window.TguNative.pgLogin(ph2, cd2); toast('正在登录…'); } catch (e) { toast('登录失败'); }
        break;
      }
      case 'pg-buy': {
        var gid = t.getAttribute('data-goods') || (state.pg && state.pg.device && state.pg.device.goodsId) || '';
        var sku = t.getAttribute('data-sku') || '';
        var org = t.getAttribute('data-org') || '';
        var nm = t.getAttribute('data-name') || '洗衣机';
        if (!gid || !sku) { toast('缺少设备/套餐信息'); break; }
        state.pg = state.pg || {};
        state.pg.pending = { goodsId: gid, skuId: sku, orgId: org, name: nm };
        save();
        try { window.TguNative.pgBuy(gid, sku, org); toast('正在下单…'); } catch (e) { toast('下单失败'); }
        break;
      }
      case 'pg-pay': {
        var o = (state.pg && state.pg.order) || null;
        if (!o || !o.orderNo) { toast('先下单'); break; }
        var pt = +(t.getAttribute('data-pt') || 2);
        try { window.TguNative.pgPay(o.orderNo, pt); toast(pt === 2 ? '正在用余额支付…' : '正在拉起支付宝…'); } catch (e) { toast('支付失败'); }
        break;
      }
      case 'pg-paid': {
        var o2 = (state.pg && state.pg.order) || null;
        if (!o2 || !o2.orderNo) { toast('没有进行中的订单'); break; }
        try { window.TguNative.pgPayStatus(o2.orderNo, o2.payType || 13); toast('正在查支付结果…'); } catch (e) { toast('查询失败'); }
        break;
      }
      case 'pg-scan': {
        try {
          if (window.TguNative && window.TguNative.pgScan) { window.TguNative.pgScan(); }
          else { toast('当前版本不支持扫码'); }
        } catch (e) { toast('打不开扫码页'); }
        break;
      }
      case 'pg-query': {
        var el = document.getElementById('pg-code');
        var code = el ? (el.value || '').trim() : '';
        if (!code) { toast('先粘扫码链接或机器码'); break; }
        state.pg = state.pg || {};
        state.pg.code = code;
        save();
        try {
          if (!(window.TguNative && window.TguNative.pgQuery)) { toast('网页版不支持'); break; }
          toast('正在查这台机器…');
          window.TguNative.pgQuery(code);
        } catch (e) { toast('查询失败：' + e.message); }
        break;
      }
      case 'pg-clear': {
        state.pg = { code: '' };
        save();
        render({ top: false });
        break;
      }
      case 'jw':
        if (t.getAttribute('data-refresh')) {
          // 重新抓取：先清空当前课表（失败会自动恢复）
          backupCourses = state.courses.slice();
          state.courses = [];
          save();
          render({ top: true });
          toast('已清空旧课表，正在重新抓取…');
        }
        openJw(t.getAttribute('data-mode'));
        break;
      case 'open': openUrl(t.getAttribute('data-url')); break;
      case 'notify-test': testNotify(); break;
      case 'copy-repo': {
        copyText('https://github.com/xinxinyy735/shangmao');
        break;
      }
      case 'open-repo': {
        try {
          if (window.TguNative && window.TguNative.openExternal) {
            window.TguNative.openExternal('https://github.com/xinxinyy735/shangmao');
          } else {
            window.open('https://github.com/xinxinyy735/shangmao', '_blank');
          }
        } catch (e) { copyText('https://github.com/xinxinyy735/shangmao'); }
        break;
      }
      case 'dorm-toggle': {
        state.life = state.life || {};
        state.life.dormOpen = !state.life.dormOpen;
        save();
        render({ top: false });
        break;
      }
      case 'dorm': openSheet('dorm'); break;
      case 'grab': openJw('admin'); break;
    case 'repair-submit':
      if (!rf.phone.match(/^\d{6,}$/)) { toast('先填手机号'); return; }
      if (!rf.place.trim()) { toast('先填详细地点'); return; }
      openJw('repair', { phone: rf.phone, type: rf.type1 + (rf.type2 ? '-' + rf.type2 : ''), area: rf.area1 + (rf.area2 ? '-' + rf.area2 : ''), place: rf.place, desc: rf.desc, note: rf.note });
      break;
      case 'copy-capture': copyCapture(); closeSheet(); break;
      case 'open-ext': {
        var which = t.getAttribute('data-what');
        var link = which === 'pdd' ? PDD_CODE : TB_CODE;
        if (window.TguNative && window.TguNative.openExternal) {
          try { window.TguNative.openExternal(link); toast('正在打开…'); break; } catch (e) { }
        }
        openUrl(link);
        break;
      }
      case 'pickup': {
        var pkey = t.getAttribute('data-key') || 'taobao';
        if (window.TguNative && window.TguNative.openPickup) {
          try { window.TguNative.openPickup(pkey); break; } catch (e) { }
        }
        if (window.TguNative && window.TguNative.openExternal) {
          try { window.TguNative.openExternal(PDD_LINKS[pkey] || TB_CODE); break; } catch (e) { }
        }
        openUrl(PDD_LINKS[pkey] || TB_CODE);
        break;
      }
      case 'pdd-code': {
        // 拼多多这条 302 到 open.weixin.qq.com 的 OAuth，只能在微信里打开：
        // 复制链接 + 唤起微信，用户粘到聊天窗口点开就能拿身份码
        if (window.TguNative && window.TguNative.copy) {
          try { window.TguNative.copy(PDD_CODE); } catch (e) { }
        } else {
          copyText(PDD_CODE);
        }
        toast('拼多多链接已复制，正在打开微信…');
        setTimeout(function () {
          if (window.TguNative && window.TguNative.openExternal) {
            try { window.TguNative.openExternal('weixin://'); return; } catch (e) { }
          }
          openUrl('weixin://');
        }, 900);
        break;
      }
      case 'copy': {
        var what = t.getAttribute('data-what');
        var pkv = state.pickup || {};
        var val = what === 'pk_pdd' ? (pkv.pdd || '') : (pkv.tb || '');
        if (!val) { toast('还没填'); break; }
        copyText(val);
        break;
      }
      case 'stats': openSheet('stats'); break;
      case 'grades': openSheet('grades'); break;
      case 'search': openSheet('search'); break;
      case 'arrange': {
        ui.arrange = !ui.arrange;
        ui.draft = null;
        render({ top: false });
        toast(ui.arrange ? '排课模式：在网格上拖出节次' : '已退出排课');
        break;
      }
      case 'arrange-cancel': {
        ui.arrange = false; ui.draft = null;
        closeSheet(); render({ top: false });
        break;
      }
      case 'arrange-save': saveArrange(); break;
      case 'search-open': {
        var id2 = t.getAttribute('data-id');
        closeSheet();
        var co2 = byId(id2);
        ui.week = co2 && co2.weeks && co2.weeks.length ? co2.weeks[0] : currentWeek();
        ui.arrange = false;
        render({ top: true });
        setTimeout(function () { openSheet('course', id2); }, 120);
        break;
      }
      case 'grade-import': {
        closeSheet();
        if (window.TguNative && window.TguNative.openJw) window.TguNative.openJw('score', '');
        else toast('网页版请手动录入');
        break;
      }
      case 'del-grade': {
        var gi = Number(t.getAttribute('data-i'));
        state.scores.splice(gi, 1);
        save(); renderSheet(); render({ top: false });
        toast('已删除');
        break;
      }
      case 'modules': openSheet('modules'); break;
      case 'about': openSheet('about'); break;
      case 'check-update': if (window.checkUpdate) window.checkUpdate(true); break;
      case 'api-test': {
        (function () {
          toast('接口探测中，请稍候…');
          var creds = window.TguJsbc ? window.TguJsbc.creds() : { user: '', pass: '' };
          if (!creds.user || !creds.pass) { toast('先在我的里填教务账号密码'); return; }
          var c = new window.TguJsbc.Client(creds.user, creds.pass);
          var tasks = [];
          c.login().then(function () {
            var list = [
              ['getLoginUser', function () { return c.portalJson('/getLoginUser'); }],
              ['getMessageCount', function () { return c.portalJson('/getMessageCount'); }],
              ['getSidebarCount', function () { return c.portalJson('/getSidebarCount', { query: { wid: '32190398694937894' } }); }],
              ['getNewsNotify', function () { return c.portalJson('/userNotify/getNewsNotify'); }],
              ['getLoginUserAndGuest', function () { return c.portalJson('/getLoginUserAndGuest'); }],
              ['card_TODO', function () { return c.execCard('32190398694937894', 'SYS_CARD_TODOTASK', 'render', { lang: 'zh_CN', platformType: 0 }); }],
              ['card_PERSONALDATA', function () { return c.execCard('2550560642514622', 'SYS_CARD_PERSONALDATA', 'renderData', { lang: 'zh_CN', platformType: 0 }); }],
              ['jsxsd_cjcx_frm', function () { return c.jsxsdGet('/jsxsd/kscj/cjcx_frm'); }],
              ['jsxsd_grade_list', function () { return c.grade(''); }]
            ];
            var ps = list.map(function (it) {
              return it[1]().then(function (j) { return { k: it[0], ok: true, v: j }; })
                .catch(function (e) { return { k: it[0], ok: false, v: String(e && e.message || e) }; });
            });
            return Promise.all(ps);
          }).then(function (arr) {
            window.__apiTestData = arr.map(function (x) {
              var t = '';
              try { t = JSON.stringify(x.v); } catch (e) { t = String(x.v); }
              return (x.ok ? '✔ ' : '✘ ') + x.k + '\n' + String(t).slice(0, 900);
            }).join('\n\n');
            if (openSheet) openSheet('apiTest'); else toast('拿不到界面');
          }).catch(function (e) {
            window.__apiTestData = '失败：' + (e && e.message ? e.message : e);
            if (openSheet) openSheet('apiTest');
          });
        })();
        break;
      }
case 'jsbc-test': {
        (function () {
          toast('接口直连：正在登录…');
          var creds = window.TguJsbc ? window.TguJsbc.creds() : { user: '', pass: '' };
          if (!creds.user || !creds.pass) { toast('先在我的里填教务账号密码'); return; }
          var c = new window.TguJsbc.Client(creds.user, creds.pass);
          c.login().then(function () {
            return c.timetable('2026-2027-1');
          }).then(function (html) {
            var courses = window.TguJsbc.parseTimetable(html);
            if (!courses.length) { toast('接口返回课表但解析为空'); return; }
            state.courses = courses; save(); render({ top: true });
            toast('接口直连成功：' + courses.length + ' 门课程');
          }).catch(function (e) { toast('接口直连失败：' + (e && e.message ? e.message : e)); });
        })();
        break;
      }
      case 'update-go': { var _uu = t.getAttribute('data-url') || ''; try { if (_uu && window.TguNative && window.TguNative.openExternal) window.TguNative.openExternal(_uu); } catch (e) { } break; }
      case 'logo': openSheet('logo'); break;
      case 'cx-login': {
        var u = (document.querySelector('[data-cx=user]') || {}).value || '';
        var pw = (document.querySelector('[data-cx=pass]') || {}).value || '';
        u = u.trim();
        if (!u || !pw) { toast('先填学习通账号和密码'); break; }
        if (!(window.TguNative && window.TguNative.cxLogin)) { toast('网页版不支持'); break; }
        toast('正在登录学习通…');
        setTimeout(function () {
          try {
            var r = JSON.parse(window.TguNative.cxLogin(u, pw) || '{}');
            if (r.ok) {
              state.cx = state.cx || {};
              state.cx.loggedIn = true;
              state.cx.user = u;
              state.cx.failCount = 0;
              save();
              render({ top: false });
              toast('学习通已连接');
              cxSyncCourses(true);
            } else {
              handleCxLoginFail(r, u);
            }
          } catch (e) { toast('登录失败：' + e.message); }
        }, 30);
        break;
      }
      case 'cx-rate': {
        state.cx = state.cx || {};
        state.cx.studyRate = parseFloat(t.getAttribute('data-rate') || '1.5');
        save(); render({ top: false });
        break;
      }
      case 'cx-study-save': {
        var box = document.querySelector('[data-cx=study]');
        state.cx = state.cx || {};
        state.cx.studyUrl = box ? box.value.trim() : '';
        save(); render({ top: false });
        toast(state.cx.studyUrl ? '链接已保存' : '已清空');
        break;
      }
      case 'cx-study': {
        var box2 = document.querySelector('[data-cx=study]');
        var u = (box2 ? box2.value.trim() : '') || (state.cx && state.cx.studyUrl) || '';
        if (!u) { toast('先粘贴课程学习页链接'); break; }
        state.cx = state.cx || {};
        state.cx.studyUrl = u;
        save();
        if (window.TguNative && window.TguNative.openCxStudy) {
          try { window.TguNative.openCxStudy(u, (state.cx.studyRate || 1.5)); } catch (e) { toast('打不开：' + e.message); }
        } else { toast('网页版不支持'); }
        break;
      }
      case 'cx-auto': {
        // 不再跳网页：直接走接口刷课，界面自己画实时进度
        state.cx = state.cx || {};
        var caCid = t.getAttribute('data-cid') || '';
        var caClz = t.getAttribute('data-clz') || '';
        if (!caCid || !caClz) { toast('缺少课程参数，先刷新课程'); break; }
        startCxRun(state.cx.studyRate || 1.5);
        try {
          if (window.TguNative.cxRun) {
            window.TguNative.cxRun(caCid, caClz, (state.cx.studyRate || 1.5), t.getAttribute('data-name') || '');
          } else {
            window.TguNative.apiStudy(caCid, caClz, (state.cx.studyRate || 1.5));
          }
        } catch (e) { toast('启动失败：' + e.message); }
        break;
      }
      case 'cx-auto-all': {
        var cl0 = (state.cx && state.cx.studyList) || [];
        if (!cl0.length) { toast('先刷新课程'); break; }
        try {
          if (window.TguNative.cxRunAll) {
            // 全部走隐藏内核队列，不打开任何页面
            window.TguNative.cxRunAll(JSON.stringify(cl0), (state.cx.studyRate || 1.5));
            startCxRun(state.cx.studyRate || 1.5);
            toast('已排队 ' + cl0.length + ' 门课（后台刷，不跳页）');
          } else if (window.TguNative.cxRun) {
            window.TguNative.cxRun(cl0[0].courseId, cl0[0].clazzid, (state.cx.studyRate || 1.5), cl0[0].name || '');
            startCxRun(state.cx.studyRate || 1.5);
          } else {
            toast('当前版本不支持');
          }
        } catch (e) { toast('启动失败：' + e.message); }
        break;
      }
      case 'cx-api-all': {
        state.cx = state.cx || {};
        var all2 = state.cx.studyList || [];
        if (!all2.length) { toast('先刷新课程'); break; }
        try {
          window.TguNative.apiStudyAll(JSON.stringify(all2), (state.cx.studyRate || 1.5));
          toast('接口刷课已启动（' + all2.length + ' 门）');
        } catch (e) { toast('启动失败'); }
        break;
      }
      case 'cx-api': {
        state.cx = state.cx || {};
        var cl1 = state.cx.studyList || [];
        if (!cl1.length) { toast('先刷新课程'); break; }
        var c1 = cl1[0] || null;
        var cid1 = t.getAttribute('data-cid') || (c1 && c1.courseId) || '';
        var clz1 = t.getAttribute('data-clz') || (c1 && c1.clazzid) || '';
        if (!cid1 || !clz1) { toast('缺少课程参数'); break; }
        try { window.TguNative.apiStudy(cid1, clz1, (state.cx.studyRate || 1.5)); toast('接口刷课已启动'); } catch (e) { toast('启动失败'); }
        break;
      }
      case 'cx-relogin': {
        try {
          if (window.TguNative && window.TguNative.openCxWeb) {
            window.TguNative.openCxWeb('https://passport2.chaoxing.com/login', '学习通登录');
            toast('登完回来点「刷新课程」');
          }
        } catch (e) { toast('打不开'); }
        break;
      }
      case 'cx-probe': {
        var pl = (state.cx && state.cx.studyList) || [];
        if (!pl.length) { toast('先刷新课程'); break; }
        try {
          window.TguNative.cxProbeAll(JSON.stringify(pl));
          toast('正在探测 ' + pl.length + ' 门课的任务点…');
        } catch (e) { toast('探测失败'); }
        break;
      }
      case 'cx-courses': {
        loadCxCourses(true);
        break;
      }
      case 'cx-sign': {
        var box = document.querySelector('[data-cx=sign]');
        var u = (box ? box.value.trim() : '') || (state.cx && state.cx.signUrl) || '';
        state.cx = state.cx || {};
        if (u) state.cx.signUrl = u;
        save();
        try {
          if (u && window.TguNative.openCxWeb) window.TguNative.openCxWeb(u, '签到');
          else window.TguNative.openCxSign();
        } catch (e) { toast('打不开签到页'); }
        break;
      }
      case 'cx-sign-open': {
        var su = t.getAttribute('data-url') || '';
        try { window.TguNative.openCxWeb(su, '签到'); } catch (e) { toast('打不开'); }
        break;
      }
      case 'cx-sign-save': {
        var sb = document.querySelector('[data-cx=sign]');
        state.cx = state.cx || {};
        state.cx.signUrl = sb ? sb.value.trim() : '';
        save(); render({ top: false });
        toast(state.cx.signUrl ? '签到链接已保存' : '已清空');
        break;
      }
      case 'cx-sms': {
        closeSheet();
        try { window.TguNative.openCxSmsLogin(); } catch (e) { toast('打不开登录页'); }
        break;
      }
      case 'cx-manual': {
        closeSheet();
        try { window.TguNative.openCxLogin(); } catch (e) { toast('打不开登录页'); }
        break;
      }
      case 'cx-detail': {
        var idx = parseInt(t.getAttribute('data-i') || '-1', 10);
        if (idx >= 0) openSheet('cxnotice', idx);
        break;
      }
      case 'cx-open': {
        var u = t.getAttribute('data-url') || '';
        var ti = t.getAttribute('data-title') || '';
        if (u && window.TguNative && window.TguNative.openCxWeb) {
          try { window.TguNative.openCxWeb(u, ti); } catch (e) { toast('打不开：' + e.message); }
        } else { toast('这条通知没有可提交的链接'); }
        break;
      }      case 'cx-sync': { cxSyncCourses(false); break; }
      case 'cx-notices': { cxRefreshNotices(true); break; }      case 'storage': {
        if (window.TguNative && window.TguNative.requestStorage) {
          try { window.TguNative.requestStorage(); } catch (e) { toast('打不开系统设置'); }
        } else { toast('网页版无需设置'); }
        break;
      }
      case 'background': {
        if (window.TguNative && window.TguNative.openBackgroundPermission) {
          try { window.TguNative.openBackgroundPermission(); } catch (e) { toast('打不开系统设置'); }
        } else { toast('网页版无需设置'); }
        break;
      }
      case 'report': {
        var payload = {};
        try {
          payload = {
            courses: (state.courses || []).length,
            dorm: (state.dorm || []).length,
            unscheduled: (state.unscheduled || []).length,
            scores: (state.scores || []).length,
            lastSync: state.lastSync || 0,
            semester: state.semester,
            settings: state.settings,
            quote: state.quote || '',
            profile: { name: state.profile.name, school: state.profile.school, city: state.profile.city },
            tab: ui.tab,
            week: activeWeek()
          };
        } catch (e) { }
        if (window.TguNative && window.TguNative.makeReport) {
          try { window.TguNative.makeReport(JSON.stringify(payload)); } catch (e) { toast('生成报告失败'); }
        } else { toast('网页版不支持生成报告'); }
        break;
      }
      case 'welcome': {
        if (window.TguNative && window.TguNative.openWelcome) {
          try { window.TguNative.openWelcome(); } catch (e) { toast('打不开欢迎页'); }
        } else { toast('网页版没有欢迎页'); }
        break;
      }
      case 'logo-pick': {
        closeSheet();
        if (window.TguNative && window.TguNative.pickLogo) {
          try { window.TguNative.pickLogo(); } catch (e) { toast('这台手机打不开相册'); }
        } else { toast('网页版不支持换 Logo'); }
        break;
      }
      case 'logo-reset': {
        closeSheet();
        if (window.TguNative && window.TguNative.resetLogo) {
          try { window.TguNative.resetLogo(); } catch (e) { }
        } else { LOGO_SRC = 'school-logo.png'; render({ top: false }); toast('已恢复默认校徽'); }
        break;
      }
      case 'rename': openSheet('rename'); break;
      case 'rename-save': {
        var nv = (el('renameInput') && el('renameInput').value || '').trim();
        if (!nv) { toast('先写个名字'); break; }
        state.profile.name = nv.slice(0, 8);
        save();
        closeSheet();
        render({ top: true });
        toast('好，' + state.profile.name + '同学');
        break;
      }
      case 'remind': openSheet('remind'); break;
      default: break;
    }
  });

  /** 启动时同步原生侧的学习通登录态（重装/清缓存后 H5 本地状态可能是旧的） */
  function syncCxStatus() {
    try {
      if (!(window.TguNative && window.TguNative.cxStatus)) return;
      var r = JSON.parse(window.TguNative.cxStatus() || '{}');
      state.cx = state.cx || {};
      var before = !!state.cx.loggedIn;
      state.cx.loggedIn = !!r.loggedIn;
      if (r.user) state.cx.user = r.user;
      if (before !== state.cx.loggedIn) render({ top: false });
      // 已登录但本地没有待办（重装/换机后），自动拉一次
      if (state.cx.loggedIn && !(state.cx.notices || []).length) cxRefreshNotices(false);
    } catch (e) { }
  }
  /* 「今」按钮：跟着滚动隐藏/浮现，不挡内容；本周时自动消失 */
  (function () {
    var lastY = 0, idleTimer = null, hidden = false;
    function updateFab() {
      var fab = document.querySelector('.fab-now');
      if (!fab) return;
      var v = el('view');
      var atNow = activeWeek() === currentWeek();
      if (atNow) { fab.classList.add('gone'); return; }
      fab.classList.remove('gone');
      if (hidden) fab.classList.add('hide'); else fab.classList.remove('hide');
    }
    document.addEventListener('scroll', function (e) {
      var t = e.target;
      if (!t || t.id !== 'view') return;
      var y = t.scrollTop;
      if (Math.abs(y - lastY) > 6) hidden = y > lastY;   // 往下滚隐藏
      lastY = y;
      updateFab();
      clearTimeout(idleTimer);
      idleTimer = setTimeout(function () { hidden = false; updateFab(); }, 700);
    }, true);
    window.addEventListener('tgu:render', updateFab);
    setInterval(updateFab, 1200);
  })();
  /* ================= 学习通 ================= */
  /** 学习通登录失败分类处理：密码错 / 需要验证码 / 被冻结 */
  function handleCxLoginFail(r, account) {
    state.cx = state.cx || {};
    var code = r.code || 'other';
    if (code === 'badpass') {
      state.cx.failCount = (state.cx.failCount || 0) + 1;
      save();
      var pw = document.querySelector('[data-cx=pass]');
      if (pw) { pw.value = ''; pw.focus(); }
      toast('密码不对，已清空密码框' + (state.cx.failCount >= 2 ? '（第 ' + state.cx.failCount + ' 次，先别试了）' : ''));
      if (state.cx.failCount >= 2) askCaptchaLogin('账号可能被临时保护，建议用验证码登录');
      return;
    }
    if (code === 'captcha') { askCaptchaLogin('学习通要求验证码'); return; }
    if (code === 'locked') { toast(r.msg || '账号被临时冻结，过 15 分钟再试'); return; }
    toast(r.msg || '登录失败');
  }

  /** 引导去手动登录（自动填好账号密码，只留验证码给用户） */
  function askCaptchaLogin(reason) {
    if (!(window.TguNative && window.TguNative.openCxLogin)) { toast(reason); return; }
    ui.sheet = 'cxask';
    ui.arg = reason;
    renderSheet();
  }

  /** 验证码引导弹层 */
  function sheetCxAsk() {
    var reason = String(ui.arg || '需要验证码');
    return handle() + hd('需要验证码') +
      '<div class="card" style="padding:16px">' +
        '<p class="card-desc" style="font-size:13px;line-height:1.7">' + esc(reason) + '。' +
          '我会把账号密码填好，你只需要输 4 位验证码。</p>' +
        '<div style="display:flex;gap:9px;margin-top:14px">' +
          '<button class="btn primary" style="flex:1" data-act="cx-manual">图形验证码</button>' +
          '<button class="btn ghost" style="flex:1" data-act="cx-sms">短信验证码</button>' +
        '</div>' +
      '</div>';
  }

  function cxSyncCourses(silent) {
    if (!(window.TguNative && window.TguNative.cxSchedule)) return;
    if (!silent) toast('正在拉取学习通课表…');
    setTimeout(function () {
      try {
        var r = JSON.parse(window.TguNative.cxSchedule(0) || '{}');
        if (!r.ok) { toast(r.msg || '课表拉取失败'); return; }
        var list = (r.courses || []).map(function (c) {
          return {
            id: c.id, name: c.name, teacher: c.teacher, room: c.room,
            day: c.day, start: c.start, span: c.span,
            weeks: c.weeks || [], source: 'cx'
          };
        });
        // 学习通课程作为「来源 cx」保留；教务课表已经有时不覆盖，只在没课时补上
        if (!state.courses || !state.courses.length) {
          state.courses = list;
          state.semester = state.semester || {};
          if (r.schoolYear) state.semester.label = (r.schoolYear || '') + (r.semester ? ' ' + r.semester : '');
          if (r.maxWeek) state.semester.totalWeeks = r.maxWeek;
          if (r.currentWeek) state.semester.weekOverride = r.currentWeek;
        }
        state.cx = state.cx || {};
        state.cx.loggedIn = true;
        state.cx.lastSync = Date.now();
        state.lastSync = Date.now();
        state.cx.courseCount = list.length;
        state.cx.courses = list;
        save();
        render({ top: false });
        if (list.length) toast('学习通课表已更新 · ' + list.length + ' 门课');
        else if ((state.courses || []).length) toast('学习通没有课表数据，继续用门户课表');
        else toast('学习通课表是空的（学校没同步过去）');
        cxRefreshNotices(true);
      } catch (e) { toast('课表拉取失败：' + e.message); }
    }, 30);
  }

  function cxRefreshNotices(loud) {
    try { window.__cxRefresh = cxRefreshNotices; } catch (e) { }
    if (!(window.TguNative && window.TguNative.cxNotices)) return;
    setTimeout(function () {
      try {
        var r = JSON.parse(window.TguNative.cxNotices(2) || '{}');
        if (!r.ok) { if (loud) toast(r.msg || '待办刷新失败'); return; }
        state.cx = state.cx || {};
        state.cx.loggedIn = true;
        state.cx.notices = (r.list || []).slice(0, 20);
        state.cx.lastSync = Date.now();
        save();
        if (ui.tab === 'study' || ui.tab === 'life' || ui.tab === 'course') render({ top: false });
        if (loud) toast('待办已更新 · ' + state.cx.notices.length + ' 条');
      } catch (e) { if (loud) toast('待办解析失败：' + e.message); }
    }, 30);
  }
  /* ================= 一言（每次打开换一条） ================= */
  var LOCAL_QUOTES = [
    '山有木兮木有枝，心悦君兮君不知',
    '纸上得来终觉浅，绝知此事要躬行',
    '不积跬步，无以至千里',
    '愿你走出半生，归来仍是少年',
    '慢慢来，比较快',
    '今日事，今日毕',
    '学如逆水行舟，不进则退',
    '路虽远，行则将至'
  ];

  function loadQuote() {
    var done = false;
    function use(t) {
      if (done) return;
      done = true;
      t = String(t || '').replace(/\s+/g, ' ').trim();
      if (!t || t.length > 60) return;
      state.quote = t;
      try { save(); } catch (e) { }
      if (ui.tab === 'course') render({ top: false });
    }
    try {
      fetch('https://v1.hitokoto.cn/?encode=text&charset=utf-8', { cache: 'no-store' })
        .then(function (r) { return r.ok ? r.text() : ''; })
        .then(function (t) { use(t); })
        .catch(function () { });
    } catch (e) { }
    // 3 秒还没回来就用本地备选，离线也不会空着
    setTimeout(function () {
      if (!done) use(LOCAL_QUOTES[Math.floor(Math.random() * LOCAL_QUOTES.length)]);
    }, 3000);
  }
  /* 每周自动同步一次课表（老师可能调课）；7 天内同步过就不打扰 */
  function maybeWeeklySync() {
    if (!(window.TguNative && window.TguNative.openJw)) return;
    if (!state.courses || !state.courses.length) return;
    var age = state.lastSync ? (Date.now() - state.lastSync) : Infinity;
    if (age < 7 * 86400000) return;
    if (!navigator.onLine) return;
    try {
      toast('本周还没同步，正在自动获取…');
      window.TguNative.openJw('admin', '');
    } catch (e) { }
  }
  /* 课表左右滑动切换上一周 / 下一周（手指横向滑动超过 60px 才算，避免误触纵向滚动） */
  (function () {
    var sx = 0, sy = 0, tracking = false;
    document.addEventListener('touchstart', function (e) {
      if (ui.tab !== 'course' || !e.target.closest || !e.target.closest('.tt')) { tracking = false; return; }
      if (e.touches.length !== 1) { tracking = false; return; }
      sx = e.touches[0].clientX;
      sy = e.touches[0].clientY;
      tracking = true;
    }, { passive: true });
    document.addEventListener('touchend', function (e) {
      if (!tracking) return;
      tracking = false;
      var t = e.changedTouches && e.changedTouches[0];
      if (!t) return;
      var dx = t.clientX - sx, dy = t.clientY - sy;
      if (Math.abs(dx) < 60 || Math.abs(dx) < Math.abs(dy) * 1.6) return;
      var dir = dx < 0 ? 1 : -1;
      if (dx < 0) { ui.week = Math.max(1, activeWeek() + 1); }
      else { ui.week = Math.max(1, activeWeek() - 1); }
      render({ top: false });
      animateWeek(dir);
      toast('第 ' + activeWeek() + ' 周');
    }, { passive: true });
  })();
  document.addEventListener('touchstart', function (e) {
    if (!ui.arrange || !e.target.closest || !e.target.closest('.tt-body')) return;
    var t0 = e.touches && e.touches[0];
    if (!t0) return;
    arrangeTouchStart({ clientX: t0.clientX, clientY: t0.clientY, preventDefault: function () { } });
  }, { passive: false });
  document.addEventListener('touchmove', function (e) {
    if (!ui.draft) return;
    var t0 = e.touches && e.touches[0];
    if (!t0) return;
    arrangeTouchMove({ clientX: t0.clientX, clientY: t0.clientY, preventDefault: function () { } });
  }, { passive: false });
  document.addEventListener('touchend', function () {
    if (ui.draft) arrangeTouchEnd();
  });
  document.addEventListener('touchcancel', function () {
    if (ui.draft) arrangeTouchEnd();
  });

  document.addEventListener('input', function (e) {
    var box = e.target;
    if (!box || !box.hasAttribute || !box.hasAttribute('data-search')) return;
    ui.query = box.value;
    var list = document.querySelector('.search-list');
    if (list && ui.sheet === 'search') {
      var pos = box.selectionStart;
      renderSheet();
      var again = document.querySelector('[data-search]');
      if (again) { again.focus(); try { again.setSelectionRange(pos, pos); } catch (err) { } }
    }
  });

  document.addEventListener('change', function (e) {
    var key = e.target.getAttribute && e.target.getAttribute('data-toggle');
    if (!key) return;
    state.settings[key] = e.target.checked;
    save();
    if (key === 'remind' && e.target.checked) askNotify();
    toast(e.target.checked ? '已开启' : '已关闭');
  });

  document.addEventListener('input', function (e) {
    var f = e.target && e.target.getAttribute && e.target.getAttribute('data-f');
    // 玻璃液态效果滑杆：实时生效并记住
    if (e.target && e.target.hasAttribute && e.target.hasAttribute('data-glass')) {
      var v = parseInt(e.target.value, 10) || 0;
      state.settings.glass = v;
      applyGlass();
      var b = e.target.parentNode && e.target.parentNode.querySelector('.gv');
      if (b) b.textContent = v;
      save();
      return;
    }
    if (f && f.indexOf('pk_') === 0) {
      state.pickup = state.pickup || { pdd: '', tb: '' };
      state.pickup[f === 'pk_pdd' ? 'pdd' : 'tb'] = e.target.value;
      save();
      return;
    }
    if (f) { rf[f] = e.target.value; if (f === 'type1') rf.type2 = ''; if (f === 'area1') rf.area2 = ''; if (f === 'type1' || f === 'area1') render({ top: true }); }
    if (e.target.getAttribute && e.target.getAttribute('data-input') === 'q') {
      ui.q = e.target.value;
      var box = el('notifyList');
      if (box) box.innerHTML = notifyList();
    }
  });

  el('sheetRoot').addEventListener('click', function (e) {
    if (e.target === this) closeSheet();
  });

  document.addEventListener('keydown', function (e) {
    if (e.key === 'Escape' && ui.sheet) closeSheet();
  });

  /* 每 20 秒刷一次倒计时 / “现在”线；顺便看看有没有要提醒的课 */
  setInterval(function () {
    if (!ui.sheet && (ui.tab === 'course' || ui.tab === 'agenda')) render();
    notifyClasses();
  }, 20000);
  /* 打开就补一次，并把未来 7 天的提醒交给系统闹钟 */
  setTimeout(function () { notifyClasses(); scheduleWeekAlarms(); }, 1500);
  syncCxStatus();
  setTimeout(syncCxStatus, 1200);
  setTimeout(maybeWeeklySync, 4000);
  loadQuote();

  if ('serviceWorker' in navigator && location.protocol.indexOf('http') === 0) {
    navigator.serviceWorker.register('./sw.js').catch(function () {});
  }

  /* 深链/演示用：?tab=agenda&week=13&study=score&sheet=notify */
  var deep = null;
  try { deep = new URLSearchParams(location.search); } catch (e) { deep = null; }
  if (deep) {
    var tab = deep.get('tab');
    if (tab && { course: 1, agenda: 1, study: 1, me: 1 }[tab]) ui.tab = tab;
    var wk = parseInt(deep.get('week'), 10);
    if (wk > 0) ui.week = wk;
    var st = deep.get('study');
    if (st) ui.study = st;
    var sd = parseInt(deep.get('day'), 10);
    if (sd > 0) ui.selDay = sd;
  }

  applyGlass();
  render();
  window.addEventListener('resize', function () { layoutTabInd(); });
  window.addEventListener('orientationchange', function () { setTimeout(layoutTabInd, 120); });

  if (deep && deep.get('sheet')) openSheet(deep.get('sheet'));
})();

/* ===== GitHub 版本检测（可自主选择是否更新） ===== */
(function () {
  var REPO = 'xinxinyy735/shangmao';
  var API = 'https://api.github.com/repos/' + REPO + '/releases/latest';
  function parts(v) { return String(v || '').replace(/^[vV]/, '').split(/[^0-9]+/).filter(Boolean).map(Number); }
  function cmp(a, b) {
    var x = parts(a), y = parts(b);
    for (var i = 0; i < Math.max(x.length, y.length); i++) {
      var m = x[i] || 0, n = y[i] || 0;
      if (m !== n) return m > n ? 1 : -1;
    }
    return 0;
  }
  function tip(m) { try { if (window.__tguToast) { window.__tguToast(m); return; } } catch (e) { } }
  window.__tguUpdateInfo = null;
  window.__sheetUpdate = function () {
    var d = window.__tguUpdateInfo || {};
    var notes = String(d.notes || '（无更新说明）').replace(/[<>&]/g, function (c) { return c === '<' ? '&lt;' : (c === '>' ? '&gt;' : '&amp;'); });
    return '<div class="handle"></div>' +
      '<div class="sheet-hd"><h3>发现新版本</h3><button data-act="sheet-close">关闭</button></div>' +
      '<p class="hint" style="margin:0 0 10px">当前 v' + (window.__TGU_APPVER || '') + ' · 最新 ' + (d.tag || '') + '</p>' +
      '<div class="card" style="max-height:36dvh;overflow:auto"><pre style="white-space:pre-wrap;margin:0;font-size:12.5px">' + notes + '</pre></div>' +
      '<div style="margin-top:14px;display:flex;gap:9px">' +
        '<button class="btn primary" data-act="update-go" data-url="' + (d.url || '') + '">前往下载</button>' +
        '<button class="btn ghost" data-act="sheet-close">稍后再说</button>' +
      '</div>';
  };
  window.checkUpdate = function (manual) {
    if (window.__tguChecking) return;
    window.__tguChecking = true;
    if (manual) tip('正在检查更新…');
    try {
      if (window.TguNative && window.TguNative.checkUpdate) {
        var raw = window.TguNative.checkUpdate() || '';
        var jn = null;
        try { jn = JSON.parse(raw); } catch (e) { jn = null; }
        if (jn && jn.tag_name) { window.__tguChecking = false; onRelease(jn, manual); return; }
      }
    } catch (e) { }
    var urls = [API, 'https://gh-proxy.com/' + API, 'https://ghfast.top/' + API, 'https://ghproxy.net/' + API];
    (function tryFetch(i) {
      if (i >= urls.length) { window.__tguChecking = false; if (manual) tip('检查失败：网络不可用'); return; }
      fetch(urls[i], { headers: { 'Accept': 'application/vnd.github+json' } })
        .then(function (r) { return r.json(); })
        .then(function (j) {
          if (j && j.tag_name) { window.__tguChecking = false; onRelease(j, manual); }
          else tryFetch(i + 1);
        })
        .catch(function () { tryFetch(i + 1); });
    })(0);
  };
  function onRelease(j, manual) {
    var tag = j && j.tag_name ? String(j.tag_name) : '';
    if (!tag) { if (manual) tip('检查失败：拿不到发布信息'); return; }
    if (cmp(tag, window.__TGU_APPVER || '0') <= 0) { if (manual) tip('已是最新版本 v' + (window.__TGU_APPVER || '')); return; }
    window.__tguUpdateInfo = { tag: tag, notes: j.body || '', url: j.html_url || ('https://github.com/' + REPO + '/releases/latest') };
    if (window.__tguOpenSheet) window.__tguOpenSheet('update'); else tip('发现新版本 ' + tag);
  };
})();

/* ===== 学校接口直连（测试版）：CAS 纯 HTTP 登录 + 门户 + 教务课表 ===== */
(function () {
  var CLIENT = 'https://client.casb.jsbc.edu.cn:5443';
  var CAS_PREFIX = '/https/webvpnf632aa79d797ca3e26392ad110ba91c1c5f45d96500c642f102d02b1dfa601fc';
  var PORTAL_PREFIX = '/https/webvpn867ff80c6a833af6ffd471764b0d4b7872725ffd1d963947cbdf8b64505b2832';
  var JXS_PREFIX = '/https/webvpn9adfeeb952e8d7c3a6ee625ba0dd528b6a598f17a6f60bec01d57a751c95dbdf';
  var UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36';
  var HOST_MAP = { 'authserver.jsbc.edu.cn': CAS_PREFIX, 'jwglqz.jsbc.edu.cn': JXS_PREFIX, 'ehall.jsbc.edu.cn': PORTAL_PREFIX };
  var seq = 0, pending = {};
  window.__tguHttpRes = function (id, json) {
    var cb = pending[id]; if (!cb) return; delete pending[id];
    try { cb(JSON.parse(json)); } catch (e) { cb({ status: 0, headers: {}, text: '' }); }
  };
  function http(o) {
    return new Promise(function (res) {
      var id = 'h' + (++seq); pending[id] = res;
      try {
        if (window.TguNative && window.TguNative.httpRequest) {
          window.TguNative.httpRequest(JSON.stringify({ id: id, method: o.method || 'GET', url: o.url, headers: o.headers || {}, body: o.body || null }));
        } else { delete pending[id]; res({ status: 0, headers: {}, text: '' }); }
      } catch (e) { delete pending[id]; res({ status: 0, headers: {}, text: '' }); }
    });
  }

  function Client(user, pass) { this.user = user; this.pass = pass; this.jar = {}; this.logged = false; this.jsxsd = false; }
  Client.prototype.cookieHeader = function () { var a = []; for (var k in this.jar) a.push(k + '=' + this.jar[k]); return a.join('; '); };
  Client.prototype.store = function (res) {
    var sc = res.headers['set-cookie']; if (!sc) return;
    var list = Array.isArray(sc) ? sc : [sc];
    for (var i = 0; i < list.length; i++) {
      var pair = String(list[i]).split(';')[0];
      var j = pair.indexOf('=');
      if (j > 0) this.jar[pair.slice(0, j).trim()] = pair.slice(j + 1).trim();
    }
  };
  Client.prototype.rewrite = function (u) {
    try { var x = new URL(u); var p = HOST_MAP[x.hostname]; return p ? CLIENT + p + x.pathname + x.search : x.toString(); } catch (e) { return u; }
  };
  Client.prototype.raq = function (url, opts) {
    opts = opts || {};
    var h = { 'User-Agent': UA, 'Accept': 'text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8', 'Accept-Language': 'zh-CN,zh;q=0.9' };
    if (Object.keys(this.jar).length) h['Cookie'] = this.cookieHeader();
    for (var k in (opts.headers || {})) h[k] = opts.headers[k];
    return http({ method: opts.method || 'GET', url: url, headers: h, body: opts.body || null });
  };
  Client.prototype.follow = async function (url, opts, max) {
    max = max || 20;
    var res = await this.raq(url, opts);
    for (var i = 0; i < max; i++) {
      this.store(res);
      var loc = res.headers['location'];
      if (!loc || [301, 302, 303, 307, 308].indexOf(res.status) < 0) break;
      var next = this.rewrite(new URL(loc, url).toString());
      var hh = {};
      for (var k in ((opts && opts.headers) || {})) if (k !== 'Content-Type' && k !== 'Content-Length') hh[k] = opts.headers[k];
      url = next; opts = { method: 'GET', headers: hh };
      res = await this.raq(url, opts);
    }
    return { res: res, url: url };
  };
  Client.prototype.login = async function () {
    var casUrl = CLIENT + CAS_PREFIX + '/authserver/login?service=' + encodeURIComponent(CLIENT + '/enlink/api/client/callback/cas');
    var first = await this.follow(casUrl);
    var html = first.res.text || '';
    function pick(re) { var m = html.match(re); return m ? m[1] : ''; }
    var execution = pick(/name="execution"[^>]*value="([^"]*)"/);
    var lt = pick(/name="lt"[^>]*value="([^"]*)"/);
    var salt = pick(/id="pwdEncryptSalt"[^>]*value="([^"]+)"/);
    if (!salt || !execution) throw new Error('CAS 登录页解析失败');
    var enc = '';
    try { enc = window.TguNative.jsbcEnc(salt, this.pass) || ''; } catch (e) { }
    if (!enc) throw new Error('密码加密失败');
    var body = 'username=' + encodeURIComponent(this.user) + '&password=' + encodeURIComponent(enc)
      + '&captcha=&_eventId=submit&cllt=userNameLogin&lt=' + encodeURIComponent(lt)
      + '&execution=' + encodeURIComponent(execution) + '&rmShown=1';
    await this.follow(casUrl, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Referer': casUrl, 'Origin': CLIENT }, body: body });
    await this.follow(CLIENT + CAS_PREFIX + '/authserver/login?service=' + encodeURIComponent('https://ehall.jsbc.edu.cn/login'));
    this.logged = true;
    return this;
  };
  Client.prototype.portalJson = async function (path, opts) {
    opts = opts || {};
    if (!this.logged) await this.login();
    var qs = '';
    var q = opts.query || {};
    for (var k in q) qs += encodeURIComponent(k) + '=' + encodeURIComponent(q[k]) + '&';
    qs += 'enlink-vpn';
    var url = CLIENT + PORTAL_PREFIX + '/' + String(path).replace(/^\//, '') + '?' + qs;
    var h = { 'Accept': 'application/json, text/plain, */*', 'X-Requested-With': 'XMLHttpRequest', 'localeLang': 'zh_CN', 'Referer': CLIENT + PORTAL_PREFIX + '/index.html' };
    var payload = null;
    if (opts.body !== undefined) { h['Content-Type'] = 'application/json'; payload = JSON.stringify(opts.body); }
    var res = await this.raq(url, { method: opts.method || 'GET', headers: h, body: payload });
    this.store(res);
    try { return JSON.parse(res.text); } catch (e) { return { errcode: '-1', errmsg: 'non-json', raw: (res.text || '').slice(0, 200) }; }
  };
  Client.prototype.execCard = async function (cardWid, cardId, method, param) {
    return this.portalJson('/execCardMethod/' + cardWid + '/' + cardId, {
      method: 'POST',
      body: { cardId: cardId, cardWid: cardWid, method: method || 'renderData', param: param || { lang: 'zh_CN', platformType: 0 }, n: Math.random() }
    });
  };
  Client.prototype.ensureJsxsd = async function (target) {
    if (this.jsxsd) return;
    target = target || '/xskb/xskb_list.do';
    var sso = await this.follow(CLIENT + JXS_PREFIX + '/jsxsd/sso.jsp?jumpUrl=' + encodeURIComponent(target));
    var html = sso.res.text || '';
    var m = html.match(/window\.location\.href\s*=\s*'([^']+)'/);
    if (m) {
      var cas = new URL(m[1]);
      var svc = cas.searchParams.get('service') || '';
      if (!svc) throw new Error('jsxsd sso.jsp 未返回 service');
      await this.follow(CLIENT + CAS_PREFIX + '/authserver/login?service=' + encodeURIComponent(svc));
    }
    this.jsxsd = true;
  };
  Client.prototype.timetable = async function (term) {
    await this.ensureJsxsd();
    var form = 'xnxq01id=' + encodeURIComponent(term || '2026-2027-1') + '&zc=&kbjcmsid=A86BE84C51154F1A871A5D3E80EF2AB2&sfFD=1&wkbkc=1';
    var res = await this.raq(CLIENT + JXS_PREFIX + '/jsxsd/xskb/xskb_list.do', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'Referer': CLIENT + JXS_PREFIX + '/jsxsd/framework/xsMainV.htmlx?jumpUrl=/xskb/xskb_list.do', 'Origin': CLIENT },
      body: form
    });
    this.store(res);
    return res.text || '';
  };

  Client.prototype.jsxsdGet = async function (path) {
    await this.ensureJsxsd();
    var res = await this.raq(CLIENT + JXS_PREFIX + path, {
      headers: { 'Referer': CLIENT + JXS_PREFIX + '/jsxsd/framework/xsMainV.htmlx' }
    });
    this.store(res);
    return res.text || '';
  };
  Client.prototype.grade = async function (term) {
    await this.ensureJsxsd();
    var form = 'xnxq01id=' + encodeURIComponent(term || '') + '&kcmc=&kch=&xsfs=all';
    var res = await this.raq(CLIENT + JXS_PREFIX + '/jsxsd/kscj/cjcx_list', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded',
        'Referer': CLIENT + JXS_PREFIX + '/jsxsd/kscj/cjcx_frm',
        'Origin': CLIENT
      },
      body: form
    });
    this.store(res);
    return res.text || '';
  };

  function parseTimetable(html) {
    var out = [];
    if (!html) return out;
    var doc = new DOMParser().parseFromString(html, 'text/html');
    var table = doc.querySelector('#timetable');
    if (!table) return out;
    var trs = table.querySelectorAll('tr');
    var rows = [];
    for (var i = 0; i < trs.length; i++) {
      var tds = trs[i].querySelectorAll('td');
      if (tds.length === 7) rows.push(trs[i]);
    }
    for (var r = 0; r < rows.length; r++) {
      var th = rows[r].querySelector('th');
      var head = th ? (th.textContent || '').trim() : '';
      var hm = head.match(/(\d+)\s*[-~]\s*(\d+)/);
      var rStart = hm ? parseInt(hm[1], 10) : 1;
      var rEnd = hm ? parseInt(hm[2], 10) : rStart;
      var cells = rows[r].querySelectorAll('td');
      for (var d = 0; d < cells.length; d++) {
        var blocks = cells[d].querySelectorAll('div.kbcontent');
        for (var b = 0; b < blocks.length; b++) {
          var blk = blocks[b];
          var fonts = blk.querySelectorAll('font');
          if (!fonts.length) continue;
          var name = (fonts[0].textContent || '').trim();
          if (!name) continue;
          var teacher = '', weeksTxt = '', room = '';
          for (var f = 0; f < fonts.length; f++) {
            var t = fonts[f].getAttribute('title') || '';
            var v = (fonts[f].textContent || '').trim();
            if (!v) continue;
            if (t.indexOf('教师') >= 0) teacher = v;
            else if (t.indexOf('周次') >= 0) weeksTxt = v;
            else if (t.indexOf('教室') >= 0) room = v;
          }
          var ranges = [], start = rStart, end = rEnd;
          var wm = weeksTxt.match(/([0-9,\-]+)\s*\(周\)/);
          if (wm) {
            ranges = wm[1].split(',').map(function (s) {
              var p = s.split('-');
              var a = parseInt(p[0], 10), bb = parseInt(p[1] || p[0], 10);
              return [a, bb];
            }).filter(function (p) { return !isNaN(p[0]) && !isNaN(p[1]); });
          }
          var sm = weeksTxt.match(/\[([0-9\-]+)\s*节\]/);
          if (sm) {
            var nums = sm[1].split('-').map(function (x) { return parseInt(x, 10); }).filter(function (n) { return !isNaN(n); });
            if (nums.length) { start = Math.min.apply(null, nums); end = Math.max.apply(null, nums); }
          }
          out.push({ id: 'api' + out.length, name: name, teacher: teacher, room: room, day: d + 1, start: start, end: end, ranges: ranges });
        }
      }
    }
    return out;
  }

  window.TguJsbc = {
    Client: Client,
    parseTimetable: parseTimetable,
    creds: function () {
      try { if (window.TguNative && window.TguNative.jsbcCreds) return JSON.parse(window.TguNative.jsbcCreds() || '{}'); } catch (e) { }
      return { user: '', pass: '' };
    }
  };
})();
