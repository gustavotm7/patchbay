package dev.patchbay.core.result

private val TECHNICAL = Regex("Exception|^TLS |:\\d{2,5}\\b|protocol violation", RegexOption.IGNORE_CASE)

/**
 * What to say on screen. Messages written as sentences are shown as they are; the short technical ones, which are for the log and the diagnostics report ("mqtt read failed: EOFException"),
 * become advice. Nothing is hidden: the report still has the original.
 */
public fun PatchbayError.forPeople(): String {
    val first = message.firstOrNull() ?: return "That didn't work."
    if (this is PatchbayError.NetGuardDenied) return "That address isn't in your home network, and Patchbay never goes anywhere else."
    val technical = TECHNICAL.containsMatchIn(message)
    if (!first.isLowerCase() && !technical) return message
    return when (this) {
        is PatchbayError.Unreachable, is PatchbayError.Timeout -> "No answer. Check that it is switched on and on this Wi-Fi."
        is PatchbayError.ProtocolViolation -> "It answered with something Patchbay doesn't understand. A report (Settings, Something not working?) shows what."
        else -> if (technical) "That didn't work. A report (Settings, Something not working?) shows why." else message.replaceFirstChar(Char::uppercase).let { if (it.last().isLetterOrDigit()) "$it." else it }
    }
}
