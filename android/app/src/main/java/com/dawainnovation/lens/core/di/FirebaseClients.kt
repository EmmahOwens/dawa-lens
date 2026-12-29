package com.dawainnovation.lens.core.di

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.firestore
import com.google.firebase.firestore.firestoreSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Crash-safe holder for optional Firebase services.
 *
 * When a release APK is accidentally built without `google-services.json`,
 * `FirebaseInitProvider` leaves the default [FirebaseApp] uninitialized and direct
 * calls to `Firebase.auth` / `Firebase.firestore` throw [IllegalStateException]
 * inside Hilt injection before `MainActivity` can render frame 0. This wrapper
 * initializes lazily and degrades cleanly to offline/local-only mode instead.
 */
@Singleton
class FirebaseClients @Inject constructor(
    @ApplicationContext context: Context,
) {
    val isAvailable: Boolean
    val auth: FirebaseAuth?
    val firestore: FirebaseFirestore?

    init {
        val initialized = runCatching {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        }.getOrDefault(false)
        isAvailable = initialized

        if (initialized) {
            auth = runCatching { Firebase.auth }
                .onFailure { Log.w(TAG, "FirebaseAuth unavailable: ${it.message}") }
                .getOrNull()
            firestore = runCatching {
                Firebase.firestore.apply {
                    runCatching {
                        firestoreSettings = firestoreSettings {
                            setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "FirebaseFirestore unavailable: ${it.message}") }
                .getOrNull()
        } else {
            Log.w(TAG, "FirebaseApp is not initialized (missing google-services.json?); running in local-only mode.")
            auth = null
            firestore = null
        }
    }

    private companion object {
        const val TAG = "FirebaseClients"
    }
}
