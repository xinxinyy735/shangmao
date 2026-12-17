import SwiftUI

struct RootView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        TabView {
            ScheduleView()
                .tabItem { Label("课程", systemImage: "calendar") }
            AgendaView()
                .tabItem { Label("日程", systemImage: "clock") }
            StudyView()
                .tabItem { Label("学习", systemImage: "book") }
            LifeView()
                .tabItem { Label("生活", systemImage: "house") }
            MeView()
                .tabItem { Label("我的", systemImage: "person") }
        }
    }
}
