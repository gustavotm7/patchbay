package dev.patchbay.android

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.patchbay.ui.screens.LanAccess
import dev.patchbay.ui.screens.LanStatus

/**
 * Whether this phone can reach the home network: Android 17's local network permission, and being on Wi-Fi or Ethernet at all. The permission
 * is asked for when the person taps "Find my devices", not at launch. Only the kind of network is looked at, never its name (that would need
 * location access).
 */
class HomeNetwork(private val activity: Activity) {
    private var granted by mutableStateOf(Build.VERSION.SDK_INT < 37) // read for real in start(): the activity has no context yet while it is constructed
    private var onLan by mutableStateOf(true) // assume yes until Android has had a moment to say otherwise
    private val networks = mutableSetOf<Network>()
    private val main = Handler(Looper.getMainLooper())
    private var onGranted: (() -> Unit)? = null
    private var askedAt = 0L

    /** The activity passes Android's answer on. (Not the newer result API: it crashes with the old Fragment library that androidx.biometric brings.) */
    fun onPermissionAnswer(requestCode: Int) {
        if (requestCode != REQUEST) return
        granted = hasPermission()
        val then = onGranted.also { onGranted = null }
        when {
            granted -> then?.invoke()
            // Refused often enough, Android answers "no" at once without asking. Then only the system's settings page can change it.
            SystemClock.elapsedRealtime() - askedAt < NO_DIALOG_MS && !activity.shouldShowRequestPermissionRationale(PERMISSION) ->
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
        }
    }

    val access: LanAccess
        get() = LanAccess(
            when {
                !granted -> LanStatus.NEEDS_PERMISSION
                !onLan -> LanStatus.NO_NETWORK
                else -> LanStatus.READY
            },
            ::request,
        )

    private fun request(then: () -> Unit) {
        if (granted) return then()
        onGranted = then
        askedAt = SystemClock.elapsedRealtime()
        activity.requestPermissions(arrayOf(PERMISSION), REQUEST)
    }

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { main.post { networks += network; onLan = true } }
        override fun onLost(network: Network) { main.post { networks -= network; onLan = networks.isNotEmpty() } }
    }
    private val settle = Runnable { onLan = networks.isNotEmpty() }

    /** While the app is visible: the permission may have changed in Settings, and Wi-Fi may come and go. */
    fun start() {
        granted = hasPermission()
        networks.clear()
        val wifiOrEthernet = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI).addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET).build()
        connectivity().registerNetworkCallback(wifiOrEthernet, callback)
        main.postDelayed(settle, SETTLE_MS)
    }

    fun stop() {
        main.removeCallbacks(settle)
        connectivity().unregisterNetworkCallback(callback)
    }

    private fun connectivity() = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 37 || activity.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        const val REQUEST = 1
        const val NO_DIALOG_MS = 400L
        const val SETTLE_MS = 1_500L
    }
}
