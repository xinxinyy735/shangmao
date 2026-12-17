import SwiftUI

struct StudyView: View {
    @State private var user = CxClient.shared.user
    @State private var pass = CxClient.shared.pass
    @State private var status = ""
    @State private var courses: [CxCourse] = []
    @State private var busy = false
    @State private var showWeb = false

    var body: some View {
        NavigationView {
            List {
                Section("学习通") {
                    Button("打开学习通网页") { showWeb = true }
                    TextField("手机号 / 账号", text: $user)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("密码", text: $pass)
                    HStack {
                        Button("登录") { Task { await doLogin() } }.disabled(busy)
                        Spacer()
                        Button("刷新课程") { Task { await refresh() } }.disabled(busy)
                    }
                    if !status.isEmpty {
                        Text(status).font(.caption).foregroundStyle(.secondary)
                    }
                }

                if !courses.isEmpty {
                    Section("我的课程（\(courses.count)）") {
                        ForEach(courses) { c in
                            VStack(alignment: .leading, spacing: 2) {
                                Text(c.name).font(.headline)
                                if !c.teacher.isEmpty {
                                    Text(c.teacher).font(.caption).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("学习")
            .sheet(isPresented: $showWeb) {
                WebSheet(title: "学习通", urlString: "https://v8.chaoxing.com/")
            }
        }
    }

    private func doLogin() async {
        let u = user.trimmingCharacters(in: .whitespaces)
        if u.isEmpty || pass.isEmpty { status = "先填账号和密码"; return }
        busy = true
        status = "登录中…"
        let r = await CxClient.shared.login(account: u, password: pass)
        if r.ok {
            let list = await CxClient.shared.courses()
            courses = list
            status = "登录成功" + (list.isEmpty ? "" : " · 课程 \(list.count) 门")
        } else {
            status = r.msg
        }
        busy = false
    }

    private func refresh() async {
        busy = true
        status = "刷新中…"
        let list = await CxClient.shared.courses()
        courses = list
        status = "已刷新：课程 \(list.count) 门"
        busy = false
    }
}
