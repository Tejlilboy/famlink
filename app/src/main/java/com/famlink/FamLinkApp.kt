package com.famlink

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import com.famlink.push.Notifications
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class FamLinkApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.USE_EMULATOR) {
            // Must happen before anything else touches Firebase.
            FirebaseFirestore.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 8080)
            FirebaseAuth.getInstance().useEmulator(BuildConfig.EMULATOR_HOST, 9099)
        }
        container = AppContainer(this)
        Notifications.createChannel(this)
        // Attach the inbox listener in the foreground, detach it in the background.
        ProcessLifecycleOwner.get().lifecycle.addObserver(container.inboxSync)
        container.onAppStart()
    }
}
