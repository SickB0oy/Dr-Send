package fr.gardefou

import java.text.Normalizer

class TypingStats {
    var keys = 0
    var backspaces = 0
    fun reset() { keys = 0; backspaces = 0 }
    val errorRatio: Double get() = if (keys == 0) 0.0 else backspaces.toDouble() / keys
}

/** Décide si un message doit être mis de côté. Renvoie la raison, ou null si OK. */
object MessageFilter {
    private val diacritics = Regex("\\p{Mn}+")
    private val repeated = Regex("(.)\\1{2,}")   // "manqueeeee" -> "manque"
    private val spaces = Regex("\\s+")

    fun normalize(s: String): String {
        var t = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        t = diacritics.replace(t, "")
        t = t.replace('’', '\'').replace('-', ' ')
        t = repeated.replace(t, "\$1")
        return spaces.replace(t, " ")
    }

    fun check(text: String, stats: TypingStats, keywords: List<String>, hour: Int): String? {
        val t = normalize(text)

        keywords.firstOrNull { kw ->
            val k = normalize(kw).trim()
            k.isNotEmpty() && t.contains(k)
        }?.let { return "Sujet sensible : « $it »" }

        if (stats.keys >= 25 && stats.errorRatio > 0.35) {
            return "Frappe très hésitante (${(stats.errorRatio * 100).toInt()} % de corrections)"
        }

        if (hour in 2..5 && text.length > 140) {
            return "Gros pavé à $hour h du matin"
        }
        return null
    }
}
