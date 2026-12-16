import SwiftUI

struct MeView: View {
    @EnvironmentObject var model: AppModel
    @State private var showLogin = false
    @State private var user = ""
    @State private var pass = ""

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
                }

                Section("关于") {
                    HStack {
                        Text("版本")
                        Spacer()
                        Text(Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "")
                            .foregroundStyle(.secondary)
                    }
                    Link("开源地址：github.com/xinxinyy735/shangmao", destination: URL(string: "https://github.com/xinxinyy735/shangmao")!)
                }
            }
            .navigationTitle("我的")
            .onAppear {
                user = model.creds.user(realm: .portal)
                pass = model.creds.pass(realm: .portal)
            }
            .sheet(isPresented: $showLogin) {
                LoginScreen()
                    .environmentObject(model)
            }
        }
    }
}
