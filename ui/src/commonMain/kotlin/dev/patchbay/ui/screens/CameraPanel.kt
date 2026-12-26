package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.home.LiveDevice
import dev.patchbay.core.model.Reachability
import dev.patchbay.core.result.PatchbayResult
import dev.patchbay.core.result.errorOrNull
import dev.patchbay.core.result.forPeople
import dev.patchbay.core.result.getOrNull
import dev.patchbay.ui.designsystem.ButtonKind
import dev.patchbay.ui.designsystem.Legend
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Panel
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.SecretOnScreen
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.Tone
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

/**
 * A camera with a local stream: watch it here where the shell provides a player, and where the stream is. The stream
 * address is shown **without** credentials (they stay in the encrypted store) for use in a media player.
 */
@Composable
fun CameraPanel(
    live: LiveDevice,
    onPair: () -> Unit,
    onWatch: suspend () -> PatchbayResult<StreamLease>,
    modifier: Modifier = Modifier,
) {
    SecretOnScreen()
    val c = Patchbay.colors
    val s = live.snapshot
    val player = LocalCameraPlayer.current
    Column(modifier) {
        val (status, tone) = if (live.needsPairing) "Needs login" to Tone.ATTENTION else reachStatus(s) { "Stream up" to Tone.ACTIVE }
        DeviceHeader(live.device.name, listOf(live.device.vendor, live.address), status, tone)
        VSpace(Space.l)
        if (live.needsPairing) {
            PText("Enter the RTSP username and password you set for this camera in its own app.", Patchbay.type.body, c.textSecondary)
            VSpace(Space.s)
            PButton("Enter login", onPair, kind = ButtonKind.PRIMARY)
        } else {
            if (player != null && s?.reachability == Reachability.ONLINE) {
                Watch("Watch", onWatch)
                VSpace(Space.m)
            }
            Legend("Stream")
            VSpace(Space.xs)
            PText("rtsp://${live.address ?: "?"}/live0", Patchbay.type.mono, c.text)
            VSpace(Space.xs)
            PText(
                if (player != null) "Watch plays it here over TCP. To use another player, sign in with the camera's RTSP login. " else "Open this in a media player and sign in with the camera's RTSP login. In-app viewing isn't on this platform yet. " +
                    "RTSP is unencrypted on your Wi-Fi, so keep cameras on a network you trust.",
                Patchbay.type.caption, c.textSecondary,
            )
        }
    }
}

/** The button that opens a stream, then the picture with a Stop button. The login-bearing lease lives only while the picture is on screen. */
@Composable
internal fun Watch(label: String, onWatch: suspend () -> PatchbayResult<StreamLease>, atOnce: Boolean = false, onStop: () -> Unit = {}) {
    val player = LocalCameraPlayer.current ?: return
    val scope = rememberCoroutineScope()
    var lease by remember { mutableStateOf<StreamLease?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { lease = null } }
    suspend fun open() {
        val r = onWatch()
        problem = r.errorOrNull()?.forPeople()
        lease = r.getOrNull()
    }
    if (atOnce) LaunchedEffect(Unit) { open() }
    val active = lease
    if (active != null) {
        SecretOnScreen()
        player.Render(active, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        VSpace(Space.s)
        PButton("Stop", { lease = null; onStop() })
    } else {
        PButton(label, { scope.launch { open() } })
    }
    problem?.let {
        VSpace(Space.xs)
        PText(it, Patchbay.type.caption, Patchbay.colors.alarm)
    }
}

/** A printer's own camera, on the printer's page. Behind the same lock as every camera. */
@Composable
internal fun PrintCamera(available: Boolean, onWatch: suspend () -> PatchbayResult<StreamLease>) {
    if (LocalCameraPlayer.current == null) return
    var wanted by remember { mutableStateOf(false) }
    Panel(Modifier.fillMaxWidth(), padding = Space.m) {
        Legend("Camera")
        VSpace(Space.s)
        when {
            !available -> PText("Off for local apps. Switch on “LAN Only Liveview” in the printer's settings to watch here.", Patchbay.type.caption, Patchbay.colors.textSecondary)
            !wanted -> PButton("Watch the print", { wanted = true })
            else -> SensitiveGate { Watch("Watch the print", onWatch, atOnce = true, onStop = { wanted = false }) }
        }
    }
    VSpace(Space.m)
}
