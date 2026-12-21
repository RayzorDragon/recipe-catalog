#if DEBUG
import FirebaseAuth
import Foundation

/// Debug builds only (RC-122): signs in through the local Firebase Auth
/// Emulator, where `deploy/dev/auth-emulator.sh` listens, and offers its test
/// accounts. Turned on by launching with `-authEmulator YES` (`simctl launch`)
/// or Maestro's `launchApp: arguments: { authEmulator: true }`. Release builds leave this whole file out, and
/// `ArchitectureTest` keeps `useEmulator` out of every other file.
extension FirebaseAuthService {
    /// Call after `FirebaseApp.configure()` and before anything uses `Auth`.
    func useAuthEmulatorIfAsked() {
        guard Self.launchedWithAuthEmulatorFlag() else { return }
        // The simulator shares the Mac's network, so localhost is the Mac.
        Auth.auth().useEmulator(withHost: "localhost", port: 9099)
        usingEmulator = true
    }

    /// `-authEmulator YES` lands in `UserDefaults`; Maestro passes its
    /// arguments without the dash, as `authEmulator true` or `authEmulator=true`.
    private static func launchedWithAuthEmulatorFlag() -> Bool {
        if UserDefaults.standard.bool(forKey: "authEmulator") { return true }
        let arguments = ProcessInfo.processInfo.arguments
        if arguments.contains("authEmulator=true") { return true }
        guard let index = arguments.firstIndex(where: { $0 == "authEmulator" || $0 == "-authEmulator" }),
              index + 1 < arguments.count else { return false }
        return ["true", "yes", "1"].contains(arguments[index + 1].lowercased())
    }
}
#endif
