package com.collective.app.di

import android.content.Context
import com.collective.app.util.NetworkMonitor
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.messaging.FirebaseMessaging
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Firebase is the app's whole backend: Auth for identity, Firestore for all
 * data. Nothing sits in between - the access rules a REST API used to
 * enforce live in firestore.rules at the repo root.
 *
 * Reference: https://firebase.google.com/docs/firestore/manage-data/enable-offline
 */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * Firestore's on-device persistence is what implements Offline Mode. Every
     * document the app reads is kept locally and served when there's no
     * connection; writes made offline are applied to that local copy at once
     * and uploaded automatically when connectivity returns - queued per
     * signed-in user, and surviving app restarts.
     *
     * Settings must be applied before the instance is first used, which is
     * why this is the only place the app obtains Firestore.
     */
    @Provides
    @Singleton
    fun provideFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance().apply {
        firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
    }

    @Provides
    @Singleton
    fun provideFirebaseMessaging(): FirebaseMessaging = FirebaseMessaging.getInstance()

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor =
        NetworkMonitor(context)
}
