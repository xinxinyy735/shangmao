import SwiftUI
import ShangmaoCore

struct ScheduleView: View {
    @EnvironmentObject var model: AppModel

    private let days = ["一", "二", "三", "四", "五", "六", "日"]
    private let rowH: CGFloat = 54
    private let rows = 12

    var body: some View {
        NavigationView {
            VStack(spacing: 6) {
                HStack {
                    Button { model.setWeek(model.week - 1) } label: { Image(systemName: "chevron.left") }
                    Text("第 \(model.week) 周").font(.headline)
                    Button { model.setWeek(model.week + 1) } label: { Image(systemName: "chevron.right") }
                    Spacer()
                    Button("本周") { model.setWeek(AppModel.semesterWeek()) }
                }
                .padding(.horizontal)

                HStack(spacing: 0) {
                    Text("").frame(width: 22)
                    ForEach(days, id: \.self) { d in
                        Text("周" + d).font(.caption2).foregroundStyle(.secondary)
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
