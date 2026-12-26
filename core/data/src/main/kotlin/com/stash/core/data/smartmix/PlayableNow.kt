package com.stash.core.data.smartmix

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.stash.core.data.prefs.StreamingPreference
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** What can play right now: anything, or only what is on the phone. */
@Singleton
class PlayableNow @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streaming: StreamingPreference,
) {
    /** Whether the listener streams at all: off in Download mode, whatever the connection. */
    suspend fun streams(): Boolean = streaming.current()

    /**
     * True in Download mode, without a connection, and on mobile data when the listener doesn't let it stream: what isn't
     * on the phone would only be skipped, so a mix leaves it out.
     */
    suspend fun onPhoneOnly(): Boolean {
        if (!streaming.current()) return true
        val network = context.getSystemService(ConnectivityManager::class.java)?.let { it.getNetworkCapabilities(it.activeNetwork) }
        val connected = network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        if (!connected) return true
        return network?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true && !streaming.streamOnCellular.first()
    }
}
