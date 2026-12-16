import SwiftUI

struct RootView: View {
    @EnvironmentObject var model: AppModel

    var body: some View {
        TabView {
            ScheduleView()
                .tabItem { Label("课程", systemImage: "calendar") }
            AgendaView()
                .tabItem { Label("日程", systemImage: "list.bullet") }
            MeView()
                .tabItem { Label("我的", systemImage: "person") }
        }
    }
}
