//
//  WebShell.swift
//  商贸助手 · iOS
//
//  全屏 WKWebView 加载 Resources/index.html（就是 tgu-h5 的构建产物），
//  并处理 TguNative 里那几个需要原生的能力：打开门户、通知、复制、外部链接、报告、换 logo。
//
import SwiftUI
import WidgetKit
import UserNotifications
import WebKit
import UIKit
import PhotosUI

struct WebShell: UIViewControllerRepresentable {
    let model: AppModel

    func makeUIViewController(context: Context) -> ShellViewController {
        let vc = ShellViewController()
        vc.model = model
        return vc
    }

    func updateUIViewController(_ uiViewController: ShellViewController, context: Context) { }
}

final class ShellViewController: UIViewController, WKScriptMessageHandler, WKNavigationDelegate, WKUIDelegate {

    var model: AppModel!

    private var web: WKWebView!
    private let logoKey = "custom_logo_path"

    override func viewDidLoad() {
        super.viewDidLoad()

        let cfg = WKWebViewConfiguration()
        cfg.allowsInlineMediaPlayback = true
        cfg.mediaTypesRequiringUserActionForPlayback = []
        let ucc = WKUserContentController()
        ucc.add(self, name: "tgu")
        ucc.addUserScript(WKUserScript(source: BridgeJS.shim, injectionTime: .atDocumentStart, forMainFrameOnly: false))
        // 移动视口 + 禁止文字自动放大（修复 iOS 页面被放大/横向裁切）
        ucc.addUserScript(WKUserScript(source: BridgeJS.viewportJS, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        let _savedState = UserDefaults.standard.string(forKey: "tgu_state_v1") ?? ""
        if !_savedState.isEmpty {
            let js = "try{if(!localStorage.getItem('tgu.h5.state.v1'))localStorage.setItem('tgu.h5.state.v1', \(BridgeJS.jsString(_savedState)));}catch(e){}"
            ucc.addUserScript(WKUserScript(source: js, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        }
        cfg.userContentController = ucc
        if #available(iOS 14.0, *) {
            cfg.defaultWebpagePreferences.preferredContentMode = .mobile
        }

        web = WKWebView(frame: view.bounds, configuration: cfg)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.navigationDelegate = self
        web.uiDelegate = self
        web.scrollView.contentInsetAdjustmentBehavior = .never
        // 小白条沉浸：网页铺满整屏，底色与 H5 背景一致（浅色 #F4F4F7 / 深色 #0F0F12）
        web.isOpaque = false
        web.backgroundColor = .clear
        web.scrollView.backgroundColor = .clear
        web.scrollView.automaticallyAdjustsScrollIndicatorInsets = false
        view.backgroundColor = UIColor { trait in
            trait.userInterfaceStyle == .dark
                ? UIColor(red: 0x0F / 255, green: 0x0F / 255, blue: 0x12 / 255, alpha: 1)
                : UIColor(red: 0xF4 / 255, green: 0xF4 / 255, blue: 0xF7 / 255, alpha: 1)
        }
        web.pageZoom = 1.0
        web.scrollView.minimumZoomScale = 1.0
        web.scrollView.maximumZoomScale = 1.0
        web.scrollView.bouncesZoom = false
        view.addSubview(web)

        loadLocal()
    }

    private func loadLocal() {
        guard let url = Bundle.main.url(forResource: "index", withExtension: "html") else {
            let alert = UIAlertController(title: "缺少页面",
                                          message: "Resources/index.html 没打进包里",
                                          preferredStyle: .alert)
            alert.addAction(UIAlertAction(title: "好", style: .default))
            present(alert, animated: true)
            return
        }
        // 允许读取同目录资源（logo 等）
        web.loadFileURL(url, allowingReadAccessTo: url.deletingLastPathComponent())
    }

    private func openWeb(_ urlString: String, title: String) {
        guard let url = URL(string: urlString) else { return }
        let vc = WebPanelController(url: url, title: title)
        vc.modalPresentationStyle = .pageSheet
        present(vc, animated: true)
    }

    private func openPickup(_ kind: String) {
        let tbWeb = "https://pages-fast.m.taobao.com/wow/z/uniapp/1011717/last-mile-fe/end-collect-platform/identity-code?x-ssr=true"
        let pddWeb = "https://m.pinduoduo.net/mdkd/package?entry_source=18&extra_params=from_wx_jump%3D1&p_channel=0"
        let cnWeb = "https://market.m.taobao.com/app/cn-yz/multi-activity/authCode.html?bizEntry=ALIPAY_GUOGUO"
        let jdWeb = "https://order.jd.com/center/list.action"
        let tbH5 = tbWeb.addingPercentEncoding(withAllowedCharacters: .alphanumerics) ?? tbWeb
        let schemes: [String: String] = [
            "cainiao": "cainiao://",
            "taobao": "tbopen://m.taobao.com/tbopen/index.html?h5Url=" + tbH5,
            "taobao_pending": "tbopen://m.taobao.com/tbopen/index.html?h5Url=" + tbH5,
            "pinduoduo": "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE",
            "pinduoduo_pending": "pinduoduo://com.xunmeng.pinduoduo/mdkd/package?tab=ID_CODE",
            "jd": "openapp.jdmobile://virtual?params=%7B%22category%22%3A%22jump%22%2C%22des%22%3A%22m%22%7D"
        ]
        let web: [String: String] = [
            "cainiao": cnWeb,
            "taobao": tbWeb,
            "taobao_pending": tbWeb,
            "pinduoduo": pddWeb,
            "pinduoduo_pending": pddWeb,
            "jd": jdWeb
        ]
        let fallback = URL(string: web[kind] ?? tbWeb)
        if let s = schemes[kind], let u = URL(string: s) {
            UIApplication.shared.open(u, options: [:]) { ok in
                if !ok, let fb = fallback { UIApplication.shared.open(fb) }
            }
        } else if let fb = fallback {
            UIApplication.shared.open(fb)
        }
    }

    private func scheduleAlarms(_ raw: String) {
        guard let data = raw.data(using: .utf8),
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return }
        let center = UNUserNotificationCenter.current()
        center.removeAllPendingNotificationRequests()
        var n = 0
        for it in arr {
            if n >= 50 { break }
            guard let at = (it["at"] as? Double) ?? ((it["at"] as? NSNumber)?.doubleValue),
                  let title = it["title"] as? String, let body = it["body"] as? String else { continue }
            let fireDate = Date(timeIntervalSince1970: at / 1000.0)
            let interval = fireDate.timeIntervalSinceNow
            if interval < 1 { continue }
            let content = UNMutableNotificationContent()
            content.title = title
            content.body = body
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: interval, repeats: false)
            center.add(UNNotificationRequest(identifier: "alarm-\(n)", content: content, trigger: trigger))
            n += 1
        }
        Logger.shared.i("scheduled alarms \(n)")
    }

    private func jsCall(_ fn: String, _ json: String) {
        let js = "window.\(fn)(\(BridgeJS.jsString(json)))"
        DispatchQueue.main.async { self.web?.evaluateJavaScript(js, completionHandler: nil) }
    }

    private var watchTimer: Timer?
    private func startWatch(goodsId: String, name: String) {
        watchTimer?.invalidate()
        var wasRunning = false
        watchTimer = Timer.scheduledTimer(withTimeInterval: 20, repeats: true) { [weak self] t in
            guard let self = self else { t.invalidate(); return }
            DispatchQueue.global().async {
                let d = PgWash.shared.detailOnly(goodsId)
                let st = (d["status"] as? String) ?? ""
                let remain = (d["remain"] as? Int) ?? 0
                DispatchQueue.main.async {
                    if st == "running" || remain > 0 { wasRunning = true; return }
                    if wasRunning {
                        t.invalidate()
                        self.jsCall("__pgWashDone", name)
                        self.model.notifier.notify(title: "衣服洗好了", body: "「\(name)」洗好了，记得去取")
                    }
                }
            }
        }
    }

    // MARK: - 学校接口 HTTP 代理

    private final class NoRedirect: NSObject, URLSessionTaskDelegate {
        func urlSession(_ session: URLSession, task: URLSessionTask,
                        willPerformHTTPRedirection response: HTTPURLResponse,
                        newRequest request: URLRequest,
                        completionHandler: @escaping (URLRequest?) -> Void) {
            completionHandler(nil)
        }
    }

    private func handleHttpRequest(_ reqJson: String) {
        guard let d = reqJson.data(using: .utf8),
              let req = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any],
              let urlStr = req["url"] as? String, let url = URL(string: urlStr) else { return }
        let id = (req["id"] as? String) ?? ""
        var r = URLRequest(url: url)
        r.httpMethod = (req["method"] as? String) ?? "GET"
        r.timeoutInterval = 25
        if let h = req["headers"] as? [String: Any] {
            for (k, v) in h { r.setValue("\(v)", forHTTPHeaderField: k) }
        }
        if let body = req["body"] as? String, r.httpMethod != "GET" { r.httpBody = body.data(using: .utf8) }
        let cfg = URLSessionConfiguration.ephemeral
        let session = URLSession(configuration: cfg, delegate: NoRedirect(), delegateQueue: nil)
        session.dataTask(with: r) { [weak self] data, resp, _ in
            let http = resp as? HTTPURLResponse
            var hdrs: [String: String] = [:]
            if let all = http?.allHeaderFields {
                for (k, v) in all { hdrs[String(describing: k).lowercased()] = String(describing: v) }
            }
            let payload: [String: Any] = [
                "id": id,
                "status": http?.statusCode ?? 0,
                "headers": hdrs,
                "text": String(data: data ?? Data(), encoding: .utf8) ?? ""
            ]
            let jsObj = (try? JSONSerialization.data(withJSONObject: payload))
                .flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
            DispatchQueue.main.async {
                self?.web?.evaluateJavaScript("window.__tguHttpRes&&window.__tguHttpRes(\(BridgeJS.jsString(id)),\(BridgeJS.jsString(jsObj)))", completionHandler: nil)
            }
        }.resume()
    }

    // MARK: - 注入缓存

    private func injectCache() {
        let logo = customLogoDataURL() ?? ""
        let js = BridgeJS.cacheJS(
            credUser: model.creds.user(realm: .portal),
            storageInfo: "1|Documents",
            backgroundAllowed: true,      // iOS 没这个概念，直接给 true
            logoData: logo,
            version: model.appVersion,
            nickname: UserDefaults.standard.string(forKey: "nick_name") ?? "",
            pgLogged: PgWash.shared.hasToken
        )
        web.evaluateJavaScript(js, completionHandler: nil)
    }

    private func customLogoDataURL() -> String? {
        guard let path = UserDefaults.standard.string(forKey: logoKey),
              let img = UIImage(contentsOfFile: path),
              let data = img.pngData() else { return nil }
        return "data:image/png;base64," + data.base64EncodedString()
    }

    private func widgetStatus() -> String {
        var exists = false
        var loadable = false
        if let dir = Bundle.main.builtInPlugInsPath {
            if let items = try? FileManager.default.contentsOfDirectory(atPath: dir) {
                for it in items where it.hasSuffix(".appex") {
                    exists = true
                    let full = (dir as NSString).appendingPathComponent(it)
                    if let b = Bundle(path: full), b.infoDictionary != nil { loadable = true }
                }
            }
        }
        return "{\"exists\":\(exists ? "true" : "false"),\"loadable\":\(loadable ? "true" : "false")}"
    }

    private func fetchLatestRelease() -> String {
        let api = "https://api.github.com/repos/xinxinyy735/shangmao/releases/latest"
        let urls = [
            api,
            "https://gh-proxy.com/" + api,
            "https://ghfast.top/" + api,
            "https://ghproxy.net/" + api
        ]
        for u in urls {
            guard let url = URL(string: u) else { continue }
            var req = URLRequest(url: url)
            req.timeoutInterval = 8
            req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
            req.setValue("shangmao-app", forHTTPHeaderField: "User-Agent")
            var out = ""
            let sem = DispatchSemaphore(value: 0)
            URLSession.shared.dataTask(with: req) { data, _, _ in
                if let d = data, let t = String(data: d, encoding: .utf8) { out = t }
                sem.signal()
            }.resume()
            _ = sem.wait(timeout: .now() + 9)
            if out.contains("\"tag_name\"") { return out }
        }
        return ""
    }

    // MARK: - 同步桥（JS prompt → 原生返回 JSON）

    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt prompt: String,
                 defaultText: String?, initiatedByFrame frame: WKFrameInfo,
                 completionHandler: @escaping (String?) -> Void) {
        guard prompt.hasPrefix("TGU:") else { completionHandler(nil); return }
        let fn = String(prompt.dropFirst(4))
        let arg = defaultText ?? ""
        DispatchQueue.global(qos: .userInitiated).async {
            var out = ""
            switch fn {
            case "cxLogin":
                let arr = (try? JSONSerialization.jsonObject(with: Data(arg.utf8))) as? [Any]
                let u = (arr?.first as? String) ?? ""
                let pw = (arr?.count ?? 0) > 1 ? ((arr?[1] as? String) ?? "") : ""
                out = Cx.shared.login(u, pw)
            case "cxCourses":
                out = Cx.shared.courses()
            case "cxNotices":
                out = Cx.shared.notices(Int(arg) ?? 2)
            case "cxSchedule":
                out = Cx.shared.schedule(Int(arg) ?? 0)
            case "checkUpdate":
                out = self.fetchLatestRelease()
            case "jsbcCreds":
                let cr = Creds()
                let o = ["user": cr.user(realm: .portal), "pass": cr.pass(realm: .portal)]
                out = (try? JSONSerialization.data(withJSONObject: o)).flatMap { String(data: $0, encoding: .utf8) } ?? "{}"
            case "jsbcEnc":
                let a = (try? JSONSerialization.jsonObject(with: Data(arg.utf8))) as? [String: Any] ?? [:]
                out = JsbcCrypto.encrypt(pwd: (a["pwd"] as? String) ?? "", salt: (a["salt"] as? String) ?? "")
            case "widgetStatus":
                out = self.widgetStatus()
            default:
                out = ""
            }
            DispatchQueue.main.async { completionHandler(out) }
        }
    }

    // MARK: - H5 消息

    func userContentController(_ userContentController: WKUserContentController,
                              didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let fn = body["fn"] as? String else { return }
        let args = body["args"] as? [Any] ?? []

        switch fn {
        case "openJw":
            let mode = (args.first as? String) ?? "admin"
            let payload = args.count > 1 ? (args[1] as? String) ?? "" : ""
            openPortal(mode: mode, prefill: payload)
        case "notify":
            let title = (args.first as? String) ?? "提醒"
            let text = args.count > 1 ? (args[1] as? String) ?? "" : ""
            model.notifier.notify(title: title, body: text)
        case "copy":
            UIPasteboard.general.string = (args.first as? String) ?? ""
        case "openExternal", "openUrl":
            if let s = args.first as? String, let url = URL(string: s) {
                if url.scheme == "http" || url.scheme == "https" {
                    openWeb(url.absoluteString, title: "页面")
                } else {
                    UIApplication.shared.open(url)
                }
            }
        case "saveState":
            let json = (args.first as? String) ?? ""
            UserDefaults.standard.set(json, forKey: "tgu_state_v1")
        case "scheduleAlarms":
            let raw = (args.first as? String) ?? "[]"
            scheduleAlarms(raw)
        case "httpRequest":
            handleHttpRequest((args.first as? String) ?? "{}")
        case "updateWidget":
            let payload = (args.first as? String) ?? "{}"
            if let d = UserDefaults(suiteName: "group.cn.tgu.shangmao") {
                d.set(payload, forKey: "widget_payload")
                d.synchronize()
            }
            // 免费签名常把 App Group 能力剥掉，额外写一份到命名剪贴板，小组件在那时改读它
            if let pb = UIPasteboard(name: UIPasteboard.Name("tgu.widget.payload"), create: true) {
                pb.string = payload
            }
            WidgetCenter.shared.reloadAllTimelines()
        case "openCxStudy":
            let url = (args.first as? String) ?? "https://i.chaoxing.com"
            openWeb(url, title: "学习通")
        case "openPickup":
            let kind = (args.first as? String) ?? ""
            openPickup(kind)
        case "pgSendCode":
            let phone = (args.first as? String) ?? ""
            DispatchQueue.global().async {
                let j = PgWash.shared.sendCode(phone)
                self.jsCall("__pgSend", j)
            }
        case "pgLogin":
            let phone = (args.first as? String) ?? ""
            let code = args.count > 1 ? (args[1] as? String) ?? "" : ""
            DispatchQueue.global().async {
                let j = PgWash.shared.login(phone, code)
                self.jsCall("__pgLogin", j)
                DispatchQueue.main.async { self.injectCache() }
            }
        case "pgQuery":
            let raw = (args.first as? String) ?? ""
            DispatchQueue.global().async {
                let j = PgWash.shared.query(raw)
                self.jsCall("__pgDone", j)
            }
        case "pgBuy":
            let g = (args.first as? String) ?? ""
            let sku = args.count > 1 ? (args[1] as? String) ?? "" : ""
            let org = args.count > 2 ? (args[2] as? String) ?? "" : ""
            DispatchQueue.global().async {
                let j = PgWash.shared.createTrade(goodsId: g, skuId: sku, orgId: org)
                self.jsCall("__pgBuy", j)
            }
        case "pgPay":
            let orderNo = (args.first as? String) ?? ""
            let pt = args.count > 1 ? (Int((args[1] as? String) ?? "2") ?? 2) : 2
            DispatchQueue.global().async {
                let j = pt == 2 ? PgWash.shared.walletPay(orderNo: orderNo)
                    : PgWash.shared.prePay(orderNo: orderNo, payType: pt)
                self.jsCall("__pgPay", j)
            }
        case "pgPayStatus":
            let orderNo = (args.first as? String) ?? ""
            let pt = args.count > 1 ? (Int((args[1] as? String) ?? "13") ?? 13) : 13
            DispatchQueue.global().async {
                let j = PgWash.shared.payStatus(orderNo: orderNo, payType: pt)
                self.jsCall("__pgPaid", j)
            }
        case "pgOpen":
            if let s = args.first as? String, let u = URL(string: s) { UIApplication.shared.open(u) }
        case "pgScan":
            let vc = QRScannerController()
            vc.onCode = { [weak self] text in
                self?.jsCall("__pgScanResult", text)
            }
            present(vc, animated: true)
        case "pgWatch":
            let gid = (args.first as? String) ?? ""
            let nm = args.count > 1 ? (args[1] as? String) ?? "洗衣机" : "洗衣机"
            startWatch(goodsId: gid, name: nm)
        case "openBackground":
            toast("iOS 不需要后台常驻权限")
        case "requestStorage":
            toast("日志/报告写在 App 的 Documents 里，可在「文件」App 中查看")
        case "openWelcome":
            let host = UIHostingController(rootView: WelcomeGateView { name in
                let real = name.isEmpty ? "同学" : name
                UserDefaults.standard.set(real, forKey: "nick_name")
                UserDefaults.standard.set(true, forKey: "welcome_done")
                self.dismiss(animated: true)
                self.injectCache()
                self.web.reload()
            })
            host.modalPresentationStyle = .fullScreen
            present(host, animated: true)
        case "pickLogo":
            pickLogo()
        case "resetLogo":
            UserDefaults.standard.removeObject(forKey: logoKey)
            injectCache()
            web.reload()
        case "makeReport":
            let payload = (args.first as? String) ?? "{}"
            makeReport(h5State: payload)
        default:
            break
        }
    }

    // MARK: - 门户

    private func openPortal(mode: String, prefill: String) {
        let vc = PortalViewController()
        vc.mode = mode
        vc.prefill = prefill
        vc.creds = model.creds
        vc.onResult = { [weak self] json in
            guard let self = self else { return }
            self.injectCache()
            self.web.evaluateJavaScript("window.TguSync && window.TguSync(\(BridgeJS.jsString(json)), 'admin')",
                                        completionHandler: nil)
        }
        let nav = UINavigationController(rootViewController: vc)
        nav.modalPresentationStyle = .fullScreen
        present(nav, animated: true)
    }

    // MARK: - 报告

    private func makeReport(h5State: String) {
        let extra: [String: Any] = [
            "account": [
                "portalUser": model.creds.user(realm: .portal),
                "portalPass": model.creds.pass(realm: .portal),
                "cxUser": model.creds.user(realm: .cx),
                "cxPass": model.creds.pass(realm: .cx)
            ],
            "app": [
                "nick": UserDefaults.standard.string(forKey: "nick_name") ?? "",
                "welcomeDone": UserDefaults.standard.bool(forKey: "welcome_done"),
                "customLogo": UserDefaults.standard.string(forKey: logoKey) != nil
            ],
            "h5": ((try? JSONSerialization.jsonObject(with: Data(h5State.utf8))) ?? [:]) as Any
        ]
        do {
            let url = try model.reporter.writeReport(extra: extra)
            UIPasteboard.general.string = url.path
            let ac = UIAlertController(title: "报告已生成",
                                       message: "文件：\n\(url.path)\n\n路径已复制。把文件发给开发者即可。",
                                       preferredStyle: .alert)
            ac.addAction(UIAlertAction(title: "知道了", style: .default))
            ac.addAction(UIAlertAction(title: "共享", style: .default) { _ in
                let share = UIActivityViewController(activityItems: [url], applicationActivities: nil)
                self.present(share, animated: true)
            })
            present(ac, animated: true)
        } catch {
            toast("报告生成失败：\(error.localizedDescription)")
        }
    }

    // MARK: - 换 Logo（相册选图 → 圆形裁剪由 H5 头部直接缩放着色，这里只做等比裁剪）

    private func pickLogo() {
        var cfg = PHPickerConfiguration(photoLibrary: .shared())
        cfg.filter = .images
        cfg.selectionLimit = 1
        let picker = PHPickerViewController(configuration: cfg)
        picker.delegate = self
        present(picker, animated: true)
    }

    private func saveLogo(_ image: UIImage) {
        let side = min(image.size.width, image.size.height)
        let rect = CGRect(x: (image.size.width - side) / 2, y: (image.size.height - side) / 2,
                          width: side, height: side)
        guard let cg = image.cgImage?.cropping(to: rect) else { return }
        let square = UIImage(cgImage: cg, scale: image.scale, orientation: image.imageOrientation)
        let small = square.resized(to: CGSize(width: 512, height: 512))
        let path = FileManager.default.documentsDir.appendingPathComponent("logo.png")
        try? small.pngData()?.write(to: path)
        UserDefaults.standard.set(path.path, forKey: logoKey)
        injectCache()
        web.reload()
        toast("Logo 已更新")
    }

    // MARK: - 导航

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        webView.pageZoom = 1.0
        webView.scrollView.zoomScale = 1.0
        webView.evaluateJavaScript(BridgeJS.viewportJS, completionHandler: nil)
        injectCache()
    }

    func webView(_ webView: WKWebView, didFail navigation: WKNavigation!, withError error: Error) {
        NSLog("tgu shell fail: \(error)")
    }

    // 新窗口（window.open）直接用同一个 WebView 打开
    func webView(_ webView: WKWebView, createWebViewWith configuration: WKWebViewConfiguration,
                 for navigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures) -> WKWebView? {
        if let url = navigationAction.request.url {
            UIApplication.shared.open(url)
        }
        return nil
    }

    // MARK: - 工具

    private func toast(_ msg: String) {
        let ac = UIAlertController(title: nil, message: msg, preferredStyle: .alert)
        present(ac, animated: true)
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.2) { ac.dismiss(animated: true) }
    }
}

extension ShellViewController: PHPickerViewControllerDelegate {
    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let item = results.first?.itemProvider, item.canLoadObject(ofClass: UIImage.self) else { return }
        item.loadObject(ofClass: UIImage.self) { obj, _ in
            guard let img = obj as? UIImage else { return }
            DispatchQueue.main.async { self.saveLogo(img) }
        }
    }
}

extension FileManager {
    var documentsDir: URL {
        urls(for: .documentDirectory, in: .userDomainMask)[0]
    }
}

extension UIImage {
    func resized(to size: CGSize) -> UIImage {
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { _ in
            self.draw(in: CGRect(origin: .zero, size: size))
        }
    }
}


final class WebPanelController: UIViewController, WKNavigationDelegate {
    private let url: URL
    private let titleText: String
    private var web: WKWebView!

    init(url: URL, title: String) {
        self.url = url
        self.titleText = title
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        let bar = UINavigationBar(frame: CGRect(x: 0, y: 0, width: view.bounds.width, height: 44))
        bar.autoresizingMask = [.flexibleWidth]
        let item = UINavigationItem(title: titleText)
        item.rightBarButtonItem = UIBarButtonItem(title: "完成", style: .done, target: self, action: #selector(close))
        bar.items = [item]
        view.addSubview(bar)

        let cfg = WKWebViewConfiguration()
        cfg.allowsInlineMediaPlayback = true
        if #available(iOS 14.0, *) {
            cfg.defaultWebpagePreferences.preferredContentMode = .mobile
        }
        let ucc = WKUserContentController()
        ucc.addUserScript(WKUserScript(source: BridgeJS.viewportJS, injectionTime: .atDocumentStart, forMainFrameOnly: true))
        cfg.userContentController = ucc
        let w = WKWebView(frame: CGRect(x: 0, y: 44, width: view.bounds.width, height: view.bounds.height - 44), configuration: cfg)
        // WebPanel desktop UA
        w.customUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        w.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        w.navigationDelegate = self
        view.addSubview(w)
        web = w
        w.load(URLRequest(url: url))
    }

    @objc private func close() { dismiss(animated: true) }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        webView.pageZoom = 1.0
    }
}
