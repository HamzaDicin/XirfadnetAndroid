package com.xirfadnet.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(AndroidJUnit4::class)
class ConnectivityTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    @Test fun `losing the network counts at once, although the phone still names it as the active one`() = runTest {
        val lost: Network = requireNotNull(manager.activeNetwork)
        val internet = ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
        shadowOf(manager).setNetworkCapabilities(lost, internet)
        val connectivity = Connectivity(context, backgroundScope)
        backgroundScope.launch { connectivity.online.collect {} }
        runCurrent()
        assertTrue(connectivity.online.value)
        shadowOf(manager).networkCallbacks.forEach { it.onLost(lost) }
        runCurrent()
        assertFalse(connectivity.online.value)
        shadowOf(manager).networkCallbacks.forEach { it.onAvailable(lost) }
        runCurrent()
        assertTrue(connectivity.online.value)
    }

    @Test fun `a phone that does not let the app watch the network counts as online`() = runTest {
        val refusing = mockk<ConnectivityManager>(relaxed = true) {
            every { registerDefaultNetworkCallback(any()) } throws SecurityException("Package android does not belong to 10123")
        }
        val phone = mockk<Context> { every { getSystemService(ConnectivityManager::class.java) } returns refusing }
        val connectivity = Connectivity(phone, backgroundScope)
        backgroundScope.launch { connectivity.online.collect {} }
        runCurrent()
        assertTrue(connectivity.online.value)
    }
}
