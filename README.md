# FamLink

A private, end-to-end encrypted messenger for Android, built for a family rather than for the public.

There's no sign-up, no phone number, no usernames and no user search. You can only message someone you've paired with **in person** by scanning their QR code. Firebase relays and stores only ciphertext, and it deletes each message once it's been delivered.

![Platform](https://img.shields.io/badge/platform-Android%208.0%2B-3DDC84)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)
![Crypto](https://img.shields.io/badge/crypto-libsodium-4FD8EB)
![License](https://img.shields.io/badge/license-MIT-blue)

---

## Features

- **End-to-end encrypted** text, photos, voice notes, reactions and receipts (X25519 + XSalsa20-Poly1305 via libsodium)
- **In-person pairing**: scan a QR code, or use a single-use `FAM-XXXX-XXXX` code that expires after 5 minutes
- **Safety numbers** to verify a contact's key and detect a man-in-the-middle
- **Photos**: resized, EXIF/GPS stripped and encrypted before upload
- **Voice notes**: up to 60 s, AAC, encrypted
- **Share location once**: sends a single encrypted location, with no live tracking
- **Reactions** and **delivered / read** ticks
- **Content-free push notifications**: the push only says "you have mail", and the phone builds the notification text locally
- **No SIM or phone number needed**, so it works on Wi-Fi-only tablets
- **Dark, modern Compose UI** with large touch targets

## How it works

```
 Phone A                      Firebase (Firestore)                    Phone B
 private key  ── encrypt ──►  ciphertext only, deleted  ── fetch ──►  private key
 (Keystore)                   after delivery                          (Keystore)
                                     │
                     Cloudflare Worker ──► FCM "wake up" push (no content)
```

1. On first launch, each device generates an **X25519 keypair**. The private key never leaves the device and is wrapped with an AES key held by the **Android Keystore**.
2. Devices **pair in person** by exchanging public keys over QR codes. Each side saves the other as a trusted contact.
3. Messages are encrypted on the device with `crypto_box` and written to the recipient's Firestore inbox. **Firestore security rules** only accept writes from senders the recipient trusts.
4. A small **Cloudflare Worker** checks the sender's Firebase ID token and the trust relationship, then sends a data-only FCM push. This keeps Firebase on the free Spark plan, with no Cloud Functions needed.
5. The recipient downloads the message, decrypts it, stores it in a local **Room** database, and deletes it from Firestore.

For the full explanation of the crypto, networking and costs, see [docs/PHASE1.md](docs/PHASE1.md).

## Tech stack

| Layer | Choice |
|---|---|
| App | Kotlin, Jetpack Compose, Room |
| Encryption | [libsodium](https://doc.libsodium.org/) via [Lazysodium](https://github.com/terl/lazysodium-android) |
| Relay / storage | Firebase Firestore |
| Identity | Firebase Anonymous Auth + device keypair |
| Push | Firebase Cloud Messaging, sent from a Cloudflare Worker |
| QR codes | ZXing (generate), ML Kit + CameraX (scan) |

## Project structure

```
app/src/main/java/com/famlink/
├── crypto/     key generation, Keystore wrapping, encrypt/decrypt, safety numbers
├── pairing/    QR generate/scan, pairing codes, contact trust
├── chat/       chat repository, inbox sync, photos, voice, location
├── push/       FCM token sync, notifications, push sender
├── data/       Room entities/DAOs, Firestore paths, profile
└── ui/         Compose screens, components, theme
firebase/       Firestore security rules + emulator tests
worker/         Cloudflare Worker that sends content-free FCM pushes
docs/           setup guide, architecture and feature notes
```

## Getting started

### Prerequisites

- Android Studio (latest stable), or JDK 21 + Android SDK (platform 37)
- A Firebase project (free Spark plan)
- A Cloudflare account (free Workers plan)
- Node.js, for the Firebase CLI, rules tests and Wrangler

### Setup

1. **Clone** the repo.
2. **Firebase**: create a project with Android package `com.famlink`. Enable **Anonymous Auth**, **Firestore** and **Cloud Messaging**.
3. Download `google-services.json` into `app/`. It is git-ignored, so **don't commit it**.
4. Copy `.firebaserc.example` to `.firebaserc`, put in your project ID (or run `firebase use --add`), then deploy the rules:
   ```bash
   firebase deploy --only firestore:rules
   ```
5. **Push relay**: deploy the Worker by following [worker/README.md](worker/README.md). It reads your project ID from its service-account secret, so there's nothing to edit.
6. Copy `local.properties.example` to `local.properties` and set `famlink.notifyUrl` to your Worker URL.
7. **Build and install**:
   ```bash
   ./gradlew assembleDebug
   adb install app/build/outputs/apk/debug/app-debug.apk
   ```

The step-by-step walkthrough and a two-device test plan are in [docs/PHASE1.md](docs/PHASE1.md). Testing steps for photos, voice, location, reactions and receipts are in [docs/FEATURES.md](docs/FEATURES.md).

### Running the security rules tests

The tests run against the local Firestore emulator, so they don't use any real quota:

```bash
cd firebase/tests
npm install
npm test
```

## Security

- The server stores and relays **only ciphertext**. Names, text, photos, voice and locations are all encrypted on the device.
- **Firestore rules** mean you can only read your own inbox, only trusted contacts can write to it, and users can't be listed or discovered.
- **Private keys never leave the device** and are protected by the Android Keystore. Cloud backup is disabled.
- **Known limits:**
  - There's no forward secrecy yet (a Double Ratchet is on the roadmap).
  - Metadata stays visible to the server: who messages whom, when, and roughly how big each message is.
  - Contacts paired by code should be verified by comparing safety numbers.

Firebase client config (`google-services.json`) and service-account keys are **not** in this repo. The service-account key exists only as an encrypted Cloudflare Worker secret.

## Roadmap

- [x] **Phase 1**: encrypted 1:1 text messaging, QR/code pairing, safety numbers, push, security rules + tests
- [x] Photos, voice notes, one-time location, reactions, delivered/read receipts
- [ ] **Phase 2**: voice calls (WebRTC, Cloudflare TURN)
- [ ] **Phase 3**: video calls, family group chat, kid mode
- [ ] **Phase 4**: forward secrecy (Double Ratchet), disappearing messages, backup with a recovery phrase

## Non-goals

- Public accounts, usernames or user search
- Play Store distribution (sideloaded APK only)
- iOS (for now)

## Acknowledgements

- [libsodium](https://libsodium.org) / [Lazysodium](https://github.com/terl/lazysodium-android)
- Fonts: [Inter](https://github.com/rsms/inter), [Space Grotesk](https://github.com/floriankarsten/space-grotesk), [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono), all under the SIL Open Font License (texts in `app/src/main/assets/licenses/`)

## License

Released under the [MIT License](LICENSE). You can use, modify and distribute it freely, including commercially.
