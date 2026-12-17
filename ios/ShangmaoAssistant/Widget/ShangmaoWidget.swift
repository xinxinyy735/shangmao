import WidgetKit
import SwiftUI

struct SMEntry: TimelineEntry {
    let date: Date
    let week: Int
    let weekday: String
}

struct SMProvider: TimelineProvider {
    func placeholder(in context: Context) -> SMEntry { make(Date()) }
    func getSnapshot(in context: Context, completion: @escaping (SMEntry) -> Void) { completion(make(Date())) }
    func getTimeline(in context: Context, completion: @escaping (Timeline<SMEntry>) -> Void) {
        let now = Date()
        let next = Calendar.current.date(byAdding: .minute, value: 60, to: now) ?? now
        completion(Timeline(entries: [make(now)], policy: .after(next)))
    }
    private func make(_ now: Date) -> SMEntry {
        var dc = DateComponents()
        dc.year = 2026; dc.month = 9; dc.day = 7
        let cal = Calendar.current
        let start = cal.date(from: dc) ?? now
        let days = cal.dateComponents([.day], from: cal.startOfDay(for: start), to: cal.startOfDay(for: now)).day ?? 0
        let week = max(1, min(18, days / 7 + 1))
        let names = ["周日", "周一", "周二", "周三", "周四", "周五", "周六"]
        let wd = cal.component(.weekday, from: now)
        return SMEntry(date: now, week: week, weekday: names[max(0, min(6, wd - 1))])
    }
}

struct SMWidgetView: View {
    var entry: SMEntry

    private var inner: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("商贸助手").font(.headline).foregroundColor(.blue)
            Text("第 \(entry.week) 周 · \(entry.weekday)").font(.subheadline)
            Text("打开 App 查看今日课表").font(.caption).foregroundColor(.secondary)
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
        .description("显示当前周次与星期")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
