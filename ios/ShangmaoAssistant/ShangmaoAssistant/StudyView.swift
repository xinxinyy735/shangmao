import SwiftUI

struct StudyView: View {
    @State private var showWeb = false

    var body: some View {
        NavigationView {
            List {
                Section("学习通") {
                    Button("打开学习通") { showWeb = true }
                    Text("登录后可在网页里查看课程、作业与考试")
                        .font(.caption).foregroundStyle(.secondary)
                }
                Section("课程与任务") {
                    Text("原生版课程列表与自动刷课下一版接入")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("学习")
            .sheet(isPresented: $showWeb) {
                WebSheet(title: "学习通", urlString: "https://v8.chaoxing.com/")
            }
        }
    }
}
