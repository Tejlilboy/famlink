package com.famlink.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.famlink.MainActivity
import com.famlink.R

/**
 * Local notifications. The text never includes message content, only who it's from,
 * so nothing private shows on the lock screen.
 */
object Notifications {
    private const val CHANNEL = "messages"
    const val EXTRA_OPEN_CHAT = "open_chat"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "New messages from family"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** [what] = "message", "photo", "voice message" or "location". */
    fun showNewMessage(context: Context, contactUid: String, contactName: String, count: Int, what: String = "message") {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CHAT, contactUid)
        }
        val pending = PendingIntent.getActivity(
            context, contactUid.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (count > 1) "$count new ${what}s from $contactName" else "New $what from $contactName"
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF4FD8EB.toInt())
            .setContentTitle("FamLink")
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        NotificationManagerCompat.from(context).notify(contactUid.hashCode(), n)
    }

    fun cancel(context: Context, contactUid: String) {
        NotificationManagerCompat.from(context).cancel(contactUid.hashCode())
    }
}
