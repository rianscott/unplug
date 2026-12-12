import CoreNFC

/// Opens the iPhone's NFC scan sheet and returns the scanned tag's unique ID as hex text.
final class NFCScanner: NSObject, NFCTagReaderSessionDelegate {
    enum ScanError: LocalizedError {
        case unavailable
        var errorDescription: String? { "This iPhone can't read NFC tags." }
    }

    static var isAvailable: Bool { NFCTagReaderSession.readingAvailable }

    private var session: NFCTagReaderSession?
    private var continuation: CheckedContinuation<String, Error>?

    /// Throws if the scan fails. A user who taps Cancel gets an error with code
    /// `.readerSessionInvalidationErrorUserCanceled`, which callers can ignore.
    @MainActor
    func scan(prompt: String) async throws -> String {
        try await withCheckedThrowingContinuation { cont in
            guard let session = NFCTagReaderSession(
                pollingOption: [.iso14443, .iso15693], delegate: self, queue: .main
            ) else {
                cont.resume(throwing: ScanError.unavailable)
                return
            }
            continuation = cont
            session.alertMessage = prompt
            self.session = session
            session.begin()
        }
    }

    func tagReaderSessionDidBecomeActive(_ session: NFCTagReaderSession) {}

    func tagReaderSession(_ session: NFCTagReaderSession, didInvalidateWithError error: Error) {
        finish(.failure(error))
        self.session = nil
    }

    func tagReaderSession(_ session: NFCTagReaderSession, didDetect tags: [NFCTag]) {
        guard let tag = tags.first else { return }
        session.connect(to: tag) { [weak self] error in
            if error != nil {
                session.invalidate(errorMessage: "Couldn't read the tag. Try again.")
                return
            }
            guard let id = Self.identifier(of: tag) else {
                session.invalidate(errorMessage: "This kind of tag isn't supported.")
                return
            }
            session.alertMessage = "Got it"
            self?.finish(.success(id))
            session.invalidate()
        }
    }

    private func finish(_ result: Result<String, Error>) {
        guard let cont = continuation else { return }
        continuation = nil
        cont.resume(with: result)
    }

    private static func identifier(of tag: NFCTag) -> String? {
        let data: Data
        switch tag {
        case .miFare(let t): data = t.identifier
        case .iso7816(let t): data = t.identifier
        case .iso15693(let t): data = t.identifier
        case .feliCa(let t): data = t.currentIDm
        @unknown default: return nil
        }
        return data.map { String(format: "%02X", $0) }.joined()
    }
}
