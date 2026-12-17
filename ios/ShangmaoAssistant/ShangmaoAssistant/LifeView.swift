import SwiftUI
import UIKit

struct LifeView: View {
    @State private var webTitle = ""
    @State private var webURL = ""
    @State private var showWeb = false

    private let portal = "https://portal.casb.jsbc.edu.cn:5443/"

    var body: some View {
        NavigationView {
            List {
                Section("宿舍") {
                    Button("宿舍卫生") { open("宿舍卫生", portal) }
                }
                Section("洗衣（胖乖）") {
                    Text("扫码洗衣下一版接入").font(.caption).foregroundStyle(.secondary)
                }
                Section("校园生活") {
                    Button("一卡通") {
                        open("一卡通", "http://onecard.jsbc.edu.cn:28992/berserker-auth/cas/login/wisedu")
                    }
                    Button("图书馆") {
                        open("图书馆", "https://ehall.jsbc.edu.cn/qljfwapp/sys/lwPsTsgApp/*default/index.do#/wgh")
                    }
                }
                Section("快递") {
                    Button("菜鸟取件") { openApp("cainiao://", fallback: "https://m.cainiao.com") }
                    Button("淘宝取件") { openApp("taobao://", fallback: "https://m.taobao.com") }
                    Button("拼多多取件") { openApp("pinduoduo://", fallback: "https://mobile.yangkeduo.com") }
                }
            }
            .navigationTitle("生活")
            .sheet(isPresented: $showWeb) {
                WebSheet(title: webTitle, urlString: webURL)
            }
        }
    }

    private func open(_ title: String, _ url: String) {
        webTitle = title
        webURL = url
        showWeb = true
    }

    private func openApp(_ scheme: String, fallback: String) {
        if let u = URL(string: scheme), UIApplication.shared.canOpenURL(u) {
            UIApplication.shared.open(u)
        } else if let u = URL(string: fallback) {
            UIApplication.shared.open(u)
        }
    }
}
