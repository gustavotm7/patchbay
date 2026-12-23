package dev.patchbay.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.View
import android.widget.RemoteViews
import dev.patchbay.core.home.Shortcut
import dev.patchbay.core.result.PatchbayResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The owner's shortcuts outside the app (ADR 0021): a home screen widget with up to four, and a Quick Settings tile for the first. They run only
 * what [dev.patchbay.core.home.LiveHome.runShortcut] accepts, which is what the owner picked in Settings; the intents are explicit, immutable and to a
 * receiver nobody else can call. Nothing here runs by itself.
 */
class ShortcutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra(KEY) ?: return
        val app = context.applicationContext as PatchbayApplication
        if (app.deviceLocked()) return
        val pending = goAsync()
        app.background.launch {
            try {
                ShortcutWidget.show(app, "Working…")
                // Android gives a receiver about ten seconds.
                val said = withTimeoutOrNull(8_500) { app.services.home.runShortcut(key) }
                ShortcutWidget.show(
                    app,
                    when (said) {
                        null -> "No answer"
                        is PatchbayResult.Ok -> said.value
                        is PatchbayResult.Err -> said.error.message
                    },
                )
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val KEY = "key"
        fun intent(context: Context, slot: Int, key: String): PendingIntent = PendingIntent.getBroadcast(
            context, 100 + slot, Intent(context, ShortcutReceiver::class.java).putExtra(KEY, key), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

class ShortcutWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = show(context.applicationContext as PatchbayApplication, null)

    companion object {
        private val SLOTS = listOf(R.id.slot1, R.id.slot2, R.id.slot3, R.id.slot4)

        /** Draws every copy of the widget: the shortcuts, and [note] under them (what the last tap did). */
        fun show(app: PatchbayApplication, note: String?) {
            val manager = AppWidgetManager.getInstance(app) ?: return
            val me = ComponentName(app, ShortcutWidget::class.java)
            if (manager.getAppWidgetIds(me).isEmpty()) return
            // While the phone is locked the storage can't be opened, so the names aren't known yet.
            val locked = app.deviceLocked()
            val shortcuts = if (locked) emptyList() else app.services.home.shortcuts.value
            val views = RemoteViews(app.packageName, R.layout.widget)
            SLOTS.forEachIndexed { i, slot ->
                val s = shortcuts.getOrNull(i)
                views.setViewVisibility(slot, if (s == null) View.GONE else View.VISIBLE)
                if (s != null) {
                    views.setTextViewText(slot, s.label)
                    views.setOnClickPendingIntent(slot, ShortcutReceiver.intent(app, i, s.key))
                }
            }
            views.setTextViewText(R.id.note, note ?: if (locked) "Tap to load" else if (shortcuts.isEmpty()) "Open Patchbay to choose" else "")
            views.setViewVisibility(R.id.note, if (note != null || shortcuts.isEmpty()) View.VISIBLE else View.GONE)
            views.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(app, 99, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            manager.updateAppWidget(me, views)
        }
    }
}

/** The first shortcut in Quick Settings. On the lock screen it asks to unlock the phone first. */
class ShortcutTile : TileService() {
    private var scope: CoroutineScope? = null
    private var running: Job? = null

    override fun onStartListening() {
        val app = application as PatchbayApplication
        if (app.deviceLocked()) return draw(null, null)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s -> s.launch { app.services.home.shortcuts.collect { if (running?.isActive != true) draw(it.firstOrNull(), null) } } }
    }

    override fun onStopListening() { scope?.cancel(); scope = null }

    override fun onClick() { if (isLocked) unlockAndRun(::run) else run() }

    private fun run() {
        val app = application as PatchbayApplication
        val first = app.services.home.shortcuts.value.firstOrNull() ?: return draw(null, "Choose one in Patchbay")
        draw(first, "Working…")
        running = app.background.launch {
            val said = when (val r = app.services.home.runShortcut(first.key)) { is PatchbayResult.Ok -> "Done"; is PatchbayResult.Err -> r.error.message }
            launch(Dispatchers.Main) { draw(app.services.home.shortcuts.value.firstOrNull(), said) }
        }
    }

    private fun draw(s: Shortcut?, note: String?) {
        val tile = qsTile ?: return
        tile.label = s?.label ?: "Patchbay"
        tile.subtitle = note ?: if (s == null) "Not set up" else (s as? Shortcut.Switch)?.on?.let { if (it) "On" else "Off" }
        tile.state = if ((s as? Shortcut.Switch)?.on == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
