import SwiftUI
import ShangmaoCore

struct ScheduleView: View {
    @EnvironmentObject var model: AppModel

    private let days = ["一", "二", "三", "四", "五", "六", "日"]
    private let rowH: CGFloat = 52
    private let rows = 13

    private var todayCourses: [Course] {
        let d = AppModel.todayWeekday()
        return model.courses.filter { $0.day == d && $0.active(in: model.week) }
    }

    var body: some View {
        NavigationView {
            VStack(spacing: 4) {
                // 周切换
                HStack {
                    Button { model.setWeek(model.week - 1) } label: { Image(systemName: "chevron.left") }
                    Text("第 \(model.week) 周").font(.headline)
                    Button { model.setWeek(model.week + 1) } label: { Image(systemName: "chevron.right") }
                    Spacer()
                    Button("本周") { model.setWeek(AppModel.semesterWeek()) }
                }
                .padding(.horizontal)

                // 正在上课 / 下一节
                statusBanner

                // 星期与日期
                HStack(spacing: 0) {
                    Text("").frame(width: 22)
                    ForEach(1...7, id: \.self) { d in
                        let isToday = d == AppModel.todayWeekday()
                        VStack(spacing: 1) {
                            Text(isToday ? "今" : days[d - 1])
                                .font(.caption2)
                                .foregroundStyle(isToday ? Color.accentColor : .secondary)
                            Text("\(Calendar.current.component(.day, from: AppModel.date(week: model.week, day: d)))")
                                .font(.caption2)
                                .foregroundStyle(isToday ? Color.accentColor : .secondary)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
                .padding(.horizontal, 8)

                if model.courses.isEmpty {
                    Spacer()
                    Text("还没有课表\n去「我的」→「登录并同步课表」")
                        .multilineTextAlignment(.center)
                        .foregroundStyle(.secondary)
                    Spacer()
                } else {
                    ScrollView {
                        GeometryReader { geo in
                            let colW = (geo.size.width - 22) / 7
                            ZStack(alignment: .topLeading) {
                                ForEach(0..<rows, id: \.self) { r in
                                    Text("\(r + 1)").font(.caption2).foregroundStyle(.secondary)
                                        .frame(width: 22, height: rowH, alignment: .center)
                                        .offset(y: CGFloat(r) * rowH)
                                }
                                ForEach(model.courses.filter { $0.active(in: model.week) }) { c in
                                    CourseTile(course: c)
                                        .frame(width: colW - 3,
                                               height: CGFloat(max(1, min(c.end, rows) - c.start + 1)) * rowH - 3)
                                        .offset(x: 22 + CGFloat(max(0, c.day - 1)) * colW + 1.5,
                                                y: CGFloat(max(0, c.start - 1)) * rowH + 1.5)
                                }
                            }
                            .frame(height: rowH * CGFloat(rows), alignment: .topLeading)
                        }
                        .frame(height: rowH * CGFloat(rows))
                        .padding(.horizontal, 8)
                    }
                }
            }
            .navigationTitle("课程表")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    @ViewBuilder
    private var statusBanner: some View {
        let info = SchoolPeriods.currentAndNext(todayCourses)
        if let live = info.live {
            HStack {
                Text("正在上课").font(.caption).bold()
                Text(live.name).font(.caption).lineLimit(1)
                Spacer()
                Text(SchoolPeriods.timeRange(live)).font(.caption2).foregroundStyle(.secondary)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(Color.accentColor.opacity(0.12))
            .cornerRadius(8)
            .padding(.horizontal, 8)
        } else if let next = info.next {
            HStack {
                Text("下一节").font(.caption).bold()
                Text(next.name).font(.caption).lineLimit(1)
                Spacer()
                Text(SchoolPeriods.timeRange(next)).font(.caption2).foregroundStyle(.secondary)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(Color.gray.opacity(0.12))
            .cornerRadius(8)
            .padding(.horizontal, 8)
        }
    }
}

struct CourseTile: View {
    let course: Course

    var body: some View {
        VStack(alignment: .leading, spacing: 1) {
            Text(course.name).font(.caption2).fontWeight(.semibold).lineLimit(2)
            if !course.room.isEmpty {
                Text(course.room).font(.system(size: 9)).lineLimit(1)
            }
        }
        .padding(3)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .background(Color.accentColor.opacity(0.15))
        .cornerRadius(6)
    }
}
