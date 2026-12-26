package dev.patchbay.android

import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.fragment.app.FragmentActivity
import dev.patchbay.core.BuildInfo
import dev.patchbay.simulators.DemoLiveHome
import dev.patchbay.ui.designsystem.FormFactor
import dev.patchbay.ui.designsystem.LocalSecrets
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.PatchbayTheme
import dev.patchbay.ui.designsystem.PatchbayTypefaces
import dev.patchbay.ui.designsystem.Secrets
import dev.patchbay.ui.screens.AppSettings
import dev.patchbay.ui.screens.Appearance
import dev.patchbay.ui.screens.LocalBackHandler
import dev.patchbay.ui.screens.LocalBackupFiles
import dev.patchbay.ui.screens.LocalCameraPlayer
import dev.patchbay.ui.screens.LocalLanAccess
import dev.patchbay.ui.screens.LockGate
import dev.patchbay.ui.screens.PhoneApp

/**
 * Android shell. Services come from [PatchbayApplication] (Bootstrap at process start). Shows live LAN
 * devices plus the demo home, behind the app lock (BiometricPrompt via [AndroidLock]).
 */
class MainActivity : FragmentActivity() {

    private var multicastLock: WifiManager.MulticastLock? = null
    private val backupFiles = AndroidBackupFiles(this) { (application as PatchbayApplication).services.log.warn("backup", it) }
    private val homeNetwork = HomeNetwork(this)

    private val typefaces by lazy {
        PatchbayTypefaces(
            sans = FontFamily(
                Font(R.font.plex_sans_regular, FontWeight.Normal),
                Font(R.font.plex_sans_medium, FontWeight.Medium),
                Font(R.font.plex_sans_semibold, FontWeight.SemiBold),
            ),
            mono = FontFamily(
                Font(R.font.plex_mono_regular, FontWeight.Normal),
                Font(R.font.plex_mono_medium, FontWeight.Medium),
            ),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Blocked from the first frame; the owner may allow screenshots later on, but never of codes and cameras (ADR 0022).
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)

        // The recents thumbnail stays blank whatever that choice is.
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)

        val app = application as PatchbayApplication
        if (app.services.store.setting(WatchService.SETTING) == "true") WatchService.start(this)
        val live = app.services.home
        val cameraPlayer = GuardedPlayer(app.services.netGuard)
        // "Remove animations" in Android settings sets the animator scale to 0.
        val reducedMotion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent {
            var appearance by remember { mutableStateOf(Appearance.fromName(app.services.store.setting("ui.appearance"))) }
            var watching by remember { mutableStateOf(app.services.store.setting(WatchService.SETTING) == "true") }
            var screenshots by remember { mutableStateOf(app.services.store.setting(SCREENSHOTS) == "true") }
            val secrets = remember { Secrets() }
            val secure = !screenshots || secrets.onScreen
            DisposableEffect(secure) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose { }
            }
            val settings = AppSettings(
                appearance = appearance,
                trayMode = watching,
                onTrayMode = { on ->
                    watching = on
                    app.services.store.putSetting(WatchService.SETTING, on.toString())
                    if (on) { requestNotificationsIfNeeded(); WatchService.start(this@MainActivity) } else WatchService.stop(this@MainActivity)
                },
                backgroundLabel = "Keep watching in the background",
                backgroundNote = "Runs automations and sends alerts with the screen off. A quiet notification shows it is on. After restarting the phone, open Patchbay once to start it again.",
                onAppearance = { appearance = it; app.services.store.putSetting("ui.appearance", it.name) },
                onLockNow = { app.lock.lock.lockNow() },
                keyProtection = app.services.keyKind,
                dataLocation = "On this phone, private to Patchbay",
                portable = false,
                dataNote = "Uninstalling Patchbay deletes all of it. Make a backup first if you want to keep it.",
                onShare = ::share,
                allowScreenshots = screenshots,
                onAllowScreenshots = { screenshots = it; app.services.store.putSetting(SCREENSHOTS, it.toString()) },
                onAddWidget = ::addWidget,
                onAddTile = if (Build.VERSION.SDK_INT >= 33) ::addTile else null,
                version = BuildInfo.LABEL,
            )
            val palette = appearance.palette(isSystemInDarkTheme())
            // Clock and battery stay readable when the theme chosen here isn't the phone's.
            LaunchedEffect(palette.isDark) {
                val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(if (palette.isDark) 0 else bars, bars)
            }
            PatchbayTheme(palette, typefaces, FormFactor.PHONE, reducedMotion = reducedMotion) {
                // Edge-to-edge is enforced on current Android: keep content clear of the status bar, gesture bar and cutouts.
                Box(Modifier.fillMaxSize().background(Patchbay.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    CompositionLocalProvider(
                        LocalCameraPlayer provides cameraPlayer,
                        LocalSecrets provides secrets,
                        LocalBackupFiles provides backupFiles,
                        LocalLanAccess provides homeNetwork.access,
                        LocalBackHandler provides { enabled, onBack -> BackHandler(enabled, onBack) },
                    ) {
                        LockGate(app.lock) { PhoneApp(live, settings, ::DemoLiveHome) }
                    }
                }
            }
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        homeNetwork.onPermissionAnswer(requestCode)
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        backupFiles.onResult(requestCode, resultCode, data)
    }

    /** Android shows its own dialog for both; where the home screen can't take widgets this way, it says how. */
    private fun addWidget() {
        val manager = AppWidgetManager.getInstance(this)
        if (manager == null || !manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(this, "Hold an empty spot on your home screen, choose Widgets, then Patchbay", Toast.LENGTH_LONG).show()
        } else manager.requestPinAppWidget(ComponentName(this, ShortcutWidget::class.java), null, null)
    }

    @RequiresApi(33)
    private fun addTile() {
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, ShortcutTile::class.java), "Patchbay", Icon.createWithResource(this, R.drawable.ic_notification), mainExecutor,
        ) { }
    }

    /** The system's share sheet, for text the person asked to send (the diagnostics report). */
    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Patchbay report").putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, "Share report"))
    }

    /** Android 13+: alerts need the notification permission. Refusing only silences alerts; watching still works. */
    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(PERMISSION_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        requestPermissions(arrayOf(PERMISSION_NOTIFICATIONS), 2)
    }

    // Multicast (discovery) only while the app is visible. Holding the lock costs battery.
    override fun onStart() {
        super.onStart()
        homeNetwork.start()
        (application as PatchbayApplication).services.home.setInFront(true)
        (application as PatchbayApplication).lock.let { it.attach(this); it.lock.onForeground() }
        val wifi = applicationContext.getSystemService(WifiManager::class.java) ?: return
        multicastLock = wifi.createMulticastLock("patchbay-discovery").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStop() {
        (application as PatchbayApplication).services.home.setInFront(false)
        (application as PatchbayApplication).lock.let { it.lock.onBackground(); it.detach(this) }
        multicastLock?.release()
        multicastLock = null
        super.onStop()
    }

    private companion object {
        const val SCREENSHOTS = "ui.screenshots"
        const val PERMISSION_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
    }

}
