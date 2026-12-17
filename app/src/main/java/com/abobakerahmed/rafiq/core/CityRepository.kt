package com.abobakerahmed.rafiq.core

import android.content.Context
import java.text.Normalizer
import java.util.TimeZone

data class City(
    val name: String,
    val nameAr: String,
    val latitude: Double,
    val longitude: Double,
    val country: String,
    val timezone: String,
    val population: Int
) {
    fun label(arabic: Boolean): String = if (arabic && nameAr.isNotBlank()) nameAr else name
}

/**
 * The bundled city list: GeoNames cities15000, filtered and compacted, licence CC BY 4.0
 * (attribution is shown in the app next to the picker). Each row carries its IANA timezone.
 */
object CityRepository {

    private const val FILE = "cities.tsv"

    @Volatile
    private var cache: List<City>? = null

    fun all(context: Context): List<City> {
        cache?.let { return it }
        val loaded = try {
            context.assets.open(FILE).bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val p = line.split('\t')
                    if (p.size < 7) return@mapNotNull null
                    val lat = p[2].toDoubleOrNull() ?: return@mapNotNull null
                    val lon = p[3].toDoubleOrNull() ?: return@mapNotNull null
                    City(p[0], p[1], lat, lon, p[4], p[5], p[6].toIntOrNull() ?: 0)
                }.toList()
            }
        } catch (t: Throwable) {
            emptyList()
        }
        cache = loaded
        return loaded
    }

    private fun fold(text: String): String {
        val normalized = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return normalized
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
            .replace('ى', 'ي').replace('ة', 'ه')
            .replace("'", "").replace("-", " ")
            .trim()
    }

    /** Prefix matches first, then substring matches, biggest cities first. */
    fun search(context: Context, query: String, limit: Int = 40): List<City> {
        val q = fold(query)
        // Nothing typed yet: the list opens on the cities themselves, biggest first, so he does
        // not have to guess a letter before anything appears.
        if (q.isEmpty()) return all(context).sortedByDescending { it.population }.take(limit)
        val prefix = ArrayList<City>()
        val contains = ArrayList<City>()
        for (city in all(context)) {
            val latin = fold(city.name)
            val arabic = fold(city.nameAr)
            if (latin.startsWith(q) || arabic.startsWith(q)) prefix.add(city)
            else if (latin.contains(q) || arabic.contains(q)) contains.add(city)
        }
        prefix.sortByDescending { it.population }
        contains.sortByDescending { it.population }
        return (prefix + contains).take(limit)
    }

    fun zone(city: City): TimeZone = TimeZone.getTimeZone(city.timezone)
}
