package dev.patchbay.windows

import dev.patchbay.ui.screens.BackupFiles
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Backups as files, through the system's own save and open windows. The text is encrypted before it gets here. */
class DesktopBackupFiles(private val window: Frame) : BackupFiles {
    override fun save(text: String, done: (Boolean) -> Unit) {
        val name = "patchbay_backup_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".txt"
        val to = ask("Save the backup", FileDialog.SAVE, name) ?: return
        done(try { to.writeText(text); true } catch (e: IOException) { false })
    }

    override fun open(got: (String?) -> Unit) {
        val from = ask("Choose the backup", FileDialog.LOAD, null) ?: return
        got(try { if (from.length() > MAX_BYTES) null else from.readText() } catch (e: IOException) { null })
    }

    private fun ask(title: String, mode: Int, name: String?): File? {
        val d = FileDialog(window, title, mode)
        if (name != null) d.file = name
        d.isVisible = true // returns when a file was chosen or the window was closed
        return d.file?.let { File(d.directory, it) }
    }

    /** Patchbay starts no programs, itself included. */
    override val restart: (() -> Unit)? = null

    private companion object { const val MAX_BYTES = 6L * 1024 * 1024 }
}
