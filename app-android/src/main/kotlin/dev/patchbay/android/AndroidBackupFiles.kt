package dev.patchbay.android

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import dev.patchbay.ui.screens.BackupFiles
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Backups as files the person places and picks in Android's own file window, which needs no storage permission. The text is encrypted before it gets here.
 * Uses the plain activity results, like [HomeNetwork] and for the same reason.
 */
class AndroidBackupFiles(private val activity: Activity, private val warn: (String) -> Unit) : BackupFiles {
    private var saving: ((Boolean) -> Unit)? = null
    private var opening: ((String?) -> Unit)? = null

    override fun save(text: String, done: (Boolean) -> Unit) {
        saving = done; waitingText = text
        val name = "patchbay_backup_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt"
        if (!ask(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, name), SAVE)) { saving = null; waitingText = null; done(false) }
    }

    override fun open(got: (String?) -> Unit) {
        opening = got
        // Any type: file managers don't agree on what a downloaded .txt is.
        if (!ask(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), OPEN)) { opening = null; got(null) }
    }

    /** False on a phone that has no file window; copying and pasting the backup still works there. */
    @Suppress("DEPRECATION")
    private fun ask(intent: Intent, code: Int): Boolean = try {
        activity.startActivityForResult(intent, code); true
    } catch (e: ActivityNotFoundException) { false }

    /** The activity passes Android's answer on. */
    fun onResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data?.takeIf { resultCode == Activity.RESULT_OK }
        when (requestCode) {
            SAVE -> {
                val text = waitingText.also { waitingText = null }; val done = saving.also { saving = null }
                if (uri == null) return
                val ok = text != null && write(uri, text)
                // Android made the file before Patchbay could fill it. An empty one that looks like a backup is worse than none.
                if (!ok) try { DocumentsContract.deleteDocument(activity.contentResolver, uri) } catch (e: Exception) { warn("an unfinished backup file could not be removed: ${e.javaClass.simpleName}") }
                done?.invoke(ok)
            }
            OPEN -> opening.also { opening = null }?.let { got -> if (uri != null) got(read(uri)) }
        }
    }

    private fun write(uri: Uri, text: String): Boolean = try {
        activity.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
    } catch (e: IOException) { false } catch (e: SecurityException) { false }

    private fun read(uri: Uri): String? = try {
        activity.contentResolver.openInputStream(uri)?.use { s ->
            val bytes = s.readNBytesUpTo(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) null else bytes.toString(Charsets.UTF_8)
        }
    } catch (e: IOException) { null } catch (e: SecurityException) { null }

    private fun InputStream.readNBytesUpTo(max: Int): ByteArray {
        val out = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024)
        while (out.size() < max) { val n = read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) }
        return out.toByteArray()
    }

    /** A new process, so everything reads the restored data. The start is with Android before this one ends. */
    override val restart: () -> Unit = {
        WatchService.stop(activity)
        activity.packageManager.getLaunchIntentForPackage(activity.packageName)?.component?.let { activity.startActivity(Intent.makeRestartActivityTask(it)) }
        Runtime.getRuntime().exit(0)
    }

    private companion object {
        /** The backup while the person picks a place for it. Kept outside the activity, which Android may make anew in the meantime (turning the phone is enough). It is encrypted. */
        @Volatile var waitingText: String? = null

        const val SAVE = 11
        const val OPEN = 12

        /** A little more than the largest backup Patchbay makes (4 MB before it is written as text). */
        const val MAX_BYTES = 6 * 1024 * 1024
    }
}
