import WidgetKit
import SwiftUI

struct SMEntry: TimelineEntry {
    let date: Date
    let week: Int
    let weekday: String
    let title: String
    let sub: String
}

struct SMProvider: TimelineProvider {
    func placeholder(in context: Context) -> SMEntry { make(Date()) }
    func getSnapshot(in context: Context, completion: @escaping (SMEntry) -> Void) { completion(make(Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SMEntry>) -> Void) {
        let now = Date()
        let next = Calendar.current.date(byAdding: .minute, value: 15, to: now) ?? now
        completion(Timeline(entries: [make(now)], policy: .after(next)))
    }
    private func make(_ now: Date) -> SMEntry {
        let cal = Calendar.current
        var dc = DateComponents()
        dc.year = 2026; dc.month = 9; dc.day = 7
        let start = cal.date(from: dc) ?? now
        let days = cal.dateComponents([.day], from: cal.startOfDay(for: start), to: cal.startOfDay(for: now)).day ?? 0
        let week = max(1, min(18, days / 7 + 1))
        let names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        let wd = cal.component(.weekday, from: now)
        var title = "第 \(week) 周 · \(names[max(0, min(6, wd - 1))])"
        var sub = "打开 App 查看今日课表"
        if let suite = UserDefaults(suiteName: "group.cn.tgu.shangmao"),
           let raw = suite.string(forKey: "widget_payload"),
           let data = raw.data(using: .utf8),
           let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            let t = (obj["title"] as? String) ?? ""
            let state = (obj["state"] as? String) ?? ""
            let room = (obj["room"] as? String) ?? ""
            let time = (obj["time"] as? String) ?? ""
            let left = (obj["left"] as? String) ?? ""
            if !t.isEmpty {
                title = t
                var parts: [String] = []
                if state == "live" { parts.append("上课中") }
                if !room.isEmpty { parts.append(room) }
                if !time.isEmpty { parts.append(time) }
                if !left.isEmpty { parts.append(left) }
                sub = parts.joined(separator: " · ")
            }
        }
        return SMEntry(date: now, week: week, weekday: names[max(0, min(6, wd - 1))], title: title, sub: sub)
    }
}

struct SMWidgetView: View {
    var entry: SMEntry

    private var inner: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("商贸助手").font(.headline).foregroundColor(.blue)
            Text(entry.title).font(.headline).lineLimit(2)
            Text(entry.sub).font(.caption).foregroundColor(.secondary).lineLimit(3)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .padding()
    }

    @ViewBuilder
    var body: some View {
        if #available(iOSApplicationExtension 17.0, *) {
            inner.containerBackground(for: .widget) { Color(UIColor.systemBackground) }
        } else {
            inner.background(Color(UIColor.systemBackground))
        }
    }
}

@main
struct ShangmaoWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "ShangmaoWidget", provider: SMProvider()) { entry in
            SMWidgetView(entry: entry)
        }
        .configurationDisplayName("商贸助手")
        .description("当前课表与下一节课")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
