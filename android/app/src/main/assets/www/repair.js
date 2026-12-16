/*
 * repair.js —— 校园报修表单的自动填写
 *
 * 学校的报修单用的是金智 xsfw（jQWidgets）：
 *   · 文字字段是普通 input；
 *   · 「报修类型 / 报修区域」不是 <select>，而是 xtype=tree 的 jqx 下拉树；
 *   · 树里的父节点是 jqx-disableselect（选不了），只能选最末级；
 *   · 子节点懒加载：点开父节点才去 /xsfw/code/xxx.do 拉数据。
 *
 * 所以不去模拟点击，直接用平台自己的两个接口：
 *   WIS_EMAP_INPUT.getInputOptions(url, cb)  → [{id,pId,name}]
 *   $(el).emapDropdownTree('setValue', [id, name])
 * 从这些记录里算出每一棵树的“叶子”，优先落在含「宿舍」的分支上，再填进去。
 *
 * 只填空着的字段，已经选过的不动。ES5，Android 6 的 WebView 也能跑。
 */
window.__TGU_REPAIR_FILL = function (d) {
  d = d || {};
  var J = window.jQuery || window.$;

  function F(el, v) {
    if (!el || !v) return false;
    try { el.value = v; } catch (e) { return false; }
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  }

  /* ---------- 1. 文字字段 ---------- */
  if (!window.__tguRepairText) {
    window.__tguRepairText = 1;
    var ins = [].slice.call(document.querySelectorAll('input[type=text],input:not([type]),textarea'));
    var ph = null, pl = null, de = null, no = null;
    ins.forEach(function (el) {
      if (el.disabled || el.readOnly) return;
      var s = (el.placeholder || '') + (el.name || '') + (el.id || '');
      if (!ph && /手机|phone|tel/i.test(s)) ph = el;
      else if (!pl && /地点|位置|place|addr/i.test(s)) pl = el;
      else if (!de && /描述|问题|desc|content/i.test(s)) de = el;
      else if (!no && /备注|remark|bz/i.test(s)) no = el;
    });
    if (F(ph, d.phone)) { }
    if (F(pl, d.place)) { }
    if (F(de, d.desc)) { }
    if (F(no, d.note)) { }
  }

  /* ---------- 2. 原生 select 的瀑布（别的表单可能用得上） ---------- */
  function vis(el) {
    try {
      var r = el.getBoundingClientRect();
      if (r.width < 3 || r.height < 3) return false;
      var s = getComputedStyle(el);
      return s.display !== 'none' && s.visibility !== 'hidden';
    } catch (e) { return false; }
  }
  function off(el) {
    if (!el) return true;
    if (el.disabled) return true;
    try { if (/disabled|is-disabled|readonly/.test(String(el.className || ''))) return true; } catch (e) { }
    return false;
  }
  var PLACEHOLDER = /^(请选择|请选|--|—|全部|不限|无|不选)$/;
  function emptySel(sel) {
    var o = sel.options[sel.selectedIndex];
    if (!o) return true;
    var t = String(o.text || '').trim();
    return !sel.value || PLACEHOLDER.test(t) || sel.selectedIndex < 0;
  }
  function pickSel(sel) {
    for (var i = 0; i < sel.options.length; i++) {
      var o = sel.options[i], t = String(o.text || '').trim();
      if (!o.value || PLACEHOLDER.test(t)) continue;
      sel.selectedIndex = i;
      sel.dispatchEvent(new Event('input', { bubbles: true }));
      sel.dispatchEvent(new Event('change', { bubbles: true }));
      return t.slice(0, 16);
    }
    return '';
  }
  function fillSelects() {
    var ss = [].slice.call(document.querySelectorAll('select'));
    var got = [], armed = false;
    for (var i = 0; i < ss.length; i++) {
      var s = ss[i];
      if (!vis(s) || off(s)) continue;
      if (s.options.length <= 1) continue;
      if (!emptySel(s)) { armed = true; continue; }   // 第一层留给用户自己选
      if (!armed) continue;
      var t = pickSel(s);
      if (t) got.push(t);
    }
    return got;
  }

  /* ---------- 3. 报修类型 / 报修区域：jqx 下拉树，直接选到叶子 ---------- */

  /** [{id,pId,name}] → 所有叶子，带完整路径 */
  function leavesOf(rows) {
    var all = {}, kids = {};
    for (var i = 0; i < rows.length; i++) {
      var r = rows[i];
      if (!r) continue;
      all[r.id] = r;
      var p = (r.pId === undefined || r.pId === null) ? '' : String(r.pId);
      (kids[p] = kids[p] || []).push(r);
    }
    function pathOf(r) {
      var p = [], c = r, guard = 0;
      while (c && guard++ < 12) {
        if (c.name && c.name !== '请选择...') p.unshift(c.name);
        c = all[c.pId];
      }
      return p.join('/');
    }
    function isRoot(r) {
      var p = (r.pId === undefined || r.pId === null) ? '' : String(r.pId);
      return !p || !all[p];
    }
    var roots = rows.filter(isRoot), out = [];
    function walk(list) {
      for (var i = 0; i < list.length; i++) {
        var c = kids[list[i].id] || [];
        if (c.length) walk(c);
        else out.push({ id: list[i].id, name: list[i].name, path: pathOf(list[i]) });
      }
    }
    walk(roots);
    return out;
  }

  /**
   * 从叶子里挑一个：
   *   · 报修类型/项目：优先含「宿舍」的分支（这单是宿舍报修）；
   *   · 报修地点/区域：先用宿舍号里的数字去对（6#305 → 6 号楼/305），对不上再退到「宿舍」分支；
   *   · 都对不上就取第一个叶子。
   */
  function chooseLeaf(leaves, caption, hint) {
    if (!leaves || !leaves.length) return null;
    var cap = String(caption || '');
    var pref = [];
    if (/地点|区域|位置/.test(cap)) {
      var digits = String(hint || '').match(/\d{2,5}/g) || [];
      if (digits.length) {
        pref = leaves.filter(function (x) {
          for (var i = 0; i < digits.length; i++) {
            if (x.path.indexOf(digits[i]) >= 0) return true;
          }
          return false;
        });
      }
      if (!pref.length) pref = leaves.filter(function (x) { return /宿舍/.test(x.path); });
    } else if (/类型|项目/.test(cap)) {
      pref = leaves.filter(function (x) { return /宿舍/.test(x.path); });
    }
    return (pref.length ? pref : leaves)[0];
  }

  /**
   * 门户挂在 WebVPN 后面时，data-url 是 `/xsfw/code/xxx.do` 这种根路径；
   * 直接请求会丢掉 `/https/webvpn<token>` 这一段前缀 → 404/JSON 错误，取不到选项。
   * 这里用当前页地址把前缀补回去。
   */
  function codeUrl(u) {
    if (!u) return '';
    if (/^https?:\/\//i.test(u)) return u;
    var loc = location.href;
    var i = loc.indexOf('/xsfw/');
    if (i >= 0 && u.charAt(0) === '/') return loc.slice(0, i) + u;
    try { return new URL(u, loc).href; } catch (e) { return u; }
  }

  function note(what) {
    window.__tguRepairPicked = (window.__tguRepairPicked || []).concat([what]);
  }

  function fillTrees() {
    if (!J || !J.fn || !J.fn.emapDropdownTree) {
      note('页面里没有下拉树组件');
      return;
    }
    if (typeof window.WIS_EMAP_INPUT === 'undefined' || !window.WIS_EMAP_INPUT.getInputOptions) {
      note('页面里没有取选项的接口');
      return;
    }
    var ts = [].slice.call(document.querySelectorAll('div[xtype=tree]'));
    if (!ts.length) return;
    ts.forEach(function (el) {
      var $el;
      try { $el = J(el); } catch (e) { return; }
      if (!$el || !$el.emapDropdownTree) return;
      var cap = String(el.getAttribute('data-caption') || el.getAttribute('data-name') || '下拉树');
      // 「报修类型」是要人自己判断的（哪一类、什么工、什么问题），不替用户猜
      if (/类型|项目/.test(cap)) return;
      var txt = '';
      try { txt = String($el.emapDropdownTree('getText') || ''); } catch (e) { txt = ''; }
      if (txt && !/请选择/.test(txt)) return;                 // 已经选过了
      var url = '';
      try { url = $el.data('url') || el.getAttribute('data-url') || ''; } catch (e) { url = ''; }
      if (!url) return;
      try {
        window.WIS_EMAP_INPUT.getInputOptions(codeUrl(url), function (rows) {
          if (!rows || !rows.length) {
            note(cap + '=取不到选项');
            return;
          }
          var hint = String(d.place || '') + ' ' + String(d.room || '');
          var leaf = chooseLeaf(leavesOf(rows), cap, hint);
          if (!leaf) {
            note(cap + '=选项里没有叶子');
            return;
          }
          try {
            $el.emapDropdownTree('setValue', [leaf.id, leaf.name]);
            note(cap + '=' + leaf.path);
          } catch (e) {
            note(cap + '=写入失败');
          }
        });
      } catch (e) {
        note(cap + '=请求异常');
      }
    });
  }

  /* ---------- 4. 给 App 用：把「报修类型」的选项树交出去，让用户自己选 ----------
   * 门户的报修类型是「某某类-什么工 → 具体问题」两级：这个必须人来定，
   * 所以 App 把选项读出来弹个两级列表，用户点完再调 __TGU_REPAIR_SET 写回去。 */

  /** 读所有树字段的叶子（异步），结果放 window.__tguTrees */
  window.__TGU_REPAIR_LOAD_OPTIONS = function () {
    var ts = [];
    try {
      ts = [].slice.call(document.querySelectorAll('div[xtype=tree]'));
    } catch (e) { }
    var pending = ts.length, result = [];
    if (!pending) { window.__tguTrees = []; return 'none'; }
    ts.forEach(function (el) {
      var cap = String(el.getAttribute('data-caption') || el.getAttribute('data-name') || '');
      var url = String(el.getAttribute('data-url') || '');
      if (!url || !window.WIS_EMAP_INPUT || !window.WIS_EMAP_INPUT.getInputOptions) {
        if (--pending === 0) window.__tguTrees = result;
        return;
      }
      try {
        window.WIS_EMAP_INPUT.getInputOptions(codeUrl(url), function (rows) {
          var leaves = rows && rows.length ? leavesOf(rows) : [];
          var cur = '';
          try { cur = String(J(el).emapDropdownTree('getText') || ''); } catch (e) { cur = ''; }
          result.push({ cap: cap, name: el.getAttribute('data-name') || '', text: cur, leaves: leaves });
          if (--pending === 0) window.__tguTrees = result;
        });
      } catch (e) {
        if (--pending === 0) window.__tguTrees = result;
      }
    });
    window.__tguTrees = null;
    return 'loading';
  };

  /** 按 caption + 叶子 id 写回某个树字段（用户在弹窗里选完之后调） */
  window.__TGU_REPAIR_SET = function (cap, id, name) {
    if (!J || !J.fn || !J.fn.emapDropdownTree) return 'no-widget';
    var ts = [].slice.call(document.querySelectorAll('div[xtype=tree]'));
    for (var i = 0; i < ts.length; i++) {
      var c = String(ts[i].getAttribute('data-caption') || ts[i].getAttribute('data-name') || '');
      if (c !== cap) continue;
      try {
        J(ts[i]).emapDropdownTree('setValue', [id, name]);
        note(cap + '=' + name);
        // 类型一变，后面常会带出依赖字段（维修项目/位置），过一会儿再补一轮
        setTimeout(function () { try { fillTrees(); } catch (e) { } }, 500);
        return 'ok';
      } catch (e) {
        return 'err';
      }
    }
    return 'not-found';
  };

  /* 轮着补：下拉树是异步取数的，选中之后还可能带出别的字段 */
  if (!window.__tguRepairLoop) {
    window.__tguRepairLoop = 1;
    var rounds = 0;
    var step = function () {
      if (rounds++ > 6) return;
      var got = fillSelects();
      fillTrees();
      if (got.length) setTimeout(step, 450);
    };
    document.addEventListener('change', function () { rounds = 0; setTimeout(step, 500); }, true);
    try {
      new MutationObserver(function () { rounds = 0; setTimeout(step, 700); })
        .observe(document.body, { childList: true, subtree: true });
    } catch (e) { }
    setTimeout(step, 300);
  } else {
    fillTrees();
  }
  return 'ok';
};
