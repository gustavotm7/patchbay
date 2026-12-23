package dev.patchbay.core.home

/**
 * The one rule for names a person types (devices, rooms, scenes, automations, cameras): letters and digits in any language, spaces, and the
 * punctuation people really use ("Anna's lamp", "TV & console", "Bed 2.0"). It must start with a letter or digit, which also keeps an exported
 * name from being read as a spreadsheet formula.
 */
public object Names {
    public const val MAX: Int = 32
    public const val ROOM_MAX: Int = 24
    public const val RULE: String = "Use up to 32 letters, numbers, spaces or simple punctuation (- ' & .), starting with a letter or number"

    private const val PUNCTUATION = " -'’&."
    private val spaces = Regex("\\s+")

    private fun allowed(c: Char): Boolean = c.isLetterOrDigit() || c in PUNCTUATION

    /** The name as it is stored (trimmed, single spaces), or null if it breaks the rule. */
    public fun clean(raw: String, max: Int = MAX): String? =
        raw.trim().replace(spaces, " ").takeIf { it.length in 1..max && it.first().isLetterOrDigit() && it.all(::allowed) }

    /** What a text field keeps while someone is typing: the same characters, cut to length, spaces left alone. */
    public fun typing(raw: String, max: Int = MAX): String = raw.filter(::allowed).take(max)
}
