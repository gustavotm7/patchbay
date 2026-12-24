package dev.patchbay.android

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.patchbay.ui.screens.LanAccess
import dev.patchbay.ui.screens.LanStatus

/**
 * Whether this phone can reach the home network: Android 17's local network permission, and being on Wi-Fi or Ethernet at all ([LanWatch]). The
 * permission is asked for when the person taps "Find my devices", not at launch.
 */
class HomeNetwork(private val activity: Activity) {
    private var granted by mutableStateOf(Build.VERSION.SDK_INT < 37) // read for real in start(): the activity has no context yet while it is constructed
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
                !(activity.application as PatchbayApplication).lan.onLan -> LanStatus.NO_NETWORK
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

    /** The permission may have changed in Settings while the app was away. */
    fun start() {
        granted = hasPermission()
    }

    private fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < 37 || activity.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
        const val REQUEST = 1
        const val NO_DIALOG_MS = 400L
    }
}
