import SwiftUI
import ShangmaoCore

@main
struct ShangmaoApp: App {
    @StateObject private var model = AppModel()

    var body: some Scene {
        WindowGroup {
            RootView().environmentObject(model)
        }
    }
}

final class AppModel: ObservableObject {
    @Published var courses: [Course] = []
    @Published var week: Int = 1

    let creds = Creds()
    private let coursesKey = "sm.courses.v2"
    private let weekKey = "sm.week.v2"

    init() {
        if let data = UserDefaults.standard.data(forKey: coursesKey),
           let list = try? JSONDecoder().decode([Course].self, from: data) {
            courses = list
        }
        let w = UserDefaults.standard.integer(forKey: weekKey)
        week = w > 0 ? w : AppModel.semesterWeek()
    }

    /// 默认以 2026-09-07（周一）为第一周，按上海时区算
    static func semesterWeek() -> Int {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
        var c = DateComponents()
        c.year = 2026
        c.month = 9
        c.day = 7
        guard let start = cal.date(from: c) else { return 1 }
        let days = cal.dateComponents([.day],
                                      from: cal.startOfDay(for: start),
                                      to: cal.startOfDay(for: Date())).day ?? 0
        return max(1, days / 7 + 1)
    }

    static func todayWeekday() -> Int {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(identifier: "Asia/Shanghai") ?? .current
        let w = cal.component(.weekday, from: Date())  // 1 = Sun ... 7 = Sat
        return w == 1 ? 7 : w - 1
    }

    func save() {
        if let data = try? JSONEncoder().encode(courses) {
            UserDefaults.standard.set(data, forKey: coursesKey)
        }
        UserDefaults.standard.set(week, forKey: weekKey)
    }

    func apply(json: String) {
        let list = Course.parse(json: json)
        if list.isEmpty { return }
        courses = list
        save()
    }

    func setWeek(_ w: Int) {
        week = min(30, max(1, w))
        save()
    }
}
