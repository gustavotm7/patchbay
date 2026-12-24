package dev.patchbay.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.patchbay.core.home.LiveHome
import dev.patchbay.core.home.OffTarget
import dev.patchbay.ui.designsystem.PButton
import dev.patchbay.ui.designsystem.PText
import dev.patchbay.ui.designsystem.Patchbay
import dev.patchbay.ui.designsystem.Space
import dev.patchbay.ui.designsystem.VSpace
import kotlinx.coroutines.launch

/** "Turn off in…" for one device or a room's lights: three choices, then when it will happen and a way out. */
@Composable
internal fun OffTimer(live: LiveHome, target: OffTarget) {
    val timers by live.offTimers.collectAsState()
    val scope = LocalNotices.current.scope
    val at = timers[target]
    Column {
        if (at == null) {
            PText("Turn off in", Patchbay.type.bodyStrong)
            VSpace(Space.xs)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                for (m in listOf(15, 30, 60)) PButton("$m min", { scope.launch { live.setOffTimer(target, m) } }, Modifier.weight(1f))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    PText(live.timeLabel(at).takeIf { it.isNotEmpty() }?.let { "Turns off ${it.replaceFirstChar { ch -> ch.lowercase() }}" } ?: "Turns off by itself", Patchbay.type.bodyStrong)
                    PText("Works ${whileRunning()}.", Patchbay.type.caption, Patchbay.colors.textSecondary)
                }
                PButton("Cancel timer", { scope.launch { live.setOffTimer(target, null) } })
            }
        }
    }
}
