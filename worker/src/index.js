// FamLink push relay (Cloudflare Worker).
//
// POST /notify   Authorization: Bearer <Firebase ID token>   body: {"to": "<recipient uid>"}
//
// 1. Verify the caller's Firebase ID token -> we know the sender's uid.
// 2. Check the recipient trusts the sender (same rule Firestore enforces for the inbox).
// 3. Look up the recipient's FCM token and send a CONTENT-FREE, data-only push: {t: "msg"}.
//    The phone wakes, fetches the encrypted message from Firestore, decrypts it locally.
//
// The Worker never sees message content, names or keys: only "uid A pinged uid B".

import { createRemoteJWKSet, importPKCS8, jwtVerify, SignJWT } from 'jose';

const FIREBASE_JWKS = createRemoteJWKSet(
  new URL('https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com'),
);
const UID_RE = /^[A-Za-z0-9]{1,128}$/;
const SCOPES = 'https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging';

let cachedAccess = null; // { token, exp } - reused across requests on the same isolate

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== 'POST' || url.pathname !== '/notify') return json(404, { error: 'not found' });

    // The Firebase project comes from the service-account secret itself, so no project ID
    // needs to live in the repo. FIREBASE_PROJECT_ID can still override it if set.
    const projectId = env.FIREBASE_PROJECT_ID || serviceAccount(env).project_id;
    try {
      // 1. Who is calling?
      const header = request.headers.get('Authorization') || '';
      if (!header.startsWith('Bearer ')) return json(401, { error: 'missing token' });
      let from;
      try {
        const { payload } = await jwtVerify(header.slice(7), FIREBASE_JWKS, {
          issuer: `https://securetoken.google.com/${projectId}`,
          audience: projectId,
        });
        from = payload.sub;
      } catch {
        return json(401, { error: 'bad token' });
      }

      // 2. Who to?
      let body;
      try { body = await request.json(); } catch { return json(400, { error: 'bad json' }); }
      const to = body && body.to;
      if (!UID_RE.test(from || '') || !UID_RE.test(to || '') || from === to) {
        return json(400, { error: 'bad uid' });
      }

      const access = await googleAccessToken(env);

      // 3. Trusted? (1 Firestore read)
      const trusted = await firestoreGet(projectId, access, `users/${to}/trusted/${from}`);
      if (!trusted) return json(403, { error: 'not trusted' });

      // 4. Where to send? (1 Firestore read)
      const user = await firestoreGet(projectId, access, `users/${to}`);
      const fcmToken = user && user.fields && user.fields.fcmToken && user.fields.fcmToken.stringValue;
      if (!fcmToken) return json(202, { sent: false, reason: 'no device token' });

      // 5. Send the wake-up push.
      const res = await fetch(`https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${access}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({
          message: {
            token: fcmToken,
            data: { t: 'msg' },
            android: { priority: 'HIGH', ttl: '86400s', collapse_key: 'msg' },
          },
        }),
      });
      if (res.status === 404) return json(202, { sent: false, reason: 'device token expired' });
      if (!res.ok) {
        console.log('fcm error', res.status);
        return json(502, { error: 'push failed' });
      }
      return json(200, { sent: true });
    } catch (e) {
      console.log('notify error', e && e.message);
      return json(500, { error: 'internal' });
    }
  },
};

/** Exchanges the service account key for a 1-hour Google OAuth access token (cached). */
async function googleAccessToken(env) {
  const now = Math.floor(Date.now() / 1000);
  if (cachedAccess && cachedAccess.exp - 120 > now) return cachedAccess.token;

  const sa = serviceAccount(env);
  const key = await importPKCS8(sa.private_key, 'RS256');
  const assertion = await new SignJWT({ scope: SCOPES })
    .setProtectedHeader({ alg: 'RS256', typ: 'JWT', kid: sa.private_key_id })
    .setIssuer(sa.client_email)
    .setSubject(sa.client_email)
    .setAudience('https://oauth2.googleapis.com/token')
    .setIssuedAt(now)
    .setExpirationTime(now + 3600)
    .sign(key);

  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }),
  });
  if (!res.ok) throw new Error(`token exchange failed: ${res.status}`);
  const t = await res.json();
  cachedAccess = { token: t.access_token, exp: now + t.expires_in };
  return t.access_token;
}

async function firestoreGet(projectId, access, path) {
  const res = await fetch(
    `https://firestore.googleapis.com/v1/projects/${projectId}/databases/(default)/documents/${path}`,
    { headers: { Authorization: `Bearer ${access}` } },
  );
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`firestore get failed: ${res.status}`);
  return res.json();
}

function json(status, obj) {
  return new Response(JSON.stringify(obj), { status, headers: { 'Content-Type': 'application/json' } });
}

let cachedSa = null;
function serviceAccount(env) {
  if (!cachedSa) cachedSa = JSON.parse(env.GCP_SERVICE_ACCOUNT);
  return cachedSa;
}
