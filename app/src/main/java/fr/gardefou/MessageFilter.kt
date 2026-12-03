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
    private val repeated = Regex("(.)\\1{2,}")          // "manqueeee" -> "manque"
    private val nonWord = Regex("[^a-z0-9]+")
    private val stretched = Regex("([a-zA-Zàâäéèêëîïôöùûüç])\\1{3,}")
    private val wildPunct = Regex("[!?]{4,}|(\\?!|!\\?){2,}")

    /** Texte → mots séparés par un espace, entouré d'espaces : " tu me manque ". */
    fun normalize(s: String): String {
        var t = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        t = diacritics.replace(t, "")
        t = repeated.replace(t, "\$1")
        t = nonWord.replace(t, " ").trim()
        return " $t "
    }

    /** Une expression : au début d'un mot ; mot entier si moins de 5 lettres. */
    fun matches(normText: String, keyword: String): Boolean {
        val k = normalize(keyword).trim()
        if (k.isEmpty()) return false
        return if (k.replace(" ", "").length < 5) normText.contains(" $k ") else normText.contains(" $k")
    }

    fun check(
        text: String,
        stats: TypingStats,
        enabled: Set<String>,
        custom: List<String>,
        hour: Int,
        recentSends: Int,
    ): String? {
        val t = normalize(text)

        custom.firstOrNull { matches(t, it) }?.let { return "Ton filtre perso : « $it »" }

        for (topic in Filters.topics) {
            if (topic.id !in enabled) continue
            topic.keywords.firstOrNull { matches(t, it) }?.let {
                return "${topic.emoji} ${topic.title} : « $it »"
            }
        }

        if ("burst" in enabled && recentSends >= 5) {
            return "🔁 Déjà $recentSends messages en 10 min. Laisse-lui le temps de répondre."
        }

        if ("caps" in enabled) {
            val letters = text.filter { it.isLetter() }
            if (letters.length >= 12 && letters.count { it.isUpperCase() } >= letters.length * 0.7) {
                return "📢 Tu écris en MAJUSCULES"
            }
        }

        if ("punct" in enabled && wildPunct.containsMatchIn(text)) {
            return "❗ Ponctuation excessive"
        }

        if ("stretch" in enabled && stretched.containsMatchIn(text)) {
            return "🥺 Lettres étirées : ça sent l'émotion"
        }

        if ("typing" in enabled && stats.keys >= 25 && stats.errorRatio > 0.35) {
            return "✍️ Frappe très hésitante (${(stats.errorRatio * 100).toInt()} % de corrections)"
        }

        if ("night" in enabled && hour in 1..5 && text.length > 140) {
            return "🌌 Gros pavé à $hour h du matin"
        }
        return null
    }
}
