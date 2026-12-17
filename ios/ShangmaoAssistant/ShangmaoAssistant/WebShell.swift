//
//  WebShell.swift
//  商贸助手 · iOS
//
//  全屏 WKWebView 加载 Resources/index.html（就是 tgu-h5 的构建产物），
//  并处理 TguNative 里那几个需要原生的能力：打开门户、通知、复制、外部链接、报告、换 logo。
//
import SwiftUI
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
        cfg.userContentController = ucc

        web = WKWebView(frame: view.bounds, configuration: cfg)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.navigationDelegate = self
        web.uiDelegate = self
        web.scrollView.contentInsetAdjustmentBehavior = .never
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

    // MARK: - 注入缓存

    private func injectCache() {
        let logo = customLogoDataURL() ?? ""
        let js = BridgeJS.cacheJS(
            credUser: model.creds.user(realm: .portal),
            storageInfo: "1|Documents",
            backgroundAllowed: true,      // iOS 没这个概念，直接给 true
            logoData: logo,
            version: model.appVersion,
            nickname: UserDefaults.standard.string(forKey: "nick_name") ?? ""
        )
        web.evaluateJavaScript(js, completionHandler: nil)
    }

    private func customLogoDataURL() -> String? {
        guard let path = UserDefaults.standard.string(forKey: logoKey),
              let img = UIImage(contentsOfFile: path),
              let data = img.pngData() else { return nil }
        return "data:image/png;base64," + data.base64EncodedString()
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
                UIApplication.shared.open(url)
            }
        case "openBackground":
            toast("iOS 不需要后台常驻权限")
        case "requestStorage":
            toast("日志/报告写在 App 的 Documents 里，可在「文件」App 中查看")
        case "openWelcome":
            UserDefaults.standard.set(false, forKey: "welcome_done")
            toast("欢迎页文案由 H5 控制")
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
        if model.creds.has(.portal) {
            presentPortal(mode: mode, prefill: prefill)
            return
        }
        // 第一次同步：收一次学工号 + 密码，存 Keychain（与安卓 LoginActivity 对齐）
        let alert = UIAlertController(title: "登录教务", message: "首次同步需要填写学工号和密码，只保存在本机。", preferredStyle: .alert)
        alert.addTextField { tf in
            tf.placeholder = "学号 / 工号"
            tf.autocapitalizationType = .none
            tf.autocorrectionType = .no
        }
        alert.addTextField { tf in
            tf.placeholder = "密码"
            tf.isSecureTextEntry = true
        }
        alert.addAction(UIAlertAction(title: "取消", style: .cancel))
        alert.addAction(UIAlertAction(title: "登录", style: .default) { [weak self, weak alert] _ in
            guard let self = self, let tfs = alert?.textFields, tfs.count >= 2 else { return }
            let u = (tfs[0].text ?? "").trimmingCharacters(in: .whitespaces)
            let p = tfs[1].text ?? ""
            if u.isEmpty || p.isEmpty { return }
            self.model.creds.save(realm: .portal, user: u, pass: p)
            self.injectCache()
            self.presentPortal(mode: mode, prefill: prefill)
        })
        present(alert, animated: true)
    }

    private func presentPortal(mode: String, prefill: String) {
        let vc = PortalViewController()
        vc.mode = mode
        vc.prefill = prefill
        vc.creds = model.creds
        let syncMode = mode == "admin" ? "admin" : "student"
        vc.onResult = { [weak self] json in
            guard let self = self else { return }
            self.injectCache()
            self.web.evaluateJavaScript("window.TguSync && window.TguSync(\(BridgeJS.jsString(json)), \(BridgeJS.jsString(syncMode)))",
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
