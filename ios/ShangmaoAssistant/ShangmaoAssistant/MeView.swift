import SwiftUI
import UIKit

struct MeView: View {
    @EnvironmentObject var model: AppModel
    @State private var showLogin = false
    @State private var user = ""
    @State private var pass = ""
    @State private var tip = ""

    var body: some View {
        NavigationView {
            Form {
                Section("教务账号") {
                    TextField("学号 / 工号", text: $user)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("密码", text: $pass)
                    Button("登录并同步课表") {
                        let u = user.trimmingCharacters(in: .whitespaces)
                        if u.isEmpty || pass.isEmpty { return }
                        model.creds.save(realm: .portal, user: u, pass: pass)
                        showLogin = true
                    }
                }

                Section("课表") {
                    Stepper("当前第 \(model.week) 周",
                            value: Binding(get: { model.week }, set: { model.setWeek($0) }),
                            in: 1...30)
                    Button("重新同步") { showLogin = true }
                    Button("清空课表") { model.clearCourses() }
                }

                Section("数据") {
                    Button("导出课表（复制到剪贴板）") {
                        UIPasteboard.general.string = model.exportJSON()
                        tip = "已复制到剪贴板"
                    }
                    Button("导入课表（从剪贴板）") {
                        let text = UIPasteboard.general.string ?? ""
                        tip = model.importJSON(text) ? "已导入课表" : "剪贴板里没有可用的课表 JSON"
                    }
                    Button("提醒设置（系统通知）") {
                        if let url = URL(string: UIApplication.openSettingsURLString) {
                            UIApplication.shared.open(url)
                        }
                    }
                    if !tip.isEmpty {
                        Text(tip).font(.caption).foregroundStyle(.secondary)
                    }
                }

                Section("关于") {
                    Text("学期：2026-2027 学年 第 1 学期").font(.caption).foregroundStyle(.secondary)
                    Text("开学：2026-09-07 · 共 18 周").font(.caption).foregroundStyle(.secondary)
                    HStack {
                        Text("版本")
                        Spacer()
                        Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                            .foregroundStyle(.secondary)
                    }
                    Link("开源地址：github.com/xinxinyy735/shangmao",
                         destination: URL(string: "https://github.com/xinxinyy735/shangmao")!)
                }
            }
            .navigationTitle("我的")
            .onAppear {
                user = model.creds.user(realm: .portal)
                pass = model.creds.pass(realm: .portal)
            }
            .sheet(isPresented: $showLogin) {
                LoginScreen().environmentObject(model)
            }
        }
    }
}
