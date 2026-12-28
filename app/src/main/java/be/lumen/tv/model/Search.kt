package be.lumen.tv.model

import java.text.Normalizer
import java.util.Locale

/**
 * Recherche plein texte de Lumen (apps, entrées HDMI, réglages, contenus) : sans accents ni casse,
 * les débuts de mot comptent plus que le milieu.
 */
object SearchText {
    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[^\\p{L}\\p{N}]+")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase(Locale.ROOT).trim()

    /**
     * Note d'un champ pour [query] : 4 = identique, 3 = commence par, 2 = un mot commence par,
     * 1 = contient, 0 = rien. Une requête de plusieurs mots exige que chaque mot soit trouvé.
     */
    fun score(query: String, field: String): Int {
        val q = normalize(query)
        val f = normalize(field)
        if (q.isEmpty() || f.isEmpty()) return 0
        if (f == q) return 4
        if (f.startsWith(q)) return 3
        val words = f.split(separators).filter { it.isNotEmpty() }
        if (words.any { it.startsWith(q) }) return 2
        if (f.contains(q)) return 1
        val parts = q.split(separators).filter { it.isNotEmpty() }
        if (parts.size > 1 && parts.all { p -> words.any { it.startsWith(p) } }) return 2
        return 0
    }

    /** Meilleure note parmi plusieurs champs (nom, catégorie, mots-clés…). */
    fun bestScore(query: String, fields: List<String>): Int = fields.maxOfOrNull { score(query, it) } ?: 0
}

/** Filtre et trie une liste pour la recherche : les meilleures notes d'abord, puis l'ordre d'origine. */
fun <T> List<T>.searchBy(query: String, limit: Int = Int.MAX_VALUE, fields: (T) -> List<String>): List<T> {
    if (SearchText.normalize(query).isEmpty()) return emptyList()
    return mapIndexedNotNull { index, item ->
        val s = SearchText.bestScore(query, fields(item))
        if (s > 0) Triple(item, s, index) else null
    }
        .sortedWith(compareByDescending<Triple<T, Int, Int>> { it.second }.thenBy { it.third })
        .take(limit)
        .map { it.first }
}
