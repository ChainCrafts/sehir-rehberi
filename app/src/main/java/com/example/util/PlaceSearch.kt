package com.example.util

import com.example.model.Place
import java.text.Normalizer
import java.util.Locale

/** Mekan listesinde büyük/küçük harfe ve Türkçe karakterlere duyarsız metin araması yapar. */
object PlaceSearch {

    private val COMBINING_MARKS = Regex("\\p{Mn}+")
    private val WHITESPACE = Regex("\\s+")

    /** Metni sadeleştirir: "Kültürpark" -> "kulturpark", "Işık" -> "isik". */
    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .replace('ı', 'i')
            .replace('’', '\'')

    /** Arama metnini sadeleştirilmiş kelimelere ayırır; boş metin için boş liste döner. */
    fun toTerms(query: String): List<String> =
        normalize(query).split(WHITESPACE).filter { it.isNotEmpty() }

    /** Tüm kelimeler mekanın adında veya adresinde geçiyorsa eşleşir. */
    fun matches(place: Place, terms: List<String>): Boolean {
        if (terms.isEmpty()) return true
        val haystack = normalize("${place.title}\n${place.address}")
        return terms.all { haystack.contains(it) }
    }
}
