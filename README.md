# Chicken — Text-Message Style Unified Email App for Android

**Chicken** is an open-source, local-first Material 3 (Material You) Android email client inspired by Gmail's inbox look and feel, designed so clicking any email thread opens it like a **text message conversation**.

## Features
### Messaging & Unified Inbox
- **Black Silkie Chicken Icon**: Custom adaptive, round, and Android 13+ monochrome launcher & status bar icons.
- **Smart Business vs. Personal View**: Automatically opens suspected business, newsletter, receipt, and automated emails in **Original Gmail-style HTML view**, while opening personal emails from individuals in **SMS-style chat bubbles** (with a one-tap toggle to switch anytime and swipe right/left between newer & older emails).
- **Unified Multi-Account Inbox**: Combine Gmail, Outlook/Hotmail, Yahoo, iCloud, Fastmail, and custom IMAP/SMTP addresses into one color-coded **All Inboxes** list with fast parallel/incremental refresh, per-account **Load 500 / Load All** in Settings, per-account **Email Signatures**, **Clear Trash**, and two-way desktop sync (Read, Star, Archive, Trash, Empty Trash).
- **Material 3, True AMOLED Black (`#000000`), & Black Launch Screen**: Pair Material You dynamic color with a pitch-black OLED dark mode toggle and a clean pure-black splash launch screen.

### Privacy & Security
- **Local-First Architecture**: Connects directly from your device to IMAP/SMTP (or Gmail API) with zero third-party mail cloud proxy.
- **Tracker & Spy Pixel Blocking**: Automatically strips 1x1 spy pixels and URL tracking parameters (`utm_*`, `fbclid`, `gclid`, `mc_cid`, `_hsenc`, etc.). Auto-views legitimate inline photos & email images by default, with a Settings toggle to **Hide images unless approved** (per email or per sender).
- **OpenPGP Support (OpenKeychain)**: Detects PGP encrypted & signed messages with one-tap decrypt/verify and compose encryption via OpenKeychain.

### Inbox Triage & Productivity
- **Sender Screener / Gatekeeper**: Optionally hold first-time senders in a dedicated Screener queue to **Approve → Inbox**, **Route → Newsletters**, or **Block Forever**.
- **Customizable Swipe Gestures**: Configure Swipe Right and Swipe Left independently in Settings (Archive, Delete, Snooze, Mark Read/Unread, Flag/Star, or Off).
- **Snooze, Send Later, & Undo Send**: Defer conversations to resurface later, schedule outgoing replies/emails via WorkManager, and set a 5–30s Undo Send cancellation window.
- **One-Tap Unsubscribe & Newsletter Grouping**: Parses `List-Unsubscribe` and RFC 8058 one-click headers for prominent one-tap unsubscribe, plus a dedicated **Newsletters & Feeds** view with optional auto-bundling.

### Smart & Optional AI Tools (Zero Subscription)
- **Thread Summaries & Action Extraction**: Condense threads into bullet points and extract concrete next steps, bill amounts, and booking dates/confirmation codes.
- **Free On-Device Extractor + BYOK**: Works offline with zero API key out of the box, or bring your own API key (Gemini, OpenAI, Claude) or local **Ollama** endpoint directly from your device.

### Android-Native Polish
- **Actionable Push Notifications**: Clean background sync with customizable notification shade actions (Reply, Mark Read, Flag, Delete, Archive), editable quick responses, and configurable polling intervals (no persistent foreground status notification).
- **Scrollable & Customizable Sidebar**: Quickly switch accounts, folders, or open Settings with a scrollable navigation drawer and an Edit button to show or hide menu items.
- **Scrollable Home Screen Widget**: Check your unified inbox and one-tap **Archive (✓)** messages right from your home screen without opening the app.
- **Built-in GitHub Auto-Updater**: Automatically checks `tehred5pade/chicken-mail` releases on startup and daily in the background, then downloads and launches Android's installer in-app with one tap.

## Quick Setup (Android APK)
1. Download **[Chicken-v0.4.2.apk](https://github.com/tehred5pade/chicken-mail/raw/apk-releases/Chicken-v0.4.2.apk)** (or visit the [Releases](https://github.com/tehred5pade/chicken-mail/releases) page) and install it on Android 8.0+.
2. Tap **Connect your first email**.
3. **For Gmail** (no Google Cloud setup required):
   - Leave **Gmail (App Password)** selected (`imap.gmail.com:993` / `smtp.gmail.com:465`).
   - Tap **Open Google App Passwords** (requires 2-Step Verification on your Google account), create a 16-character App Password, paste it into Chicken, and tap **Verify & Add to Unified Inbox**.
4. **For Outlook, Yahoo, iCloud, Fastmail, or custom IMAP**: type your email address (common providers auto-fill server settings) and enter your password or app password.

## Build from Source & F-Droid FOSS Flavor
Chicken provides two Gradle product flavors:
- **`foss`** (for F-Droid): 100% pure open-source build with zero proprietary Google Play Services, zero `REQUEST_INSTALL_PACKAGES` permission, and no in-app self-updater.
- **`github`** (for direct GitHub releases): includes the built-in GitHub Releases auto-updater.

```bash
# Run unit tests & build pure FOSS release APK (F-Droid)
./gradlew testFossDebugUnitTest assembleFossRelease

# Build GitHub direct-release APK
./gradlew testGithubDebugUnitTest assembleGithubRelease
```

## License
Licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE).
