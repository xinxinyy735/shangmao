import SwiftUI
import ShangmaoCore

struct AgendaView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        let today = AppModel.todayWeekday()
        let todayList = model.courses
            .filter { $0.day == today && $0.active(in: model.week) }
            .sorted { $0.start < $1.start }
        let weekList = model.courses
            .filter { $0.active(in: model.week) }
            .sorted { ($0.day, $0.start) < ($1.day, $1.start) }

        NavigationView {
            List {
                Section("今天 · 第 \(model.week) 周") {
                    if todayList.isEmpty {
                        Text("今天没有课").foregroundStyle(.secondary)
                    }
                    ForEach(todayList) { c in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(c.name).font(.headline)
                            Text("第 \(c.start)-\(c.end) 节 · \(c.room)")
                                .font(.caption).foregroundStyle(.secondary)
                            if !c.teacher.isEmpty {
                                Text(c.teacher).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                Section("本周全部") {
                    ForEach(weekList) { c in
                        Text("周\(c.day) 第\(c.start)-\(c.end)节  \(c.name)  \(c.room)")
                            .font(.caption)
                    }
                }
            }
            .navigationTitle("日程")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
