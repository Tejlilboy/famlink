package com.famlink.push

import android.util.Log
import com.famlink.BuildConfig
import com.famlink.auth.AuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Asks our Cloudflare Worker to wake the recipient's phone with an FCM push.
 *
 * The push itself carries NO message content, just "you have mail". The recipient's app then
 * fetches the encrypted message from Firestore and decrypts it locally.
 *
 * Debounced per recipient: typing "ok" "see you" "bye" quickly sends ONE push, not three.
 */
class PushSender(private val auth: AuthManager, private val scope: CoroutineScope) {
    private val pending = ConcurrentHashMap<String, Job>()

    fun notify(recipientUid: String) {
        if (BuildConfig.NOTIFY_URL.isBlank() || BuildConfig.USE_EMULATOR) return
        pending.remove(recipientUid)?.cancel()
        pending[recipientUid] = scope.launch(Dispatchers.IO) {
            delay(DEBOUNCE_MS)
            pending.remove(recipientUid)
            send(recipientUid)
        }
    }

    private suspend fun send(recipientUid: String) {
        runCatching {
            val token = auth.idToken()
            val conn = URL(BuildConfig.NOTIFY_URL).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.doOutput = true
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(JSONObject().put("to", recipientUid).toString().toByteArray()) }
                val code = conn.responseCode
                if (code !in 200..299) Log.w(TAG, "notify returned HTTP $code")
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "notify failed: ${it.javaClass.simpleName}") }
    }

    companion object {
        private const val TAG = "PushSender"
        private const val DEBOUNCE_MS = 1500L
    }
}
