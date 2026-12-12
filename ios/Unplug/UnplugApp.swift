import SwiftUI

@main
struct UnplugApp: App {
    @StateObject private var store = BlockStore()

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(store)
                .preferredColorScheme(.dark)
        }
    }
}
