import SwiftUI
import FamilyControls
import ManagedSettings

/// Holds Unplug's state and turns Screen Time blocking ("shields") on and off.
@MainActor
final class BlockStore: ObservableObject {
    static let emergencyUnlocks = 5

    @Published var selection: FamilyActivitySelection {
        didSet { saveSelection() }
    }
    @Published private(set) var isBlocking: Bool
    @Published private(set) var blockStartedAt: Date?
    @Published private(set) var tagID: String?
    @Published private(set) var emergencyLeft: Int
    @Published private(set) var isAuthorized = false

    private let store = ManagedSettingsStore()
    private let defaults = UserDefaults.standard

    init() {
        if let data = defaults.data(forKey: "selection"),
           let saved = try? JSONDecoder().decode(FamilyActivitySelection.self, from: data) {
            selection = saved
        } else {
            selection = FamilyActivitySelection()
        }
        isBlocking = defaults.bool(forKey: "blocking")
        blockStartedAt = defaults.object(forKey: "startedAt") as? Date
        tagID = defaults.string(forKey: "tagID")
        emergencyLeft = defaults.object(forKey: "emergencyLeft") as? Int ?? Self.emergencyUnlocks
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
    }

    var blockedCount: Int {
        selection.applicationTokens.count + selection.categoryTokens.count + selection.webDomainTokens.count
    }

    // MARK: Screen Time permission

    func requestAuthorization() async {
        do {
            try await AuthorizationCenter.shared.requestAuthorization(for: .individual)
        } catch {
            print("Screen Time authorization failed: \(error)")
        }
        isAuthorized = AuthorizationCenter.shared.authorizationStatus == .approved
    }

    // MARK: Tag

    func registerTag(_ id: String) {
        tagID = id
        defaults.set(id, forKey: "tagID")
    }

    /// Toggles blocking for a scanned tag and returns a message for the user.
    func handleTag(_ id: String) -> String {
        guard let saved = tagID else { return "Register a tag first." }
        guard saved.caseInsensitiveCompare(id) == .orderedSame else {
            return "That's not your Unplug tag."
        }
        if isBlocking {
            stopBlocking()
            return "Reconnected. Your apps are unblocked."
        }
        guard blockedCount > 0 else { return "Choose some apps to block first." }
        startBlocking()
        return "Unplugged. Your apps are blocked."
    }

    func emergencyUnlock() {
        guard emergencyLeft > 0 else { return }
        emergencyLeft -= 1
        defaults.set(emergencyLeft, forKey: "emergencyLeft")
        stopBlocking()
    }

    // MARK: Blocking

    private func startBlocking() {
        let apps = selection.applicationTokens
        let categories = selection.categoryTokens
        let domains = selection.webDomainTokens

        store.shield.applications = apps.isEmpty ? nil : apps
        store.shield.applicationCategories = categories.isEmpty ? nil : .specific(categories)
        store.shield.webDomains = domains.isEmpty ? nil : domains
        store.shield.webDomainCategories = categories.isEmpty ? nil : .specific(categories)
        // Stops you deleting apps (including Unplug) to get around the block.
        store.application.denyAppRemoval = true

        setBlocking(true)
    }

    private func stopBlocking() {
        store.clearAllSettings()
        setBlocking(false)
    }

    private func setBlocking(_ on: Bool) {
        isBlocking = on
        blockStartedAt = on ? Date() : nil
        defaults.set(on, forKey: "blocking")
        defaults.set(blockStartedAt, forKey: "startedAt")
    }

    private func saveSelection() {
        if let data = try? JSONEncoder().encode(selection) {
            defaults.set(data, forKey: "selection")
        }
    }
}
