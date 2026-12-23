package dev.patchbay.core.lock

/** When the app asks for the fingerprint, face or PIN again. The owner's choice; [ONE_MINUTE] until they make one (ADR 0021). */
public enum class LockAfter(public val label: String, internal val awayMs: Long) {
    ONE_MINUTE("After 1 minute", 60_000),
    FIFTEEN_MINUTES("After 15 minutes", 15 * 60_000),
    ONE_HOUR("After 1 hour", 60 * 60_000),

    /** Lights and the rest open without asking; settings and cameras still ask, after a minute away. */
    SENSITIVE_ONLY("Only for settings and cameras", 60_000),
    ;

    public companion object {
        public const val SETTING: String = "lock.after"
        public fun fromName(name: String?): LockAfter = entries.firstOrNull { it.name == name } ?: ONE_MINUTE
    }
}
