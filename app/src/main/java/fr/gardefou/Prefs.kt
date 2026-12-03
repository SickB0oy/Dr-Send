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

    /** Expressions perso ajoutées par l'utilisateur, en plus du catalogue. */
    var customRaw: String
        get() = sp.getString("custom_keywords", "") ?: ""
        set(v) = sp.edit().putString("custom_keywords", v).apply()

    val customKeywords: List<String>
        get() = customRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }

    fun addKeyword(k: String) {
        val t = k.trim()
        if (t.isNotEmpty() && customKeywords.none { it.equals(t, ignoreCase = true) }) {
            customRaw = (customKeywords + t).joinToString("\n")
        }
    }

    fun removeKeyword(k: String) {
        customRaw = customKeywords.filterNot { it == k }.joinToString("\n")
    }

    /** On stocke les filtres désactivés : un nouveau filtre est actif par défaut. */
    private var disabledFilters: Set<String>
        get() = sp.getStringSet("disabled_filters", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("disabled_filters", v).apply()

    val enabledFilters: Set<String>
        get() = Filters.allIds - disabledFilters

    fun setFilterEnabled(id: String, on: Boolean) {
        disabledFilters = if (on) disabledFilters - id else disabledFilters + id
    }

    /** Mots que tu tapes souvent (suggestions). Jamais appris pendant le mode soirée. */
    fun learnedWords(): String = sp.getString("learned_words", "{}") ?: "{}"
    fun saveLearnedWords(json: String) = sp.edit().putString("learned_words", json).apply()

    fun recentEmojis(): List<String> =
        (sp.getString("recent_emojis", "") ?: "").split("|").filter { it.isNotEmpty() }

    fun addRecentEmoji(e: String) {
        val list = (listOf(e) + recentEmojis().filter { it != e }).take(16)
        sp.edit().putString("recent_emojis", list.joinToString("|")).apply()
    }

    /** Heures d'envoi récentes par appli, pour le filtre « messages en rafale ». */
    fun recordSend(app: String) {
        val now = System.currentTimeMillis()
        val list = recentSendTimes(app) + now
        sp.edit().putString("sends_$app", list.takeLast(20).joinToString(",")).apply()
    }

    fun recentSendCount(app: String, windowMs: Long = 10 * 60_000L): Int {
        val now = System.currentTimeMillis()
        return recentSendTimes(app).count { now - it < windowMs }
    }

    private fun recentSendTimes(app: String): List<Long> =
        (sp.getString("sends_$app", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }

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
            "com.facebook.mlite" to "Messenger Lite",
            "com.facebook.katana" to "Facebook",
            "com.instagram.barcelona" to "Threads",
            "com.twitter.android" to "X",
            "com.zhiliaoapp.musically" to "TikTok",
            "com.reddit.frontpage" to "Reddit",
            "com.viber.voip" to "Viber",
            "jp.naver.line.android" to "LINE",
            "com.google.android.apps.dynamite" to "Google Chat",
            "com.microsoft.office.outlook" to "Outlook",
            "com.grindrapp.android" to "Grindr",
            "com.ftw_and_co.happn" to "happn",
            "com.textra" to "Textra",
            "com.beeper.android" to "Beeper",
        )

    }
}
