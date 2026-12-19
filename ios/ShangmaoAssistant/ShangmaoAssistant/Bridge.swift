//
//  Bridge.swift
//  商贸助手 · iOS
//
//  H5 里调用的是 window.TguNative.xxx(...)，安卓那边是 addJavascriptInterface。
//  iOS 没有这个机制，所以这里注入一段 JS 垫片，把 TguNative 的每个方法转成
//  webkit.messageHandlers.tgu.postMessage(JSON)，原生处理完再回调 TguResult.xxx。
//
//  同步返回值的几个方法（credUser / storageInfo / isBackgroundAllowed / logoData）
//  由原生在页面加载完成时预先写进 window.__TGU_CACHE，垫片直接读缓存，保证 H5 不用改成异步。
//
import Foundation

enum BridgeJS {

    /// 返回值的缓存，页面加载完成后由 Swift 侧填好
    static func cacheJS(credUser: String, storageInfo: String, backgroundAllowed: Bool,
                        logoData: String, version: String, nickname: String, pgLogged: Bool = false) -> String {
        let logo = logoData.isEmpty ? "null" : jsString(logoData)
        return """
        (function(){
          window.__TGU_CACHE = {
            credUser: \(jsString(credUser)),
            storageInfo: \(jsString(storageInfo)),
            bgAllowed: \(backgroundAllowed ? "true" : "false"),
            logo: \(logo),
            version: \(jsString(version)),
            nick: \(jsString(nickname)),
            pg: \(pgLogged ? "true" : "false")
          };
          if (window.TGU_SETVER) window.TGU_SETVER(window.__TGU_CACHE.version);
          if (window.TGU_SETNAME && window.__TGU_CACHE.nick) window.TGU_SETNAME(window.__TGU_CACHE.nick);
          if (window.TGU_SETLOGO && window.__TGU_CACHE.logo) window.TGU_SETLOGO(window.__TGU_CACHE.logo);
        })();
        """
    }

    /// 强制移动视口 + 关掉 iOS 文字自动放大
    static let viewportJS = """
    (function(){
      try {
        var m = document.querySelector('meta[name=viewport]');
        if (!m) {
          m = document.createElement('meta');
          m.name = 'viewport';
          (document.head || document.documentElement).appendChild(m);
        }
        m.setAttribute('content', 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover');
        var s = document.createElement('style');
        s.id = 'tgu-viewport-fix';
        s.textContent = 'html{-webkit-text-size-adjust:100%!important;text-size-adjust:100%!important;}[data-act="cx-auto"],[data-act="cx-auto-all"]{display:none!important;}';
        (document.head || document.documentElement).appendChild(s);
      } catch (e) {}
    })();
    """

    /// TguNative 垫片（只注入一次）
    static let shim = """
    (function(){
      if (window.TguNative) return;
      function post(name, args) {
        try {
          window.webkit.messageHandlers.tgu.postMessage({ fn: name, args: args || [] });
        } catch (e) {}
      }
      function cache() { return window.__TGU_CACHE || {}; }
      function sync(name, arg) {
        try { return window.prompt('TGU:' + name, arg == null ? '' : String(arg)) || ''; } catch (e) { return ''; }
      }
      window.TguNative = {
        openJw: function (mode, payload) { post('openJw', [mode || 'admin', payload || '']); },
        saveState: function (json) { post('saveState', [json || '']); },
        httpRequest: function (json) { post('httpRequest', [json || '{}']); },
        notify: function (title, body) { post('notify', [title || '', body || '']); },
        scheduleAlarms: function (json) { post('scheduleAlarms', [json || '[]']); },
        copy: function (text) { post('copy', [text || '']); },
        openExternal: function (url) { post('openExternal', [url || '']); },
        openUrl: function (url) { post('openUrl', [url || '']); },
        openWelcome: function () { post('openWelcome', []); },
        openBackgroundPermission: function () { post('openBackground', []); },
        requestStorage: function () { post('requestStorage', []); },
        pickLogo: function () { post('pickLogo', []); },
        resetLogo: function () { post('resetLogo', []); },
        makeReport: function (payload) { post('makeReport', [payload || '{}']); },
        credUser: function () { return cache().credUser || '' ; },
        storageInfo: function () { return cache().storageInfo || '1|Documents'; },
        isBackgroundAllowed: function () { return !!cache().bgAllowed; },
        logoData: function () { return cache().logo || ''; },
        // 学习通：同步桥（prompt → 原生同步返回 JSON）
        cxLogin: function (u, pw) { return sync('cxLogin', JSON.stringify([u || '', pw || ''])); },
        checkUpdate: function () { return sync('checkUpdate', ''); },
        jsbcEnc: function (salt, pwd) { return sync('jsbcEnc', JSON.stringify({ salt: salt || '', pwd: pwd || '' })); },
        jsbcCreds: function () { return sync('jsbcCreds', ''); },
        widgetStatus: function () { return sync('widgetStatus', ''); },
        cxCourses: function () { return sync('cxCourses', ''); },
        cxNotices: function (n) { return sync('cxNotices', String(n || 2)); },
        cxSchedule: function (w) { return sync('cxSchedule', String(w || 0)); },
        openCxLogin: function () { post('openCxStudy', []); },
        openCxStudy: function () { post('openCxStudy', []); },
        openCxSmsLogin: function () { post('openCxStudy', []); },
        openCxSign: function () { post('openCxStudy', []); },
        openCxWeb: function () { post('openCxStudy', []); },
        apiStudy: function () { },
        apiStudyAll: function () { },
        refreshCourses: function () { post('openJw', ['admin', '']); },
        updateWidget: function (json) { post('updateWidget', [json || '{}']); },
        openPickup: function (k) { post('openPickup', [k || '']); },
        pgSendCode: function (phone) { post('pgSendCode', [phone || '']); },
        pgLogin: function (phone, code) { post('pgLogin', [phone || '', code || '']); },
        pgLogged: function () { return !!cache().pg; },
        pgScan: function () { post('pgScan', []); },
        pgQuery: function (code) { post('pgQuery', [code || '']); },
        pgBuy: function (g, s, o) { post('pgBuy', [g || '', s || '', o || '']); },
        pgPay: function (orderNo, pt) { post('pgPay', [orderNo || '', String(pt || 2)]); },
        pgPayStatus: function (orderNo, pt) { post('pgPayStatus', [orderNo || '', String(pt || 13)]); },
        pgWatch: function (gid, name) { post('pgWatch', [gid || '', name || '洗衣机']); },
        pgOpen: function (url) { post('pgOpen', [url || '']); }
      };
    })();
    """

    static func jsString(_ s: String) -> String {
        let escaped = s
            .replacingOccurrences(of: "\\", with: "\\\\")
            .replacingOccurrences(of: "\"", with: "\\\"")
            .replacingOccurrences(of: "\n", with: "\\n")
            .replacingOccurrences(of: "\r", with: "")
        return "\"\(escaped)\""
    }
}
