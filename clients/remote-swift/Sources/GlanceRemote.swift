import SwiftUI

@main
struct GlanceRemote: App {
    var body: some Scene {
        Window(String(localized: "app.name"), id: "remote") {
            RemoteView().preferredColorScheme(.dark)
        }
        .defaultSize(width: 870, height: 630)
        .windowResizability(.contentMinSize)
        .windowStyle(.hiddenTitleBar)
        .commands { CommandGroup(replacing: .newItem) {} }
    }
}

private struct RemoteView: View {
    @StateObject private var model = Controller()
    @State private var removing = false

    var body: some View {
        Group {
            if model.busyLoading {
                ProgressView().frame(maxWidth: .infinity, maxHeight: .infinity)
            } else if let pair = model.pair {
                ControlsView(model: model, host: pair.host) { removing = true }
            } else {
                PairView(model: model)
            }
        }
        .frame(minWidth: 660, minHeight: 560)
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
}

struct ControlsView: View {
    @ObservedObject var model: Controller
    let host: String
    let forget: () -> Void

    var body: some View {
        VStack(spacing: 20) {
            HStack {
                Wordmark()
                Spacer()
                Button(String(localized: "forget.action"), role: .destructive, action: forget)
                    .buttonStyle(.borderless)
                    .foregroundStyle(Palette.muted)
            }
            Divider()
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(String(localized: "server.title")).sectionTitle()
                        Label(String(format: String(localized: "server.via"), host), systemImage: "network")
                            .monospacedDigit().foregroundStyle(Palette.muted)
                    }
                    Spacer()
                    Button { model.wake() } label: {
                        Label(String(localized: "server.wake"), systemImage: "power")
                            .padding(.horizontal, 22)
                    }
                    .buttonStyle(ActionStyle()).disabled(model.waking)
                }
                if !model.status.isEmpty {
                    Text(model.status).fixedSize(horizontal: false, vertical: true)
                        .foregroundStyle(Palette.muted).accessibilityAddTraits(.updatesFrequently)
                }
            }

            HStack {
                Text(String(localized: "camera.title")).sectionTitle()
                Spacer()
                if let lens = model.viewing {
                    Label(lens == .front ? String(localized: "camera.front") : String(localized: "camera.back"), systemImage: "circle.fill")
                        .font(.system(size: 13, weight: .semibold)).foregroundStyle(Palette.apricot)
                }
            }.padding(.top, 4)
            ZStack {
                Palette.surface
                if let image = model.image {
                    Image(nsImage: image).resizable().scaledToFit().privacySensitive()
                } else if model.viewing != nil {
                    ProgressView(String(localized: "camera.starting"))
                } else {
                    VStack(spacing: 9) {
                        Image(systemName: "video.slash").font(.system(size: 28, weight: .light))
                            .foregroundStyle(Palette.sky)
                        Text(String(localized: "camera.inactive")).fontWeight(.semibold)
                        Text(String(localized: "camera.instructions"))
                            .foregroundStyle(Palette.muted).multilineTextAlignment(.center)
                    }.padding(16)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .frame(minHeight: 145)
            HStack(spacing: 12) {
                if model.viewing != nil {
                    Button(role: .destructive) { model.stop() } label: {
                        Label(String(localized: "camera.stop"), systemImage: "stop.fill")
                            .padding(.horizontal, 30)
                    }.buttonStyle(ActionStyle(tint: Palette.apricot))
                } else {
                    Button { model.watch(.back) } label: {
                        Label(String(localized: "camera.back"), systemImage: "camera")
                    }
                    Button { model.watch(.front) } label: {
                        Label(String(localized: "camera.front"), systemImage: "person.crop.rectangle")
                    }
                }
            }.buttonStyle(.bordered).controlSize(.large).disabled(model.stopping)
            if model.message.isEmpty {
                Label(String(localized: "camera.privacy"), systemImage: "lock")
                    .font(.system(size: 13)).foregroundStyle(Palette.muted)
            } else {
                Feedback(message: model.message)
            }
        }
        .padding(.horizontal, 36).padding(.bottom, 24).padding(.top, 38)
        .remoteTheme()
    }
}

struct PairView: View {
    @ObservedObject var model: Controller
    @State private var address = ""
    @State private var fingerprint = ""
    @State private var code = ""
    @FocusState private var focused: Field?
    private enum Field { case address, fingerprint, code }

    var body: some View {
        GeometryReader { window in
            let sceneWidth = min(window.size.width * 0.39, window.size.width - 440)
            HStack(spacing: 0) {
                Twilight()
                    .ignoresSafeArea()
                    .frame(width: sceneWidth)
                    .overlay(alignment: .topLeading) {
                        Wordmark().padding(.leading, 24).padding(.top, 44)
                    }
                ScrollView {
                    form.frame(minHeight: window.size.height)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            .frame(maxHeight: .infinity)
        }
        .remoteTheme()
    }

    private var form: some View {
        VStack(alignment: .leading, spacing: 20) {
            VStack(alignment: .leading, spacing: 10) {
                Text(String(localized: "pair.title"))
                    .font(.system(size: 32, weight: .semibold)).tracking(-0.9)
                Text(String(localized: "pair.instructions")).lineSpacing(3)
                    .foregroundStyle(Palette.muted).fixedSize(horizontal: false, vertical: true)
            }
            field(.address, String(localized: "pair.address"), icon: "network") {
                TextField(String(localized: "pair.addressHint"), text: $address)
            }
            field(.fingerprint, String(localized: "pair.fingerprint"), icon: "checkmark.shield") {
                TextField(String(localized: "pair.fingerprintHint"), text: $fingerprint)
            }
            field(.code, String(localized: "pair.code"), icon: "key") {
                SecureField(String(localized: "pair.codeHint"), text: $code)
                    .privacySensitive()
            }
            if !model.message.isEmpty { Feedback(message: model.message) }
            VStack(spacing: 14) {
                Button {
                    let oneTimeCode = code
                    code = ""
                    Task { await model.connect(host: address, fingerprint: fingerprint, code: oneTimeCode) }
                } label: {
                    HStack(spacing: 8) {
                        Text(model.pairing ? String(localized: "pair.connecting") : String(localized: "pair.connect"))
                        Image(systemName: "arrow.right")
                    }
                    .frame(maxWidth: .infinity)
                }
                .buttonStyle(ActionStyle())
                .keyboardShortcut(.defaultAction)
                .disabled(address.isEmpty || code.isEmpty || fingerprint.isEmpty)
                Label(String(localized: "pair.storage"), systemImage: "lock")
                    .font(.system(size: 13))
                    .foregroundStyle(Palette.muted)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
        .frame(maxWidth: 432, alignment: .leading)
        .padding(32)
        .frame(maxWidth: .infinity)
        .disabled(model.pairing)
    }

    private func field<Content: View>(_ id: Field, _ label: String, icon: String, @ViewBuilder input: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(label).font(.system(size: 13, weight: .medium))
                .accessibilityHidden(true)
            HStack(spacing: 12) {
                Image(systemName: icon).frame(width: 18)
                    .foregroundStyle(focused == id ? Palette.sky : Palette.muted)
                    .accessibilityHidden(true)
                input().textFieldStyle(.plain)
                    .monospacedDigit()
                    .focused($focused, equals: id)
                    .accessibilityLabel(label)
            }
            .padding(.horizontal, 14)
            .frame(height: 44)
            .background(Palette.surface, in: RoundedRectangle(cornerRadius: 10))
            .overlay {
                RoundedRectangle(cornerRadius: 10)
                    .strokeBorder(focused == id ? Palette.sky : Palette.muted.opacity(0.20), lineWidth: 1)
                    .allowsHitTesting(false)
            }
            .contentShape(Rectangle())
            .onTapGesture { focused = id }
        }
    }
}

private struct ActionStyle: ButtonStyle {
    var tint = Palette.sky
    @Environment(\.isEnabled) private var enabled
    @Environment(\.accessibilityReduceMotion) private var reducedMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 15, weight: .semibold))
            .frame(height: 44)
            .foregroundStyle(Palette.ink)
            .background(tint.opacity(enabled ? 1 : 0.69), in: RoundedRectangle(cornerRadius: 10))
            .contentShape(Rectangle())
            .scaleEffect(configuration.isPressed && !reducedMotion ? 0.985 : 1)
            .animation(reducedMotion ? nil : .easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

private struct Feedback: View {
    let message: String
    var body: some View {
        Label(message, systemImage: "exclamationmark.circle")
            .font(.system(size: 13, weight: .medium))
            .foregroundStyle(Palette.apricot)
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
    }
}

private extension View {
    func sectionTitle() -> some View {
        font(.system(size: 21, weight: .semibold)).tracking(-0.45)
    }
    func remoteTheme() -> some View {
        self.font(.system(size: 15))
            .foregroundStyle(Palette.paper)
            .tint(Palette.sky)
            .background(Palette.ink.ignoresSafeArea())
    }
}
