# famlink-push (Cloudflare Worker)

Sends the content-free "you have mail" push. It exists because an app must never contain
credentials that can send FCM messages, and Firebase's free Spark plan can't run Cloud Functions.

## One-time setup

1. **Service account** (Google Cloud console → your Firebase project → IAM & Admin → Service Accounts):
   - Create a service account, e.g. `famlink-push`.
   - Grant it **Cloud Datastore Viewer** (read Firestore) and **Firebase Cloud Messaging API Admin** (send pushes).
     Avoid the default `firebase-adminsdk` account: it can do far more than this.
   - Keys → Add key → JSON. Save it **outside** the repo (it's a password).
2. **Cloudflare**: create a free account at dash.cloudflare.com.
3. Deploy:
   ```bash
   cd worker
   npm install
   npx wrangler login
   npx wrangler secret put GCP_SERVICE_ACCOUNT < /path/to/famlink-push-key.json
   npx wrangler deploy
   ```
   Wrangler prints a URL like `https://famlink-push.<you>.workers.dev`.
4. Put `famlink.notifyUrl=https://famlink-push.<you>.workers.dev/notify` in the app's `local.properties`
   and rebuild.
5. Delete the JSON key file from your Downloads folder once it's stored in Cloudflare.

## Check it

```bash
curl -i -X POST https://famlink-push.<you>.workers.dev/notify
# -> 401 {"error":"missing token"}   (good: it refuses anonymous callers)
npx wrangler tail   # live logs while you send a message from the app
```

## Cost

Free plan: 100k requests/day. Each push costs 2 Firestore reads (trust check + device token).
