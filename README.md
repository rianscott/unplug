# Unplug

A homemade alternative to Brick. Tap an NFC tag to block distracting apps, and tap it again to unblock them.

- `android/`: Android app (Kotlin)
- `ios/`: iPhone app (Swift / SwiftUI)

## How it works

| | Android | iPhone |
|---|---|---|
| Blocking | An Accessibility Service sends you home when a blocked app opens | Apple's Screen Time API, the same one Brick uses. Blocked apps show a "Restricted" screen |
| Tapping the tag | Hold the tag to the back of the phone at any time; the app does not need to be open | Open Unplug and press **Scan tag**. iOS only allows NFC reading from an open app |
| Tag check | Only the tag you registered works (its unique ID is checked) | Same |
| While blocked | You can't change the app list or the tag | Same, and apps (including Unplug) can't be deleted |
| Lost your tag? | 5 emergency unlocks, ever | Same |

Any NFC sticker or card works: NTAG213/215/216, MIFARE, and so on. Each phone registers its own tag. If you both want one shared tag, register the same tag on both phones.

> On Android, use a blank tag. If a tag has a website URL saved on it, Android opens the browser when you tap it instead of Unplug. You can wipe the tag with the free "NFC Tools" app (Other → Erase tag).

---

## Android setup

You need the APK file. There are two ways to get it:

**A. GitHub builds it for you (no software to install)**
1. Create a GitHub repository and push this folder to it. The workflow in `.github/workflows/android.yml` builds the app automatically.
2. Open the repository on GitHub, go to **Actions**, open the latest **Build Android app** run, and download **unplug-apk** at the bottom. It's a zip file containing `app-debug.apk`.

**B. Android Studio**
Open the `android/` folder in Android Studio and press ▶ Run with the phone plugged in by USB.

**Install and set up on the phone**
1. Copy `app-debug.apk` to the phone and open it. Allow "Install unknown apps" when asked.
2. Open **Unplug**, then press **Register tag** and hold the tag to the back of the phone.
3. Press **Choose apps to block** and tick Instagram, TikTok, and so on.
4. Turn on the blocker: press **Open Accessibility settings**, go to **Installed/Downloaded apps → Unplug blocker**, and turn it on.
   - If it's greyed out ("Restricted setting"), go to **Settings → Apps → Unplug**, tap **⋮** in the top right, choose **Allow restricted settings**, and try again. Android 13+ does this for every app installed outside the Play Store.
5. Tap your tag to unplug, and tap it again to reconnect.

If a future build won't install over the old one ("App not installed"), uninstall the old version first. Each GitHub build is signed with a new key.

## iPhone setup

You need:
- **A Mac with Xcode** (free from the Mac App Store).
- **A paid Apple Developer account** ($99/year). iOS only lets apps read NFC tags and use the Screen Time API on a paid account.
- An iPhone XS or newer on **iOS 16+**.

Steps:
1. On the Mac, in Terminal:
   ```sh
   brew install xcodegen     # one-time; needs Homebrew from https://brew.sh
   cd path/to/unplug/ios
   xcodegen                  # creates Unplug.xcodeproj
   open Unplug.xcodeproj
   ```
2. In Xcode, click the **Unplug** project, then the **Unplug** target, then **Signing & Capabilities**:
   - choose your **Team**
   - change the **Bundle Identifier** to something unique, such as `com.yoursurname.unplug`
   - check that **Family Controls** and **Near Field Communication Tag Reading** are listed. Xcode reads them from `Unplug.entitlements`; if either is missing, add it with **+ Capability**.
3. Plug in the iPhone, select it at the top of Xcode, and press ▶ Run.
   - The first time, on the iPhone go to **Settings → General → VPN & Device Management**, trust your developer certificate, and turn on **Developer Mode** if asked (**Settings → Privacy & Security**).
4. In Unplug, tap **Allow Screen Time access**, register the tag, choose apps, then **Scan tag to unplug**.

Apps installed from Xcode this way keep working for a year (the provisioning profile's lifetime). After that, press ▶ Run again.

Without xcodegen, you can make the project by hand: create a new iOS App project in Xcode (SwiftUI, named Unplug) and drag in the four `.swift` files. Add the **Family Controls** and **Near Field Communication Tag Reading** capabilities. In the Info tab, add `NFCReaderUsageDescription` and `com.apple.developer.nfc.readersession.iso7816.select-identifiers` (array containing `D2760000850101`).

## Honest limits

These apply to Brick too:
- **Android:** someone determined can turn off the Accessibility service in Settings.
- **iPhone:** someone determined can remove Unplug's Screen Time access in **Settings → Screen Time**.

Unplug is a speed bump for good habits, not a parental lock.
