import SwiftUI

@main
struct GlanceRemote: App {
    var body: some Scene {
        Window(String(localized: "app.name"), id: "remote") {
            RemoteView()
                .preferredColorScheme(.dark)
        }
        .defaultSize(width: 640, height: 680)
        .windowResizability(.contentMinSize)
        .windowStyle(.hiddenTitleBar)
        .commands { CommandGroup(replacing: .newItem) {} }
    }
}

private enum Palette {
    static let mint = Color(red: 0.59, green: 0.96, blue: 0.77)
    static let ink = Color(red: 0.043, green: 0.063, blue: 0.078)
    static let card = Color(red: 0.08, green: 0.115, blue: 0.137)
}

private struct RemoteView: View {
    @StateObject private var model = Controller()
    @State private var removing = false

    var body: some View {
        VStack(spacing: 18) {
            HStack(spacing: 10) {
                Image(systemName: "power.circle.fill")
                    .font(.system(size: 26))
                    .foregroundStyle(Palette.mint)
                Text(verbatim: "Glance").font(.title2.bold())
                Text(verbatim: "Remote").font(.title2).foregroundStyle(.secondary)
                Spacer()
                if model.pair != nil {
                    Button(String(localized: "forget.action"), role: .destructive) { removing = true }
                        .buttonStyle(.borderless)
                        .foregroundStyle(.secondary)
                }
            }
            if model.busyLoading {
                ProgressView().frame(maxHeight: .infinity)
            } else if let pair = model.pair {
                controls(pair)
            } else {
                PairView(model: model)
            }
            if !model.message.isEmpty {
                Label(model.message, systemImage: "info.circle")
                    .foregroundStyle(.orange).fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .tint(Palette.mint)
        .padding(.horizontal, 26).padding(.bottom, 24).padding(.top, 36)
        .frame(minWidth: 550, minHeight: 610)
        .background(Palette.ink.ignoresSafeArea())
        .onAppear { model.load() }
        .onDisappear { model.stop() }
        .onReceive(NotificationCenter.default.publisher(for: NSApplication.willHideNotification)) { _ in model.stop() }
        .onReceive(NotificationCenter.default.publisher(for: NSApplication.willResignActiveNotification)) { _ in model.stop() }
        .onReceive(NotificationCenter.default.publisher(for: NSWindow.willMiniaturizeNotification)) { _ in model.stop() }
        .onReceive(NotificationCenter.default.publisher(for: NSWindow.willCloseNotification)) { _ in model.stop() }
        .onReceive(NSWorkspace.shared.notificationCenter.publisher(for: NSWorkspace.screensDidSleepNotification)) { _ in model.stop() }
        .alert(String(localized: "forget.title"), isPresented: $removing) {
            Button(String(localized: "common.cancel"), role: .cancel) {}
            Button(String(localized: "forget.confirm"), role: .destructive) { model.forget() }
        } message: {
            Text(String(localized: "forget.description"))
        }
    }

    private func controls(_ pair: Pairing) -> some View {
        VStack(spacing: 16) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    VStack(alignment: .leading, spacing: 5) {
                        Text(String(localized: "server.title")).font(.title3.bold())
                        Label(String(format: String(localized: "server.via"), pair.host), systemImage: "network")
                            .font(.system(.callout, design: .monospaced)).foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button { model.wake() } label: {
                        Label(String(localized: "server.wake"), systemImage: "power")
                    }.primaryAction().disabled(model.waking)
                }
                if !model.status.isEmpty {
                    Text(model.status).fixedSize(horizontal: false, vertical: true)
                        .font(.callout).foregroundStyle(.secondary)
                }
            }.panel()

            VStack(spacing: 14) {
                HStack {
                    Text(String(localized: "camera.title")).font(.title3.bold())
                    Spacer()
                    if let lens = model.viewing {
                        Label(lens == .front ? String(localized: "camera.front") : String(localized: "camera.back"), systemImage: "circle.fill")
                            .font(.callout.bold()).foregroundStyle(Palette.mint)
                    }
                }
                ZStack {
                    RoundedRectangle(cornerRadius: 12).fill(Palette.ink)
                    if let image = model.image {
                        Image(nsImage: image).resizable().scaledToFit().privacySensitive()
                    } else if model.viewing != nil {
                        ProgressView(String(localized: "camera.starting"))
                    } else {
                        VStack(spacing: 12) {
                            Image(systemName: "video.slash").font(.system(size: 30)).foregroundStyle(.secondary)
                            Text(String(localized: "camera.inactive")).font(.headline)
                            Text(String(localized: "camera.instructions"))
                                .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        }.padding(16)
                    }
                }.clipShape(RoundedRectangle(cornerRadius: 12)).frame(minHeight: 145)
                HStack(spacing: 12) {
                    if model.viewing != nil {
                        Button(role: .destructive) { model.stop() } label: {
                            Label(String(localized: "camera.stop"), systemImage: "stop.fill")
                        }.tint(.red).buttonStyle(.borderedProminent).controlSize(.large)
                    } else {
                        Button { model.watch(.back) } label: { Label(String(localized: "camera.back"), systemImage: "camera") }
                        Button { model.watch(.front) } label: { Label(String(localized: "camera.front"), systemImage: "person.crop.rectangle") }
                    }
                }.controlSize(.large).disabled(model.stopping)
            }.panel()
            Label(String(localized: "camera.privacy"), systemImage: "lock")
                .font(.callout).foregroundStyle(.secondary)
        }
    }
}

private struct PairView: View {
    @ObservedObject var model: Controller
    @State private var address = ""
    @State private var fingerprint = ""
    @State private var code = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(String(localized: "pair.title")).font(.system(size: 25, weight: .semibold))
            Text(String(localized: "pair.instructions"))
                .lineSpacing(3).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
            VStack(alignment: .leading, spacing: 6) {
                Text(String(localized: "pair.address")).fontWeight(.medium)
                TextField(String(localized: "pair.addressHint"), text: $address)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(String(localized: "pair.fingerprint")).fontWeight(.medium)
                TextField(String(localized: "pair.fingerprintHint"), text: $fingerprint)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(String(localized: "pair.code")).fontWeight(.medium)
                SecureField(String(localized: "pair.codeHint"), text: $code)
            }
            Button {
                let oneTimeCode = code
                code = ""
                Task { await model.connect(host: address, fingerprint: fingerprint, code: oneTimeCode) }
            } label: {
                Label(model.pairing ? String(localized: "pair.connecting") : String(localized: "pair.connect"), systemImage: "lock.shield")
            }
            .primaryAction().keyboardShortcut(.defaultAction)
            .disabled(address.isEmpty || code.isEmpty || fingerprint.isEmpty)
            Label(String(localized: "pair.storage"), systemImage: "key")
                .font(.callout).foregroundStyle(.secondary)
        }
        .controlSize(.large)
        .textFieldStyle(.roundedBorder)
        .disabled(model.pairing)
        .panel()
        .frame(maxHeight: .infinity)
    }
}

private extension View {
    func panel() -> some View {
        padding(20).frame(maxWidth: .infinity, alignment: .leading)
            .background(Palette.card, in: RoundedRectangle(cornerRadius: 18))
    }
    func primaryAction() -> some View {
        foregroundStyle(Palette.ink).fontWeight(.semibold).buttonStyle(.borderedProminent)
            .tint(Palette.mint).controlSize(.large)
    }
}
