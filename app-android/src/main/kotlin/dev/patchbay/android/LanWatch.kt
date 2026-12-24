package dev.patchbay.android

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the phone is on Wi-Fi or Ethernet at all, for as long as the app's process lives: Patchbay stops asking and announcing when it isn't, also while it
 * watches in the background (ADR 0023). Only the kind of network is looked at, never its name (that would need location access).
 */
class LanWatch(context: Context, private val onChange: (Boolean) -> Unit) {
    /** Assumed until Android has had a moment to say otherwise. */
    var onLan: Boolean by mutableStateOf(true)
        private set
    private val networks = mutableSetOf<Network>()
    private val main = Handler(Looper.getMainLooper())

    // Moving between two Wi-Fi points loses one network just before the other arrives; that is not leaving home.
    private val settle = Runnable { set(networks.isNotEmpty()) }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { main.post { networks += network; main.removeCallbacks(settle); set(true) } }
        override fun onLost(network: Network) { main.post { networks -= network; later() } }
    }

    init {
        val wifiOrEthernet = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build()
        (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).registerNetworkCallback(wifiOrEthernet, callback)
        later()
    }

    private fun later() {
        main.removeCallbacks(settle)
        main.postDelayed(settle, SETTLE_MS)
    }

    private fun set(now: Boolean) {
        if (now == onLan) return
        onLan = now
        onChange(now)
    }

    private companion object { const val SETTLE_MS = 2_000L }
}
