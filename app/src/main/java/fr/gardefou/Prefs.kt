package fr.gardefou

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HeldMessage(val text: String, val app: String, val time: Long, val reason: String)

/** Tout est stocké localement sur le téléphone. Rien ne part sur Internet. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("gardefou", Context.MODE_PRIVATE)

    /** Heure (ms) de fin du mode soirée. 0 = inactif. */
    var partyUntil: Long
        get() = sp.getLong("party_until", 0L)
        set(v) = sp.edit().putLong("party_until", v).apply()

    val partyActive: Boolean
        get() = System.currentTimeMillis() < partyUntil

    /** Après un test de sobriété raté, on ne peut pas retenter avant cette heure. */
    var testBlockedUntil: Long
        get() = sp.getLong("test_blocked_until", 0L)
        set(v) = sp.edit().putLong("test_blocked_until", v).apply()

    var lastUpdateCheck: Long
        get() = sp.getLong("last_update_check", 0L)
        set(v) = sp.edit().putLong("last_update_check", v).apply()

    var keywordsRaw: String
        get() = sp.getString("keywords", DEFAULT_KEYWORDS) ?: DEFAULT_KEYWORDS
        set(v) = sp.edit().putString("keywords", v).apply()

    val keywords: List<String>
        get() = keywordsRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun addKeyword(k: String) {
        val t = k.trim()
        if (t.isNotEmpty() && keywords.none { it.equals(t, ignoreCase = true) }) {
            keywordsRaw = (keywords + t).joinToString("\n")
        }
    }

    fun removeKeyword(k: String) {
        keywordsRaw = keywords.filterNot { it == k }.joinToString("\n")
    }

    fun held(): List<HeldMessage> {
        val arr = JSONArray(sp.getString("held", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            HeldMessage(o.getString("text"), o.getString("app"), o.getLong("time"), o.getString("reason"))
        }
    }

    fun addHeld(m: HeldMessage) {
        val arr = JSONArray(sp.getString("held", "[]"))
        arr.put(
            JSONObject()
                .put("text", m.text).put("app", m.app)
                .put("time", m.time).put("reason", m.reason)
        )
        sp.edit().putString("held", arr.toString()).apply()
    }

    fun removeHeld(index: Int) {
        val arr = JSONArray(sp.getString("held", "[]"))
        if (index in 0 until arr.length()) arr.remove(index)
        sp.edit().putString("held", arr.toString()).apply()
    }

    companion object {
        /** Applis de messagerie surveillées (nom de paquet -> nom affiché). */
        val WATCHED_APPS = mapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "com.facebook.orca" to "Messenger",
            "com.instagram.android" to "Instagram",
            "com.snapchat.android" to "Snapchat",
            "org.telegram.messenger" to "Telegram",
            "org.thoughtcrime.securesms" to "Signal",
            "com.discord" to "Discord",
            "com.google.android.apps.messaging" to "Messages",
            "com.samsung.android.messaging" to "Messages Samsung",
            "com.tinder" to "Tinder",
            "com.bumble.app" to "Bumble",
            "com.hinge.app" to "Hinge",
            "com.linkedin.android" to "LinkedIn",
            "com.google.android.gm" to "Gmail",
            "com.microsoft.teams" to "Teams",
            "com.Slack" to "Slack",
        )

        // Accents, majuscules et lettres répétées sont ignorés à la comparaison.
        const val DEFAULT_KEYWORDS = """je t'aime
tu me manque
je pense a toi
on peut se voir
on se voit ce soir
t'es reveille
tu dors
reviens moi
on etait bien ensemble
pourquoi tu m'as
tu me plais
t'es qu'un
t'es qu'une
connard
connasse
je demissionne
va te faire"""
    }
}
