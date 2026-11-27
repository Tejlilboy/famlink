# Photos, voice notes, location, reactions & ticks

All five use the same end-to-end encryption as text. Firestore only ever sees ciphertext.

## How they travel

| Feature | What's sent | Where | Push? |
|---|---|---|---|
| Photo | Resized to ≤1600 px JPEG (≤700 KB), **EXIF/GPS stripped**, plus a ~1 KB blurred preview | Encrypted file in `inboxes/{them}/media/{id}` + a normal message announcing it, written together in one batch | Yes |
| Voice note | AAC mono 32 kbit/s, max 60 s (~240 KB) | Same as photo | Yes |
| Location | One latitude/longitude + accuracy, when you tap it. **No tracking.** | Normal message | Yes |
| Reaction | `{t:"react", id, r}` (heart, like, haha, star, ok) | Normal message | No |
| Delivered / Read | `{t:"receipt", s:"delivered"\|"read", ids:[…]}`, one per batch | Normal message | No |

Reactions and receipts skip the push to save Worker reads. They arrive the next time the other app opens.
Downloaded photos and voice notes are deleted from Firestore and stored privately inside the app.
"Save to gallery" is a deliberate button in the photo viewer, never automatic.

## Firestore cost (free tier: 50k reads / 20k writes / 20k deletes / 10 GB downloads per day-month)

| Action | Reads | Writes | Deletes |
|---|---|---|---|
| Text or location | ~4 | 1 | 1 |
| Photo or voice note | ~6 | 2 | 2 (+ ~300 KB download) |
| Delivered receipt (per batch received) | ~2 | 1 | 1 |
| Read receipt (per chat opening with unread) | ~2 | 1 | 1 |
| Reaction | ~2 | 1 | 1 |

A text message with both ticks is therefore ~8 reads and 3 writes. That's still thousands of messages a day for free.

## Test on two devices

1. **Update both devices** with the new `FamLink-debug.apk` (install over the old one; chats are kept by a DB migration).
2. **Ticks:** with the tablet's app closed, send from the phone → `SENT`. Tablet gets the notification → (phone shows `DELIVERED` once the phone's app next syncs). Open the chat on the tablet → phone shows **`READ`** in cyan.
3. **Photo:** tap **+ → Photo**, pick one, check the preview → *Send photo*. Tablet shows a blurred preview, then the photo. Tap it → full screen, pinch to zoom, *Save to gallery*.
4. **Voice:** with the text box empty, tap the **mic** (allow microphone), speak, tap **send**. The trash button cancels. Recording stops by itself at 1:00. Tablet: tap play.
5. **Location:** **+ → My location** (allow location), wait for "Send your location…", send. Tablet: tap the card → Google Maps opens at the pin.
6. **Reactions:** long-press any bubble → pick an icon. It shows under the bubble on both devices (after the other app syncs). Tap the same icon again to remove it.
7. **Offline:** aeroplane mode → send a photo → `SENDING`. Turn data back on → it sends.
8. **Firestore console:** while the tablet's app is closed, `inboxes/<tablet uid>/media` shows the photo as an unreadable `Bytes` field. It disappears once the tablet opens the app.
