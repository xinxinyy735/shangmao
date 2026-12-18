import SwiftUI

struct WelcomeGateView: View {
    var onDone: (String) -> Void
    @State private var name = ""

    var body: some View {
        ZStack {
            Color(red: 0xF4 / 255, green: 0xF4 / 255, blue: 0xF7 / 255).ignoresSafeArea()
            VStack(alignment: .leading, spacing: 12) {
                Text("👋").font(.system(size: 60))
                Text("欢迎使用商贸助手")
                    .font(.system(size: 32, weight: .heavy))
                    .foregroundColor(Color(red: 0x17 / 255, green: 0x17 / 255, blue: 0x1B / 255))
                Text("先给自己起个名字，首页会用它跟你打招呼")
                    .font(.system(size: 16))
                    .foregroundColor(Color(red: 0x8A / 255, green: 0x8A / 255, blue: 0x93 / 255))
                TextField("欢迎同学，写下你的名字", text: $name)
                    .padding(.horizontal, 16).padding(.vertical, 14).background(Color.white).cornerRadius(18).overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.black.opacity(0.08), lineWidth: 1))
                    .padding(.top, 8)
                Button {
                    onDone(name.trimmingCharacters(in: .whitespacesAndNewlines))
                } label: {
                    Text("开始使用")
                        .font(.system(size: 17, weight: .bold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(Color(red: 0x2F / 255, green: 0x6B / 255, blue: 0xDD / 255))
                        .cornerRadius(14)
                }
                .buttonStyle(.plain)
                .padding(.top, 6)
                Spacer()
            }
            .padding(28)
        }
    }
}

struct RootGate: View {
    @ObservedObject var model: AppModel
    @AppStorage("welcome_done") private var welcomeDone = false
    @AppStorage("portal_creds_done") private var credsDone = false

    var body: some View {
        if !welcomeDone {
            WelcomeGateView { name in
                let real = name.isEmpty ? "同学" : name
                model.setNickname(real)
                welcomeDone = true
            }
        } else if !credsDone {
            PortalCredsView(model: model)
        } else {
            WebShell(model: model)
                .ignoresSafeArea()
                .preferredColorScheme(nil)
                .onAppear { model.bootstrap() }
        }
    }
}
