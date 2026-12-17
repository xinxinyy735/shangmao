//
//  App.swift
//  商贸助手 · iOS
//
//  入口：SwiftUI + 一个全屏 WKWebView 壳，界面全部复用 tgu-h5 的 index.html。
//  与安卓版是两套独立工程（本目录不引用 android/ 下任何文件）。
//
import SwiftUI

@main
struct ShangmaoAssistantApp: App {
    @StateObject private var model = AppModel()

    var body: some Scene {
        WindowGroup {
            WebShell(model: model)
                .ignoresSafeArea(.container, edges: [])
                .preferredColorScheme(nil)
                .onAppear { model.bootstrap() }
        }
    }
}

/// 全局状态：本地存储、凭据、通知、报告
final class AppModel: ObservableObject {
    @Published var syncPayload: String = ""

    let creds = Creds()
    let notifier = Notifier()
    let reporter = Reporter()

    private(set) var nickname: String = UserDefaults.standard.string(forKey: "nick_name") ?? ""
    private(set) var welcomeDone: Bool = UserDefaults.standard.bool(forKey: "welcome_done")

    func bootstrap() {
        notifier.requestAuthorization()
        // 首次启动先补一个默认昵称，欢迎页逻辑在 H5 里（也可以后续加原生欢迎页）
        if nickname.isEmpty {
            nickname = "同学"
            UserDefaults.standard.set(nickname, forKey: "nick_name")
        }
    }

    func setNickname(_ n: String) {
        nickname = n
        UserDefaults.standard.set(n, forKey: "nick_name")
        UserDefaults.standard.set(true, forKey: "welcome_done")
    }

    var appVersion: String {
        let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String
        return v ?? "1.0.0"
    }
}
