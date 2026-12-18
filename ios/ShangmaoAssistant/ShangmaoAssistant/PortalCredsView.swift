import SwiftUI

/// 欢迎之后：填教务账号（学号/工号 + 密码），与旧版「输入帐号密码」界面一致
struct PortalCredsView: View {
    @ObservedObject var model: AppModel
    @AppStorage("portal_creds_done") private var credsDone = false
    @State private var user = ""
    @State private var pass = ""

    var body: some View {
        ZStack {
            Color(red: 0xF4 / 255, green: 0xF4 / 255, blue: 0xF7 / 255).ignoresSafeArea()
            VStack(alignment: .leading, spacing: 12) {
                Text("教务账号")
                    .font(.system(size: 30, weight: .heavy))
                    .foregroundColor(Color(red: 0x17 / 255, green: 0x17 / 255, blue: 0x1B / 255))
                Text("填一次就好，课表和教务成绩同步时自动登录")
                    .font(.system(size: 15.5))
                    .foregroundColor(Color(red: 0x8A / 255, green: 0x8A / 255, blue: 0x93 / 255))
                TextField("学号 / 工号", text: $user)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled()
                    .padding(.horizontal, 16).padding(.vertical, 14).background(Color.white).cornerRadius(18).overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.black.opacity(0.08), lineWidth: 1))
                    .padding(.top, 8)
                SecureField("密码", text: $pass)
                    .padding(.horizontal, 16).padding(.vertical, 14).background(Color.white).cornerRadius(18).overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.black.opacity(0.08), lineWidth: 1))
                Button {
                    let u = user.trimmingCharacters(in: .whitespaces)
                    if !u.isEmpty && !pass.isEmpty {
                        model.creds.save(realm: .portal, user: u, pass: pass)
                    }
                    credsDone = true
                } label: {
                    Text("登录并同步课表")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(Color(red: 0x2F / 255, green: 0x6B / 255, blue: 0xDD / 255))
                        .cornerRadius(14)
                }
                .buttonStyle(.plain)
                Button("先跳过，稍后在「我的」里填") { credsDone = true }
                    .font(.system(size: 13))
                    .foregroundColor(Color(red: 0x8A / 255, green: 0x8A / 255, blue: 0x93 / 255))
                    .frame(maxWidth: .infinity)
                    .padding(.top, 4)
                Spacer()
            }
            .padding(28)
        }
        .onAppear {
            user = model.creds.user(realm: .portal)
            pass = model.creds.pass(realm: .portal)
        }
    }
}
