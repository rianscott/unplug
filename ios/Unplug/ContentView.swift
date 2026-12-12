import SwiftUI
import CoreNFC
import FamilyControls

private let accent = Color(red: 1.0, green: 0.42, blue: 0.29)
private let ok = Color(red: 0.29, green: 0.87, blue: 0.5)

struct ContentView: View {
    @EnvironmentObject var store: BlockStore

    var body: some View {
        if store.isAuthorized {
            MainView()
        } else {
            PermissionView()
        }
    }
}

/// First launch: ask for Screen Time access, which Unplug needs to block apps.
struct PermissionView: View {
    @EnvironmentObject var store: BlockStore

    var body: some View {
        VStack(spacing: 20) {
            Spacer()
            Text("Unplug").font(.largeTitle.bold())
            Text("Unplug blocks the apps you choose until you tap your NFC tag again. It needs Screen Time access to do that.")
                .multilineTextAlignment(.center)
                .foregroundStyle(.secondary)
            Spacer()
            Button {
                Task { await store.requestAuthorization() }
            } label: {
                Text("Allow Screen Time access").frame(maxWidth: .infinity).padding()
            }
            .buttonStyle(.borderedProminent)
            .tint(accent)
        }
        .padding(28)
    }
}

struct MainView: View {
    @EnvironmentObject var store: BlockStore
    @State private var scanner = NFCScanner()
    @State private var showPicker = false
    @State private var confirmEmergency = false
    @State private var message: String?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                statusCircle.padding(.top, 32)

                Text(subtitle).foregroundStyle(.secondary)

                Text(hint)
                    .font(.title3)
                    .multilineTextAlignment(.center)
                    .padding(.top, 8)

                if store.tagID != nil && store.blockedCount > 0 {
                    bigButton(store.isBlocking ? "Scan tag to reconnect" : "Scan tag to unplug",
                              prominent: true) { scanToToggle() }
                        .padding(.top, 12)
                }

                bigButton("Choose apps to block (\(store.blockedCount))") { showPicker = true }
                    .disabled(store.isBlocking)
                    .padding(.top, 20)

                bigButton(store.tagID == nil ? "Register tag" : "Change tag") { scanToRegister() }
                    .disabled(store.isBlocking)

                if store.isBlocking {
                    Button("Emergency unlock (\(store.emergencyLeft) left)") { confirmEmergency = true }
                        .foregroundStyle(.secondary)
                        .disabled(store.emergencyLeft == 0)
                        .padding(.top, 32)
                }

                if !NFCScanner.isAvailable {
                    Text("This iPhone can't read NFC tags.")
                        .foregroundStyle(accent)
                        .padding(.top, 16)
                }
            }
            .padding(24)
        }
        .familyActivityPicker(isPresented: $showPicker, selection: $store.selection)
        .alert(message ?? "", isPresented: Binding(
            get: { message != nil }, set: { if !$0 { message = nil } }
        )) {
            Button("OK", role: .cancel) {}
        }
        .confirmationDialog("Emergency unlock", isPresented: $confirmEmergency, titleVisibility: .visible) {
            Button("Unlock now", role: .destructive) { store.emergencyUnlock() }
            Button("Stay unplugged", role: .cancel) {}
        } message: {
            Text("Use this only if you lost your tag or really need your apps. You have \(store.emergencyLeft) left, ever.")
        }
    }

    private var statusCircle: some View {
        ZStack {
            Circle().fill(Color(white: 0.11))
            Circle().stroke(store.isBlocking ? accent : ok, lineWidth: 5)
            Text(store.isBlocking ? "UNPLUGGED" : "CONNECTED")
                .font(.title2.bold())
        }
        .frame(width: 220, height: 220)
    }

    private var subtitle: String {
        if store.isBlocking, let start = store.blockStartedAt {
            return "Since \(start.formatted(date: .omitted, time: .shortened))"
        }
        let n = store.blockedCount
        return "\(n) item\(n == 1 ? "" : "s") will be blocked"
    }

    private var hint: String {
        if store.tagID == nil { return "First, register the NFC tag you want to use." }
        if store.blockedCount == 0 { return "Choose the apps you want blocked." }
        return store.isBlocking ? "Scan your tag to reconnect." : "Scan your tag to unplug."
    }

    private func bigButton(_ title: String, prominent: Bool = false,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title).frame(maxWidth: .infinity).padding(.vertical, 14)
        }
        .buttonStyle(.borderedProminent)
        .tint(prominent ? accent : Color(white: 0.18))
    }

    private func scanToToggle() {
        Task {
            if let id = await scan("Hold the top of your iPhone near your Unplug tag.") {
                message = store.handleTag(id)
            }
        }
    }

    private func scanToRegister() {
        Task {
            if let id = await scan("Hold the top of your iPhone near the tag to register it.") {
                store.registerTag(id)
                message = "Tag registered. Scan it to unplug."
            }
        }
    }

    /// Returns the tag ID, or nil if the scan was cancelled or failed (failures show a message).
    private func scan(_ prompt: String) async -> String? {
        do {
            return try await scanner.scan(prompt: prompt)
        } catch let error as NFCReaderError
                    where error.code == .readerSessionInvalidationErrorUserCanceled {
            return nil
        } catch {
            message = error.localizedDescription
            return nil
        }
    }
}
