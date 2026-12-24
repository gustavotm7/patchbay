package dev.patchbay.android

import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.ui.PlayerView
import dev.patchbay.core.adapter.StreamLease
import dev.patchbay.core.net.GuardedSocketFactory
import dev.patchbay.core.net.NetGuard
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.screens.CameraPlayer

/**
 * In-app camera playback (ADR 0008). The player never opens its own connection: RTSP runs over the single TCP
 * connection made by a [GuardedSocketFactory] (LAN addresses only, no DNS, no proxy), with media interleaved on it
 * (`setForceUseRtpTcp`) because UDP media sockets could not be guarded. This is the only Android file allowed to
 * name a SocketFactory (tools/check-policy.sh). It makes no sockets itself.
 */
@OptIn(UnstableApi::class)
class GuardedPlayer(private val netGuard: NetGuard) : CameraPlayer {

    @Composable
    override fun Render(lease: StreamLease, modifier: Modifier) {
        val context = LocalContext.current
        var problem by remember(lease) { mutableStateOf<String?>(null) }
        val player = remember(lease) {
            ExoPlayer.Builder(context).build().apply {
                val source = RtspMediaSource.Factory()
                    .setForceUseRtpTcp(true)
                    .setSocketFactory(GuardedSocketFactory(netGuard, lease.pinnedSha256))
                    .createMediaSource(MediaItem.fromUri(lease.url))
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        val ours = generateSequence<Throwable>(error) { it.cause }.filterIsInstance<GuardedSocketFactory.Refused>().firstOrNull()
                        problem = ours?.message ?: "The picture stopped (${error.errorCodeName.lowercase().replace('_', ' ')}). Try again."
                    }
                })
                setMediaSource(source)
                prepare()
                playWhenReady = true
            }
        }
        DisposableEffect(player) { onDispose { player.release() } }
        problem?.let {
            Box(modifier.background(Patchbay.colors.surface), contentAlignment = Alignment.Center) { PText(it, Patchbay.type.body, Patchbay.colors.textSecondary, Modifier.padding(Space.m)) }
            return
        }
        AndroidView(
            factory = { PlayerView(it).apply { useController = false; (videoSurfaceView as? SurfaceView)?.setSecure(true) } },
            update = { it.player = player },
            modifier = modifier,
        )
    }
}
