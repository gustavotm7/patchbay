package dev.patchbay.core.home

/** A town the owner can pick as "near home", for sunrise and sunset. */
public data class City(val name: String, val country: String, val latitude: Double, val longitude: Double) {
    public val label: String get() = "$name, $country"
}

/** A bundled list of towns, searched on this device: no lookup service, no location permission. */
public object Cities {
    private class Entry(val city: City, val plain: String)

    private val entries: List<Entry> by lazy {
        val countries = COUNTRY_NAMES.split('|').associate { it.substringBefore('=') to it.substringAfter('=') }
        CITY_ROWS.flatMap { it.lineSequence() }.filter { it.isNotEmpty() }.map { row ->
            val (name, plain, code, lat, lon) = row.split('|')
            Entry(City(name, countries[code] ?: code, lat.toDouble(), lon.toDouble()), plain.ifEmpty { name.lowercase() })
        }
    }

    /** Towns whose name starts with [query] first, then those that contain it, larger ones first. Accents don't matter. */
    public fun search(query: String, limit: Int = 6): List<City> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val hits = entries.filter { q in it.plain || q in it.city.name.lowercase() }
        return hits.sortedByDescending { it.plain.startsWith(q) || it.city.name.lowercase().startsWith(q) }.take(limit).map { it.city }
    }

    internal fun all(): List<City> = entries.map { it.city }
}
