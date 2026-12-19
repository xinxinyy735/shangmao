import WidgetKit
import SwiftUI
import UIKit

struct SMItem: Codable, Identifiable {
    let t: String?
    let n: String?
    let r: String?
    var id: String { (t ?? "") + "|" + (n ?? "") }
}

struct SMPayload: Codable {
    let state: String?
    let title: String?
    let room: String?
    let time: String?
    let left: String?
    let count: Int?
    let week: Int?
    let day: String?
    let date: String?
    let updated: String?
    let items: [SMItem]?
    let remain: Int?
    let endAt: Double?
    let startAt: Double?
    let prog: Int?
    let hint: String?
}

struct SMEntry: TimelineEntry {
    let date: Date
    let week: Int
    let weekday: String
    let payload: SMPayload?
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
        var payload: SMPayload? = nil
        var raw: String? = nil
        if let suite = UserDefaults(suiteName: "group.cn.tgu.shangmao"),
           let s = suite.string(forKey: "widget_payload"), !s.isEmpty {
            raw = s
        }
        if raw == nil,
           let pb = UIPasteboard(name: UIPasteboard.Name("tgu.widget.payload"), create: false),
           let s = pb.string, !s.isEmpty {
            raw = s
        }
        if let r = raw, let data = r.data(using: .utf8) {
            payload = try? JSONDecoder().decode(SMPayload.self, from: data)
        }
        return SMEntry(date: now, week: payload?.week ?? week,
                       weekday: names[max(0, min(6, wd - 1))], payload: payload)
    }
}

struct SMWidgetView: View {
    var entry: SMEntry
    @Environment(\.widgetFamily) private var family

    private var p: SMPayload? { entry.payload }
    private var itemCount: Int { (p?.items ?? []).count }
    private var hasCourse: Bool { itemCount > 0 && (p?.title ?? "").isEmpty == false }
    private var state: String { p?.state ?? "none" }

    private var label: String {
        if !hasCourse { return "今天无课" }
        switch state {
        case "live": return "正在上课"
        case "soon": return "下一节课"
        default: return "已下课"
        }
    }

    private var strongColor: Color {
        if !hasCourse { return Color(red: 0x6B / 255.0, green: 0x72 / 255.0, blue: 0x80 / 255.0) }
        switch state {
        case "live": return Color(red: 0x22 / 255.0, green: 0xA0 / 255.0, blue: 0x5A / 255.0)
        case "soon": return Color(red: 0x2F / 255.0, green: 0x6B / 255.0, blue: 0xDD / 255.0)
        default: return Color(red: 0x6B / 255.0, green: 0x72 / 255.0, blue: 0x80 / 255.0)
        }
    }

    private var rightText: String {
        if !hasCourse { return "今天没课" }
        let remain = max(0, p?.remain ?? 0)
        if state == "live" { return "还剩 \(remain) 分钟" }
        if state == "soon" { return "距上课 \(remain) 分钟" }
        return "今天的课已上完"
    }

    private var inner: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text("商贸助手").font(.caption2).foregroundColor(.secondary)
                Spacer()
                Text("第 \(entry.week) 周 · \(entry.weekday)")
                    .font(.caption2).foregroundColor(.secondary)
            }
            if hasCourse, let course = p?.title, !course.isEmpty {
                HStack(spacing: 6) {
                    Text(label)
                        .font(.caption2.weight(.bold))
                        .foregroundColor(strongColor)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(strongColor.opacity(0.14))
                        .cornerRadius(6)
                    Spacer()
                    Text(rightText).font(.caption2).foregroundColor(.secondary).lineLimit(1)
                }
                Text(course).font(.headline).lineLimit(1)
                let meta = [p?.time ?? "", p?.room ?? ""].filter { !$0.isEmpty }.joined(separator: " · ")
                if !meta.isEmpty {
                    Text(meta).font(.caption).foregroundColor(.secondary).lineLimit(1)
                }
                if family != .systemSmall, let items = p?.items, !items.isEmpty {
                    Divider()
                    ForEach(Array(items.prefix(3))) { it in
                        HStack(spacing: 6) {
                            Text(it.t ?? "")
                                .font(.caption2).foregroundColor(.secondary)
                                .frame(width: 34, alignment: .leading)
                            Text(it.n ?? "").font(.caption).lineLimit(1)
                            if let r = it.r, !r.isEmpty {
                                Spacer(minLength: 2)
                                Text(r).font(.caption2).foregroundColor(.secondary).lineLimit(1)
                            }
                        }
                    }
                }
            } else {
                HStack(spacing: 6) {
                    Text("今天无课")
                        .font(.caption2.weight(.bold))
                        .foregroundColor(strongColor)
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(strongColor.opacity(0.14))
                        .cornerRadius(6)
                    Spacer()
                    Text("今天没课").font(.caption2).foregroundColor(.secondary)
                }
                Text(p?.title ?? "今天没有课").font(.headline).lineLimit(1)
                Text("打开 App 同步课表").font(.caption).foregroundColor(.secondary)
            }
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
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
