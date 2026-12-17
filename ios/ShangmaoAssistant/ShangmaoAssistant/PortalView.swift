//
//  PortalView.swift
//  商贸助手 · iOS
//
//  门户/教务的 WKWebView 容器（对应安卓 WebLoginActivity 的主线）：
//   1. 打开 https://portal.casb.jsbc.edu.cn:5443/（WebVPN → 网上办事服务大厅）
//   2. documentStart 注入 hook.js（旁听接口），onPageFinished 后执行 extract.js（解析）
//   3. 登录页自动填账号密码并提交
//   4. 还没数据就自动推进：门户 → 教务 xskb_list.do → 再抽
//   5. 抓到就回调给 H5（window.TguSync(json, mode)）
//
//  与安卓共用同一份 hook.js / extract.js 源码，行为一致。
//
import UIKit
import WebKit

final class PortalViewController: UIViewController, WKNavigationDelegate, WKUIDelegate {

    var mode: String = "admin"          // admin / dorm
    var prefill: String = ""
    var creds: Creds!
    var onResult: ((String) -> Void)?

    private var web: WKWebView!
    private var extractJS: String = ""
    private var autofilled = false
    private var tries = 0
    private var navigatedToJw = false
    private var finished = false

    private let portalURL = "https://portal.casb.jsbc.edu.cn:5443/"
    private let timetableURL = "https://jwglqz.jsbc.edu.cn/jsxsd/sso.jsp?jumpUrl=/xskb/xskb_list.do"
    private var dormBase = ""
    private var dormJumped = false
    private let desktopUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground

        title = mode == "dorm" ? "宿舍卫生" : "课表同步"
        navigationItem.leftBarButtonItem = UIBarButtonItem(
            title: "关闭", style: .plain, target: self, action: #selector(close))

        extractJS = Self.loadResource("extract") ?? ""
        let hookJS = Self.loadResource("hook") ?? ""

        let cfg = WKWebViewConfiguration()
        cfg.allowsInlineMediaPlayback = true
        let ucc = WKUserContentController()
        ucc.addUserScript(WKUserScript(source: hookJS + "\n" + Self.autofillJS,
                                       injectionTime: .atDocumentStart,
                                       forMainFrameOnly: false))
        cfg.userContentController = ucc

        web = WKWebView(frame: view.bounds, configuration: cfg)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.navigationDelegate = self
        web.uiDelegate = self
        if mode == "dorm" {
            web.customUserAgent = desktopUA
        }
        view.addSubview(web)

        Logger.shared.i("portal open mode=\(mode) extract=\(extractJS.count)B")
        if let url = URL(string: portalURL) {
            web.load(URLRequest(url: url))
        }
    }

    private static func loadResource(_ name: String) -> String? {
        guard let url = Bundle.main.url(forResource: name, withExtension: "js") else { return nil }
        return try? String(contentsOf: url, encoding: .utf8)
    }

    /// 登录页自动填表（只在 H5 注入前定义，不主动点击）
    private static let autofillJS = """
    window.__TGU_AUTOFILL = function(user, pass) {
      try {
        var u = document.querySelector('input[name=username], #username, #un, input[name=userName]');
        var p = document.querySelector('input[name=password], #password, #pd, input[type=password]');
        if (!u || !p) return false;
        u.focus(); u.value = user;
        u.dispatchEvent(new Event('input', { bubbles: true }));
        u.dispatchEvent(new Event('change', { bubbles: true }));
        p.focus(); p.value = pass;
        p.dispatchEvent(new Event('input', { bubbles: true }));
        p.dispatchEvent(new Event('change', { bubbles: true }));
        var btn = document.querySelector('button[type=submit], input[type=submit], .login-btn, #login, a[onclick*=login]');
        if (btn) { btn.click(); return true; }
        return false;
      } catch (e) { return false; }
    };
    """

    // MARK: - 页面事件

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        let url = webView.url?.absoluteString ?? ""
        Logger.shared.i("portal page \(url)")
        captureDormBase(url)
        if mode == "dorm" && !dormJumped && !dormBase.isEmpty && !url.contains("sswsapp") {
            jumpDorm()
            return
        }

        if !autofilled, creds.has(.portal),
           url.contains("authserver/login") || url.contains("/cas/") || url.contains("login") {
            autofilled = true
            let u = creds.user(realm: .portal)
            let p = creds.pass(realm: .portal)
            webView.evaluateJavaScript("window.__TGU_AUTOFILL(\(BridgeJS.jsString(u)), \(BridgeJS.jsString(p)))") { ok, _ in
                Logger.shared.i("portal autofill ok=\(String(describing: ok))")
            }
        }
        scheduleGrab()
    }

    private func captureDormBase(_ url: String) {
        guard mode == "dorm", url.contains("/http/webvpn") else { return }
        if let r = url.range(of: "/http/webvpn") {
            let tail = url[r.upperBound...]
            if let slash = tail.firstIndex(of: "/") {
                dormBase = String(url[..<slash]) + "/"
                Logger.shared.i("dorm base \(dormBase)")
            }
        }
    }

    private func jumpDorm() {
        dormJumped = true
        let u = dormBase + "xsfw/sys/sswsapp/*default/index.do#/dorm_health_student"
        if let url = URL(string: u) {
            Logger.shared.i("dorm jump \(u)")
            web.load(URLRequest(url: url))
        }
    }

    private func scheduleGrab() {
        guard !finished else { return }
        tries += 1
        if tries > 14 {
            Logger.shared.w("portal give up after \(tries) tries")
            finish(with: "{\"courses\":[],\"dorm\":[]}")
            return
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.2) { [weak self] in
            self?.grabOnce()
        }
    }

    private func grabOnce() {
        guard !finished else { return }
        guard !extractJS.isEmpty else {
            Logger.shared.w("portal missing extract.js")
            finish(with: "{\"courses\":[],\"dorm\":[]}")
            return
        }
        if mode == "dorm" && !dormJumped {
            let js = "(function(){try{var p=performance.getEntriesByType('resource')||[];for(var i=0;i<p.length;i++){var n=p[i].name||'';if(n.indexOf('/http/webvpn')>=0)return n;}var ls=document.querySelectorAll('a,button');for(var j=0;j<ls.length;j++){var tx=(ls[j].innerText||'').trim();if(/宿舍卫生|卫生检查|宿舍服务/.test(tx)&&tx.length<20){ls[j].click();return 'clicked';}}return '';}catch(e){return '';}})()"
            web.evaluateJavaScript(js) { res, _ in
                if let t = res as? String, !t.isEmpty {
                    if t.contains("/http/webvpn") { self.captureDormBase(t) }
                    if !self.dormBase.isEmpty && !self.dormJumped { self.jumpDorm(); return }
                }
            }
        }
        web.evaluateJavaScript(extractJS) { result, error in
            if let err = error {
                Logger.shared.w("portal extract error \(err.localizedDescription)")
            }
            let text = Self.unwrap(result)
            if let text = text, !text.isEmpty,
               let data = text.data(using: .utf8),
               let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                let courses = (obj["courses"] as? [Any])?.count ?? 0
                let dorm = (obj["dorm"] as? [Any])?.count ?? 0
                Logger.shared.i("portal extract courses=\(courses) dorm=\(dorm)")
                let got = self.mode == "dorm" ? dorm > 0 : courses > 0
                if got {
                    let payload: [String: Any] = ["courses": obj["courses"] ?? [],
                                                  "dorm": obj["dorm"] ?? [],
                                                  "unscheduled": obj["unscheduled"] ?? [],
                                                  "user": obj["user"] ?? [:],
                                                  "url": obj["url"] ?? ""]
                    if let out = try? JSONSerialization.data(withJSONObject: payload),
                       let s = String(data: out, encoding: .utf8) {
                        self.finish(with: s)
                        return
                    }
                }
            }
            // 没拿到：第一次没跳教务就跳过去
            if !self.navigatedToJw, self.tries >= 2,
               let url = URL(string: self.timetableURL) {
                self.navigatedToJw = true
                Logger.shared.i("portal navigate → xskb")
                self.web.load(URLRequest(url: url))
            } else if self.tries % 4 == 0 {
                Logger.shared.i("portal reload \(self.tries)")
                self.web.reload()
            }
            self.scheduleGrab()
        }
    }

    /// WKWebView 的 evaluateJavaScript 对字符串会原样返回；安卓那边会包一层引号，这里统一剥一次
    private static func unwrap(_ value: Any?) -> String? {
        if let s = value as? String { return s }
        if let d = value as? Data { return String(data: d, encoding: .utf8) }
        return nil
    }

    private func finish(with json: String) {
        guard !finished else { return }
        finished = true
        Logger.shared.i("portal finish len=\(json.count) mode=\(mode)")
        onResult?(json)
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.25) {
            self.dismiss(animated: true)
        }
    }

    @objc private func close() {
        finish(with: "{\"courses\":[],\"dorm\":[]}")
    }

    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url {
            webView.load(URLRequest(url: url))
        }
        return nil
    }

    func webView(_ webView: WKWebView, didFailProvisionalNavigation navigation: WKNavigation!, withError error: Error) {
        Logger.shared.w("portal provisional fail \(error.localizedDescription)")
    }
}
