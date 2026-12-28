# Chicken — Text-Message Style Unified Email App for Android

**Chicken** is an open-source Material 3 (Material You) Android email client inspired by Gmail's inbox look and feel, designed so clicking any email thread opens it like a **text message conversation**.

## Features
- **Black Silkie Chicken Icon**: Custom adaptive, round, and Android 13+ monochrome launcher & status bar icons.
- **Gmail-Style Material 3 Unified Inbox**: Floating pill search bar, navigation drawer, swipe-to-read/delete gestures with Undo, star/flag toggles, pull-to-refresh, and Material You dynamic color.
- **Unify Multiple Email Accounts**: Combine Gmail, Outlook/Hotmail, Yahoo, iCloud, Fastmail, and custom IMAP/SMTP addresses into one chronological **All Inboxes** list with color-coded account badges.
- **Text-Message Thread Layout**: Incoming and outgoing chat bubbles, date divider pills, automatic HTML/signature/quoted-reply cleanup with an expandable **"Show quoted email"** toggle, and an SMS-style bottom reply bar.
- **Customizable Push Notifications & Quick Responses**:
  - **Instant Push via IMAP IDLE (RFC 2177)** with 10-minute `NOOP` keep-alive heartbeat and automatic Wi-Fi/cellular reconnect—no third-party cloud server required.
  - Configurable refresh intervals in Settings: **Instant Push (IMAP IDLE)**, **15 min**, **30 min**, **1 hour**, **2 hours**, **4 hours**, or **Manual only**.
  - Pick and reorder up to 3 notification shade action buttons: **Reply**, **Mark Read**, **Flag**, **Delete**, and **Archive**.
  - **Editable Quick Responses** in Settings—shown both as Android notification Direct Reply chips and above the chat thread composer.

## Quick Setup (Android APK)
1. Download **[Chicken-v0.1.apk](https://github.com/tehred5pade/chicken-mail/raw/apk-releases/Chicken-v0.1.apk)** (or visit the [Releases](https://github.com/tehred5pade/chicken-mail/releases/tag/v0.1) page) and install it on Android 8.0+.
2. Tap **Connect your first email**.
3. **For Gmail** (no Google Cloud setup required):
   - Leave **Gmail (App Password)** selected (`imap.gmail.com:993` / `smtp.gmail.com:465`).
   - Tap **Open Google App Passwords** (requires 2-Step Verification on your Google account), create a 16-character App Password, paste it into Chicken, and tap **Verify & Add to Unified Inbox**.
4. **For Outlook, Yahoo, iCloud, Fastmail, or custom IMAP**: type your email address (common providers auto-fill server settings) and enter your password or app password.

## Build from Source
```bash
./gradlew testDebugUnitTest assembleDebug
```

### Optional: Building with Gmail OAuth 2.0 (PKCE)
If you want to distribute a custom build with Google OAuth 2.0 instead of App Passwords, pass your Android OAuth Client ID at build time:
```bash
./gradlew assembleRelease -PCHICKEN_GMAIL_CLIENT_ID=YOUR_CLIENT_ID.apps.googleusercontent.com
```
