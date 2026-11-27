package com.famlink.auth

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

/**
 * Firebase Anonymous Auth gives this install a random, stable user id (uid) with no email or
 * phone number. Firestore rules use it to know "who is asking". The uid is NOT the identity
 * we trust for encryption: that's the X25519 key exchanged in person.
 */
class AuthManager {
    private val auth get() = FirebaseAuth.getInstance()

    val uid: String? get() = auth.currentUser?.uid

    suspend fun ensureSignedIn(): String =
        uid ?: auth.signInAnonymously().await().user?.uid ?: error("Anonymous sign-in failed")

    /** Short-lived signed token proving our uid to the push Worker. */
    suspend fun idToken(): String =
        auth.currentUser?.getIdToken(false)?.await()?.token ?: error("Not signed in")
}
