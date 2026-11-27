# Phase 1: how it works & how to test it

## What got built

| Roadmap item | Where |
|---|---|
| Project setup (Compose, Firebase, Lazysodium) | `build.gradle.kts`, `gradle/libs.versions.toml` |
| Keypair on first launch, stored securely | `crypto/KeyManager.kt`, `crypto/KeystoreWrapper.kt` |
| Display name + avatar picker | `ui/screens/ProfileScreen.kt` |
| QR pairing (show + scan) | `pairing/QrCode.kt`, `pairing/QrScanner.kt`, `ui/screens/AddFamilyScreen.kt` |
| Pairing code fallback + safety number | `pairing/PairingRepository.kt`, `crypto/SafetyNumber.kt`, `ui/screens/ContactScreen.kt` |
| Encrypted 1:1 chat, realtime | `chat/ChatRepository.kt`, `chat/InboxSync.kt`, `ui/screens/ConversationScreen.kt` |
| Push notifications (content hidden) | `push/*`, `worker/` |
| Firestore rules + tests | `firebase/firestore.rules`, `firebase/tests/rules.test.mjs` |

Added since: photos, voice notes, one-off location, reactions and delivered/read ticks. See [FEATURES.md](FEATURES.md).
Still not built: online/typing indicators (a write per keystroke/state change), group chat, kid mode.

## How a message travels

```
 Phone A                                 Firebase                      Tablet B       
 ───────────────                         ────────                      ───────────────
 "pizza?"                                                               
   │ crypto_box(plaintext, her_pk, my_sk)
   ▼
 {from, n=nonce, c=ciphertext, sentAt} ──► inboxes/{her}/messages/{id}
   │                                       (rules: am I in her trusted list?)
   └─► Worker /notify {to: her} ──► FCM ──────────────────────────────► wake up
                                                                         │ fetch inbox (1 read)
                                                                         │ crypto_box_open(c, my_pk, her_sk)
                                                                         │ save to Room
                                                                         └─ delete from Firestore
```

### The crypto, in plain terms
- **Key pair (X25519).** Each device makes a private key (secret) and a public key (safe to share).
  Your public key + my private key produce the same shared secret as my public key + your private key
  (Diffie–Hellman). Nobody watching the public keys can compute that secret.
- **crypto_box** uses that shared secret to encrypt (XSalsa20) and authenticate (Poly1305). If a single
  bit of the ciphertext is changed, or it was made with a different key, decryption fails. So the server
  can neither read nor forge messages.
- **Nonce.** 24 random bytes per message so the same text never encrypts to the same bytes. It isn't
  secret; it travels next to the ciphertext.
- **Private key at rest.** The Android Keystore holds an AES key inside secure hardware that the app can
  use but never read. We encrypt the X25519 private key with it before writing it to disk.
- **Safety number.** The one thing E2E can't protect against on its own is being handed the *wrong public
  key* in the first place (a "man in the middle"). Scanning a QR code in person rules that out. For pairing
  codes, which travel via the server, you compare 30 digits derived from both public keys.

### The networking, in plain terms
- Neither device talks to the other directly; both talk to Firestore over HTTPS. That's why it works across
  houses, Wi-Fi and mobile data without any port forwarding. (Calls in Phase 2 are different: they go
  peer-to-peer and need STUN/TURN to get through home routers' NAT.)
- **Realtime listener** = a long-lived connection where Firestore pushes changes to you. We keep exactly
  one, on your own inbox, and only while the app is on screen.
- **FCM** = Google's always-on channel to every Android phone. When the app is closed, the Worker asks FCM to
  poke the tablet; the tablet wakes for a few seconds, fetches, decrypts, shows "New message from Dad".

## Firebase cost per message (review pass done)

| Step | Reads | Writes | Deletes |
|---|---|---|---|
| Sender writes message | 1 (rule's `exists()` check) | 1 | |
| Worker: trust check + device token | 2 | | |
| Recipient gets it (listener or one-shot fetch) | 1 | | |
| Recipient deletes it after saving locally | | | 1 |
| **Total** | **~4** | **1** | **1** |

Free Spark limits are 50k reads, 20k writes and 20k deletes **per day**, so about 12,000 messages a day.
Things checked to keep it that way:
- One listener per device (own inbox), detached in the background. No per-chat listeners, no polling.
- The inbox only holds *undelivered* messages because they are deleted after delivery, so (re)attaching the
  listener never re-downloads history. Room is the source of truth.
- Every query has `limit(100)`, and the rules **reject** inbox queries without a limit ≤ 100.
- If the app is open when a push arrives, the push handler skips its fetch (the listener already has it).
- Pushes are debounced per recipient: 5 quick messages → 1 push (saves 8 Worker reads).
- The FCM token is only written when it changes.
- Pairing codes are created only when you tap "Create code", not every time you open the screen.
- Typing/online indicators and read receipts are left out for now (each would be a write per event).

## Set up (once)

1. **Firebase console** → create a project → add an Android app with package **`com.famlink`**.
   Download `google-services.json` into `app/` (git-ignored).
2. Enable **Authentication → Anonymous**, **Firestore** (production mode, nearest region) and
   **Cloud Messaging** (on by default).
3. Deploy the rules (needs Node + `npm i -g firebase-tools`):
   ```bash
   firebase login
   firebase use --add            # pick your project
   firebase deploy --only firestore:rules
   ```
4. Deploy the push Worker: see [worker/README.md](../worker/README.md). Put its URL in `local.properties`
   (copy `local.properties.example`).
5. Open the project folder in **Android Studio** → let Gradle sync → Run, or `./gradlew assembleDebug`.
   The app compiles against **Android 17 (API 37.2)**. If Studio says the platform is missing, click the
   *Install* link (or SDK Manager → SDK Platforms → Android 37.2).

## Run the security-rule tests

Needs Java 21+ (the Firestore emulator is a Java program) and Node.
```bash
cd firebase/tests
npm install
npm test
```
You should see every test pass: strangers can't send, nobody can list users or codes, the server
timestamp can't be faked, codes expire after 5 minutes and can only be answered once.

## Test on two real devices

Install the **same debug APK** on both (Run from Android Studio, or
`adb install app/build/outputs/apk/debug/app-debug.apk`, or copy the APK and allow "Install unknown apps").

1. **First launch (both).** Enter a name, pick a colour + picture, tap Continue.
   ✔ You land on *Messages* with "E2E ENCRYPTED · 1 DEVICE" and an empty-state card.
   ✔ Android 13+ asks for notification permission: allow it.
2. **QR pairing.** Phone: *Add family → My code*. Tablet: *Add family → Scan code* (allow camera), point at the phone.
   ✔ Tablet shows the phone's name, "SCANNED IN PERSON" and a safety number → tap *Add*.
   ✔ Tablet says "Now let … scan YOUR code" → *Show my code*. Phone: *Scan code* → scan the tablet → *Add*.
   ✔ Both safety numbers shown during pairing are **identical**. That's the maths working.
3. **Chat, both apps open.** Send from the phone.
   ✔ The bubble shows SENDING, then SENT; it appears on the tablet within about a second.
4. **Push.** Swipe the tablet's app away (or press Home), then send from the phone.
   ✔ Within a few seconds the tablet shows "New message from <name>" with **no message text**.
   ✔ Tapping it opens that conversation.
   If nothing arrives: check `famlink.notifyUrl`, run `npx wrangler tail` while sending, and make sure the
   tablet isn't in battery-saver "Restricted" mode for FamLink.
5. **Different networks.** Put the phone on mobile data and the tablet on home Wi-Fi. Repeat steps 3–4.
6. **Offline send.** Phone in aeroplane mode → send → stays SENDING. Turn data back on → it becomes SENT and is delivered.
7. **One-sided trust.** On a third device (or after *Family → <name> → Remove* on one side), sending shows
   "NOT SENT · TAP TO RETRY", because the rules block anyone the recipient hasn't added.
8. **Pairing code.** On device A: *Add family → My code → Create code*. On B: *Scan code → Enter code instead*,
   type it. Both see a confirm screen with the same safety number. Then compare on *Family → name* and tap
   *The numbers match* to mark verified.
9. **Firestore check.** In the Firebase console, open `inboxes/…/messages` while sending with the recipient's
   app closed: you'll see only `from`, `n`, `c`, `sentAt`, with `c` as unreadable base64. It disappears once the
   recipient opens the app.

## Developing against the emulator (saves quota)

```bash
firebase emulators:start      # Auth :9099, Firestore :8080, UI :4000
```
In `local.properties` set `famlink.useEmulator=true` (Android Emulator uses host `10.0.2.2`). Pushes are
disabled in emulator mode.
