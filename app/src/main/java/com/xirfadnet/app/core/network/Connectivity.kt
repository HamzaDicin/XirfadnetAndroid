package com.xirfadnet.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.xirfadnet.app.data.supabase.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Whether the phone has a network (drives the offline banner, and loads what is missing when the network returns). */
@Singleton
class Connectivity @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @ApplicationScope scope: CoroutineScope,
) {
    val online: StateFlow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            // Only called when no other network takes over. The manager must not be asked here: it may still name the lost one
            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        trySend(manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true)
        val watching = try {
            manager.registerDefaultNetworkCallback(callback)
            true
        } catch (@Suppress("TooGenericExceptionCaught", "SwallowedException") e: RuntimeException) {
            // Some phones refuse: then the app cannot know, and simply tries
            trySend(true)
            false
        }
        awaitClose { if (watching) manager.unregisterNetworkCallback(callback) }
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), true)

    private companion object {
        const val STOP_AFTER_MS = 5_000L
    }
}
