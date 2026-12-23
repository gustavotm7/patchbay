package dev.patchbay.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Whether a code, a password, a pairing or a camera is on screen. The Android shell blocks screenshots while [onScreen] is true, even if the owner
 * allowed them everywhere else (ADR 0022).
 */
class Secrets {
    private var count by mutableIntStateOf(0)
    val onScreen: Boolean get() = count > 0
    internal fun enter() { count++ }
    internal fun leave() { count-- }
}

/** Null where the shell can't block screenshots (Windows). */
val LocalSecrets = staticCompositionLocalOf<Secrets?> { null }

/** Marks what is around it as secret for as long as it is shown. Every [PField] with `secret = true` does this by itself. */
@Composable
fun SecretOnScreen() {
    val secrets = LocalSecrets.current ?: return
    DisposableEffect(secrets) { secrets.enter(); onDispose { secrets.leave() } }
}
