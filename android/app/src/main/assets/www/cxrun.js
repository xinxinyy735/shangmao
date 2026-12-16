/*
 * 学习通刷课内核（在 mooc1.chaoxing.com 里运行，同源 fetch）
 * 思路来自 cxscript / 九七助手：所有请求都走页面自身的会话，
 * UA、Cookie、Referer、指纹全天然，不会触发 antispider。
 */
(function () {
  var B = window.TguCxBridge;

  function post(o) { try { B.progress(JSON.stringify(o)); } catch (e) { } }
  function finish(o) { try { B.finish(JSON.stringify(o)); } catch (e) { } }

  function md5(s) {
    function rl(n, c) { return (n << c) | (n >>> (32 - c)); }
    function au(x, y) { var l = (x & 0xFFFF) + (y & 0xFFFF), m = (x >> 16) + (y >> 16) + (l >> 16); return (m << 16) | (l & 0xFFFF); }
    function cmn(q, a, b, x, s, t) { return au(rl(au(au(a, q), au(x, t)), s), b); }
    function ff(a, b, c, d, x, s, t) { return cmn((b & c) | (~b & d), a, b, x, s, t); }
    function gg(a, b, c, d, x, s, t) { return cmn((b & d) | (c & ~d), a, b, x, s, t); }
    function hh(a, b, c, d, x, s, t) { return cmn(b ^ c ^ d, a, b, x, s, t); }
    function ii(a, b, c, d, x, s, t) { return cmn(c ^ (b | ~d), a, b, x, s, t); }
    function sb(x, y) { var xl = x.length, n = xl * 8; x.push(0x80); while (x.length % 64 !== 56) x.push(0); var l = y.length; x.push(l & 0xFF); x.push((l >> 8) & 0xFF); x.push((l >> 16) & 0xFF); x.push((l >> 24) & 0xFF); return n; }
    var str = unescape(encodeURIComponent(s));
    var bytes = [], i;
    for (i = 0; i < str.length; i++) bytes.push(str.charCodeAt(i));
    var words = [], n = bytes.length * 8;
    bytes.push(0x80); while (bytes.length % 64 !== 56) bytes.push(0);
    bytes.push(n & 0xFF); bytes.push((n >> 8) & 0xFF); bytes.push((n >> 16) & 0xFF); bytes.push((n >> 24) & 0xFF);
    for (i = 0; i < bytes.length; i += 4) words.push(bytes[i] | (bytes[i + 1] << 8) | (bytes[i + 2] << 16) | (bytes[i + 3] << 24));
    var a = 1732584193, b = -271733879, c = -1732584194, d = 271733878;
    for (i = 0; i < words.length; i += 16) {
      var oa = a, ob = b, oc = c, od = d;
      a = ff(a, b, c, d, words[i], 7, -680876936); d = ff(d, a, b, c, words[i + 1], 12, -389564586);
      c = ff(c, d, a, b, words[i + 2], 17, 606105819); b = ff(b, c, d, a, words[i + 3], 22, -1044525330);
      a = ff(a, b, c, d, words[i + 4], 7, -176418897); d = ff(d, a, b, c, words[i + 5], 12, 1200080426);
      c = ff(c, d, a, b, words[i + 6], 17, -1473231341); b = ff(b, c, d, a, words[i + 7], 22, -45705983);
      a = ff(a, b, c, d, words[i + 8], 7, 1770035416); d = ff(d, a, b, c, words[i + 9], 12, -1958414417);
      c = ff(c, d, a, b, words[i + 10], 17, -42063); b = ff(b, c, d, a, words[i + 11], 22, -1990404162);
      a = ff(a, b, c, d, words[i + 12], 7, 1804603682); d = ff(d, a, b, c, words[i + 13], 12, -40341101);
      c = ff(c, d, a, b, words[i + 14], 17, -1502002290); b = ff(b, c, d, a, words[i + 15], 22, 1236535329);
      a = gg(a, b, c, d, words[i + 1], 5, -165796510); d = gg(d, a, b, c, words[i + 6], 9, -1069501632);
      c = gg(c, d, a, b, words[i + 11], 14, 643717713); b = gg(b, c, d, a, words[i], 20, -373897302);
      a = gg(a, b, c, d, words[i + 5], 5, -701558691); d = gg(d, a, b, c, words[i + 10], 9, 38016083);
      c = gg(c, d, a, b, words[i + 15], 14, -660478335); b = gg(b, c, d, a, words[i + 4], 20, -405537848);
      a = gg(a, b, c, d, words[i + 9], 5, 568446438); d = gg(d, a, b, c, words[i + 14], 9, -1019803690);
      c = gg(c, d, a, b, words[i + 3], 14, -187363961); b = gg(b, c, d, a, words[i + 8], 20, 1163531501);
      a = gg(a, b, c, d, words[i + 13], 5, -1444681467); d = gg(d, a, b, c, words[i + 2], 9, -51403784);
      c = gg(c, d, a, b, words[i + 7], 14, 1735328473); b = gg(b, c, d, a, words[i + 12], 20, -1926607734);
      a = hh(a, b, c, d, words[i + 5], 4, -378558); d = hh(d, a, b, c, words[i + 8], 11, -2022574463);
      c = hh(c, d, a, b, words[i + 11], 16, 1839030562); b = hh(b, c, d, a, words[i + 14], 23, -35309556);
      a = hh(a, b, c, d, words[i + 1], 4, -1530992060); d = hh(d, a, b, c, words[i + 4], 11, 1272893353);
      c = hh(c, d, a, b, words[i + 7], 16, -155497632); b = hh(b, c, d, a, words[i + 10], 23, -1094730640);
      a = hh(a, b, c, d, words[i + 13], 4, 681279174); d = hh(d, a, b, c, words[i], 11, -358537222);
      c = hh(c, d, a, b, words[i + 3], 16, -722521979); b = hh(b, c, d, a, words[i + 6], 23, 76029189);
      a = hh(a, b, c, d, words[i + 9], 4, -640364487); d = hh(d, a, b, c, words[i + 12], 11, -421815835);
      c = hh(c, d, a, b, words[i + 15], 16, 530742520); b = hh(b, c, d, a, words[i + 2], 23, -995338651);
      a = ii(a, b, c, d, words[i], 6, -198630844); d = ii(d, a, b, c, words[i + 7], 10, 1126891415);
      c = ii(c, d, a, b, words[i + 14], 15, -1416354905); b = ii(b, c, d, a, words[i + 5], 21, -57434055);
      a = ii(a, b, c, d, words[i + 12], 6, 1700485571); d = ii(d, a, b, c, words[i + 3], 10, -1894986606);
      c = ii(c, d, a, b, words[i + 10], 15, -1051523); b = ii(b, c, d, a, words[i + 1], 21, -2054922799);
      a = ii(a, b, c, d, words[i + 8], 6, 1873313359); d = ii(d, a, b, c, words[i + 15], 10, -30611744);
      c = ii(c, d, a, b, words[i + 6], 15, -1560198380); b = ii(b, c, d, a, words[i + 13], 21, 1309151649);
      a = ii(a, b, c, d, words[i + 4], 6, -145523070); d = ii(d, a, b, c, words[i + 11], 10, -1120210379);
      c = ii(c, d, a, b, words[i + 2], 15, 718787259); b = ii(b, c, d, a, words[i + 9], 21, -343485551);
      a = au(a, oa); b = au(b, ob); c = au(c, oc); d = au(d, od);
    }
    function hex(v) { var s = '', i; for (i = 0; i < 4; i++) { s += ((v >> (i * 8 + 4)) & 0x0F).toString(16) + ((v >> (i * 8)) & 0x0F).toString(16); } return s; }
    return hex(a) + hex(b) + hex(c) + hex(d);
  }

  function get(url) {
    return fetch(url, { credentials: 'include' }).then(function (r) { return r.text(); });
  }

  function chapterIds(html) {
    var out = [];
    var res = [/chapterId=(\\d{5,})/g, /id="cur(\\d{5,})"/g, /"cur(\\d{5,})"/g, /cur(\\d{6,})/g];
    for (var r = 0; r < res.length; r++) {
      var m;
      while ((m = res[r].exec(html))) {
        if (out.indexOf(m[1]) < 0) out.push(m[1]);
      }
    }
    if (!out.length) {
      try {
        var nodes = document.querySelectorAll('[id^=cur],a[href*=chapterId]');
        for (var i = 0; i < nodes.length; i++) {
          var v = (nodes[i].id || '').replace(/^cur/, '');
          if (!/^\\d+$/.test(v)) {
            var mm = (nodes[i].getAttribute('href') || '').match(/chapterId=(\\d+)/);
            v = mm ? mm[1] : '';
          }
          if (v && out.indexOf(v) < 0) out.push(v);
        }
      } catch (e) { }
    }
    return out;
  }
  function parseMarg(html) {
    var p = html.indexOf('mArg');
    if (p < 0) return null;
    var b = html.indexOf('{', p);
    if (b < 0) return null;
    var d = 0, e = -1, inStr = false, esc = false;
    for (var i = b; i < html.length; i++) {
      var ch = html.charAt(i);
      if (inStr) {
        if (esc) esc = false;
        else if (ch === '\\') esc = true;
        else if (ch === '"') inStr = false;
        continue;
      }
      if (ch === '"') { inStr = true; continue; }
      if (ch === '{') d++;
      else if (ch === '}') { d--; if (d === 0) { e = i; break; } }
    }
    if (e < 0) return null;
    try { return JSON.parse(html.slice(b, e + 1)); } catch (err) { return null; }
  }

  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }

  /* ---------- 逐章导航模式：mArg 由页面自己给出，最稳 ---------- */
  window.__tguChapters = async function (courseId, clazzid) {
    try {
      var dom = [];
      var nodes = document.querySelectorAll('[id^=cur]');
      for (var di = 0; di < nodes.length; di++) {
        var idv = (nodes[di].id || '').replace(/^cur/, '');
        if (/^\\d+$/.test(idv) && dom.indexOf(idv) < 0) dom.push(idv);
      }
      if (dom.length) { window.__tguChs = dom; post({ running: true, item: '章节 ' + dom.length + ' 个(DOM)', kind: 'chapters', done: 0, total: 0 }); return dom.length; }
      var list = await get('/mycourse/studentstudycourselist?courseId=' + courseId + '&clazzid=' + clazzid + '&mooc2=1');
      var chs = chapterIds(list);
      post({ running: true, item: 'LIST ' + (list || '').slice(0, 260).replace(/\\s+/g, ' '), kind: 'chapters', done: 0, total: 0 });
      window.__tguChs = chs;
      post({ running: true, item: '章节 ' + chs.length + ' 个', kind: 'chapters', done: 0, total: 0 });
      return chs.length;
    } catch (e) {
      window.__tguChs = [];
      return 0;
    }
  };

  window.__tguDoChapter = async function (margStr, courseId, clazzid, rate, name) {
    var total = 0, passed = 0, okV = 0, okD = 0, failed = 0;
    var marg = null;
    try { marg = JSON.parse(margStr); } catch (e) { marg = null; }
    if (marg && marg.attachments && marg.attachments.length) {
      var defs = marg.defaults || {};
      for (var i = 0; i < marg.attachments.length; i++) {
        var a = marg.attachments[i];
        total++;
        if (a.isPassed) { passed++; continue; }
        var pr = a.property || {};
        var kind = ((pr.module || '') + '|' + (pr.name || '')).toLowerCase();
        var label = pr.name || pr.title || '';
        if (/video|audio|voice|\.mp4/.test(kind)) {
          post({ running: true, course: name, item: label, kind: 'video', done: passed, total: total });
          if (await heartbeat(courseId, clazzid, marg, a, rate, defs)) { okV++; passed++; } else failed++;
        } else if (/doc|\.pdf|\.ppt|\.docx|\.xls/.test(kind)) {
          post({ running: true, course: name, item: label, kind: 'doc', done: passed, total: total });
          if (await documentJob(courseId, clazzid, marg.knowledgeid || '', a)) { okD++; passed++; } else failed++;
        }
        await sleep(800);
      }
    }
    try {
      window.TguCxBridge.chapterDone(JSON.stringify({
        total: total, passed: passed, okVideo: okV, okDoc: okD, failed: failed
      }));
    } catch (e) { }
    return total;
  };
  window.__tguRunCourse = async function (courseId, clazzid, rate, name) {
    var total = 0, passed = 0, okV = 0, okD = 0, failed = 0;
    try {
      post({ running: true, course: name || courseId, item: '读取章节…', kind: 'init', done: 0, total: 0 });
      var pageHtml = document.documentElement ? document.documentElement.innerHTML : '';
      var cpiM = pageHtml.match(/cpi=(\\d+)/);
      var cpi = cpiM ? cpiM[1] : '';
      var list = await get('/mycourse/studentstudycourselist?courseId=' + courseId + '&clazzid=' + clazzid + '&mooc2=1');
      if (/antispider/i.test(list)) { finish({ ok: false, msg: 'antispider', course: name }); return; }
      var chs = chapterIds(list);
      post({ running: true, course: name, item: '章节 ' + chs.length + ' 个', kind: 'chapters', done: 0, total: 0 });
      if (!chs.length) { finish({ ok: false, msg: 'no chapters', course: name }); return; }
      for (var ci = 0; ci < chs.length; ci++) {
        var cards = await get('/knowledge/cards?clazzid=' + clazzid + '&courseid=' + courseId
          + '&knowledgeid=' + chs[ci] + '&num=0&ut=s&cpi=' + cpi + '&v=20160407-1&mooc2=1&openc=' + Date.now().toString(36));
        if (ci === 0) post({ running: true, course: name, item: 'DBG ' + cards.slice(0, 160).replace(/\\s+/g, ' '), kind: 'chapters', done: 0, total: 0 });
        var marg = parseMarg(cards);
        if (!marg) continue;
        var defs = marg.defaults || {};
        var atts = marg.attachments || [];
        for (var ai = 0; ai < atts.length; ai++) {
          var a = atts[ai];
          total++;
          if (a.isPassed) { passed++; post({ running: true, course: name, item: '已通过', kind: 'count', done: passed, total: total }); continue; }
          var pr = a.property || {};
          var kind = ((pr.module || '') + '|' + (pr.name || '')).toLowerCase();
          var label = pr.name || pr.title || '';
          if (/video|audio|voice|\.mp4/.test(kind)) {
            post({ running: true, course: name, item: label, kind: 'video', done: passed, total: total });
            var okv = await heartbeat(courseId, clazzid, marg, a, rate, defs);
            if (okv) { okV++; passed++; } else failed++;
          } else if (/doc|\.pdf|\.ppt|\.docx|\.xls/.test(kind)) {
            post({ running: true, course: name, item: label, kind: 'doc', done: passed, total: total });
            var okd = await documentJob(courseId, clazzid, chs[ci], a);
            if (okd) { okD++; passed++; } else failed++;
          }
          await sleep(900);
        }
      }
      finish({ ok: true, course: name, total: total, passed: passed, okVideo: okV, okDoc: okD, failed: failed });
    } catch (e) {
      finish({ ok: false, course: name, msg: String(e) });
    }
  };

  async function documentJob(courseId, clazzid, chapterId, att) {
    var pr = att.property || {};
    var jobid = att.jobid || pr.jobid || '';
    var jtoken = att.jtoken || pr.jtoken || '';
    if (!jobid) return false;
    var u = '/ananas/job/document?jobid=' + encodeURIComponent(jobid)
      + '&knowledgeid=' + chapterId + '&courseid=' + courseId
      + '&clazzid=' + clazzid + '&jtoken=' + encodeURIComponent(jtoken);
    var r = await get(u);
    return /"status":true/.test(r) || /"success":true/.test(r);
  }

  async function heartbeat(courseId, clazzid, marg, att, rate, defs) {
    var pr = att.property || {};
    var objectid = pr.objectid || att.objectId || '';
    var jobid = att.jobid || pr.jobid || '';
    var duration = pr.duration || att.attDuration || 0;
    var dtoken = att.dtoken || '';
    var uid = defs.userid || '';
    var fid = defs.fid || '666';
    var reportUrl = defs.reportUrl || '';
    if (!objectid || !reportUrl || !uid) return false;

    try {
      var sr = await get('/ananas/status/' + objectid + '?k=' + fid + '&flag=normal&_dc=' + Date.now());
      if (sr.charAt(0) === '{') {
        var so = JSON.parse(sr);
        if (so.objectid) objectid = so.objectid;
        if (so.duration) duration = so.duration;
        if (so.dtoken) dtoken = so.dtoken;
      }
    } catch (e) { }

    if (!duration) return false;
    var step = Math.max(30, Math.round(60 * (rate || 1.5)));
    var otherInfo = att.otherInfo || ('nodeId_' + (marg.knowledgeid || '') + '-cpi_' + (defs.cpi || ''));
    otherInfo += '&courseId=' + courseId;
    var dtype = /audio|voice/.test((pr.module || '').toLowerCase()) ? 'Audio' : 'Video';
    var last = '';
    for (var t = 0; ; t += step) {
      var fin = t >= duration;
      if (fin) t = duration;
      var isdrag = fin ? '4' : '3';
      var src = '[' + clazzid + '][' + uid + '][' + jobid + '][' + objectid + ']['
        + (t * 1000) + '][d_yHJ!$pdA~5][' + (duration * 1000) + '][0_' + duration + ']';
      var u = reportUrl + '/' + (dtoken || objectid)
        + '?clazzId=' + clazzid + '&playingTime=' + t + '&duration=' + duration
        + '&clipTime=0_' + duration + '&objectId=' + encodeURIComponent(objectid)
        + '&otherInfo=' + encodeURIComponent(otherInfo) + '&jobid=' + encodeURIComponent(jobid)
        + '&userid=' + uid + '&isdrag=' + isdrag + '&view=pc&enc=' + md5(src)
        + '&rt=' + (pr.rt || '0.9') + '&videoFaceCaptureEnc=' + encodeURIComponent(att.videoFaceCaptureEnc || '')
        + '&dtype=' + dtype + '&_t=' + Date.now()
        + '&attDuration=' + duration + '&attDurationEnc=' + encodeURIComponent(att.attDurationEnc || '');
      last = await get(u);
      post({ running: true, item: '视频 ' + t + '/' + duration + 's', kind: 'video', done: 0, total: 0 });
      if (fin) break;
      await sleep(2000);
    }
    return /"isPassed":true/.test(last) || /"success":true/.test(last);
  }
})();
