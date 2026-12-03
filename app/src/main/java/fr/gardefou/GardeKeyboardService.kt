package fr.gardefou

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Clavier AZERTY. En mode soirée, dans une messagerie, il analyse le texte
 * à chaque touche. Si le message est à risque, il le retire du champ
 * (il n'y a donc plus rien à envoyer) et le garde pour le lendemain.
 */
class GardeKeyboardService : InputMethodService() {

    private lateinit var prefs: Prefs
    private lateinit var banner: TextView
    private lateinit var keys: LinearLayout
    private val stats = TypingStats()
    private val handler = Handler(Looper.getMainLooper())

    private var shift = false
    private var symbols = false
    private var lockedUntil = 0L
    private var lastReason: String? = null

    private val tick = object : Runnable {
        override fun run() {
            updateBanner()
            if (isLocked()) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E24"))
            setPadding(dp(3), dp(4), dp(3), dp(8))
        }
        banner = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        root.addView(banner, LinearLayout.LayoutParams(MATCH, WRAP))
        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keys)
        buildKeys()
        updateBanner()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) stats.reset()
        shift = false
        if (::keys.isInitialized) buildKeys()
        updateBanner()
    }

    // ---------- Logique de garde ----------

    private fun currentPackage(): String = currentInputEditorInfo?.packageName ?: ""

    private fun guarded(): Boolean =
        prefs.partyActive && currentPackage() in Prefs.WATCHED_APPS

    private fun isLocked() = System.currentTimeMillis() < lockedUntil

    /** Renvoie true si le message a été bloqué. */
    private fun checkAndMaybeBlock(): Boolean {
        if (!guarded()) return false
        val ic = currentInputConnection ?: return false
        val before = ic.getTextBeforeCursor(5000, 0)?.toString() ?: ""
        val after = ic.getTextAfterCursor(5000, 0)?.toString() ?: ""
        val text = before + after
        if (text.isBlank()) return false

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val reason = MessageFilter.check(text, stats, prefs.keywords, hour) ?: return false

        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.endBatchEdit()

        val app = Prefs.WATCHED_APPS[currentPackage()] ?: currentPackage()
        prefs.addHeld(HeldMessage(text, app, System.currentTimeMillis(), reason))

        stats.reset()
        lastReason = reason
        lockedUntil = System.currentTimeMillis() + LOCK_MS
        handler.removeCallbacks(tick)
        handler.post(tick)
        return true
    }

    // ---------- Touches ----------

    private fun onText(s: String) {
        if (isLocked()) return
        val ic = currentInputConnection ?: return
        ic.commitText(if (shift) s.uppercase() else s, 1)
        stats.keys++
        if (shift) { shift = false; buildKeys() }
        checkAndMaybeBlock()
    }

    private fun onDelete() {
        if (isLocked()) return
        sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        stats.backspaces++
    }

    private fun onEnter() {
        if (isLocked()) return
        if (checkAndMaybeBlock()) return
        val ic = currentInputConnection ?: return
        val opts = currentInputEditorInfo?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    // ---------- Affichage ----------

    private fun updateBanner() {
        if (!::banner.isInitialized) return
        val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
        when {
            isLocked() -> {
                val s = (lockedUntil - System.currentTimeMillis()) / 1000 + 1
                banner.text = "🛑 Message mis de côté jusqu'à demain\n${lastReason ?: ""}\nClavier en pause ${s}s — va boire un verre d'eau 💧"
                banner.setBackgroundColor(Color.parseColor("#B3261E"))
            }
            guarded() -> {
                banner.text = "🍻 Mode soirée — je surveille jusqu'à ${fmt.format(prefs.partyUntil)}"
                banner.setBackgroundColor(Color.parseColor("#C25E00"))
            }
            prefs.partyActive -> {
                banner.text = "🍻 Mode soirée (cette appli n'est pas surveillée)"
                banner.setBackgroundColor(Color.parseColor("#3A3A44"))
            }
            else -> {
                banner.text = "🛡️ Garde-Fou"
                banner.setBackgroundColor(Color.TRANSPARENT)
            }
        }
    }

    private fun buildKeys() {
        keys.removeAllViews()
        row(listOf("é", "è", "ê", "à", "â", "ç", "ù", "û", "ô", "î").map { Key(it) })

        if (!symbols) {
            row("azertyuiop".map { Key(it.toString()) })
            row("qsdfghjklm".map { Key(it.toString()) })
            row(
                listOf(Key(if (shift) "⬆" else "⇧", 1.5f, special = true) { shift = !shift; buildKeys() }) +
                    "wxcvbn".map { Key(it.toString()) } +
                    listOf(Key("'"), Key("⌫", 1.5f, special = true) { onDelete() })
            )
        } else {
            row("1234567890".map { Key(it.toString()) })
            row(listOf("@", "#", "€", "&", "_", "-", "(", ")", "/", ":").map { Key(it) })
            row(
                listOf("!", "?", "\"", ";", "*", "+", "=", "%").map { Key(it) } +
                    listOf(Key("⌫", 1.5f, special = true) { onDelete() })
            )
        }

        row(
            listOf(
                Key(if (symbols) "ABC" else "?123", 1.3f, special = true) { symbols = !symbols; buildKeys() },
                Key("🌐", 1f, special = true) { switchToNextInputMethod(false) },
                Key(","),
                Key("espace", 4.5f) { onText(" ") },
                Key("."),
                Key("↵", 1.5f, special = true) { onEnter() },
            )
        )
    }

    private data class Key(
        val label: String,
        val weight: Float = 1f,
        val special: Boolean = false,
        val action: (() -> Unit)? = null,
    )

    private fun row(list: List<Key>) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (k in list) {
            val label = if (shift && k.action == null && k.label.length == 1) k.label.uppercase() else k.label
            val v = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label.length > 2) 14f else 20f)
                background = GradientDrawable().apply {
                    cornerRadius = dp(6).toFloat()
                    setColor(Color.parseColor(if (k.special) "#2A2A33" else "#44444F"))
                }
                setOnClickListener { k.action?.invoke() ?: onText(k.label) }
            }
            r.addView(v, LinearLayout.LayoutParams(0, dp(46), k.weight).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
        }
        keys.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        private const val LOCK_MS = 60_000L
    }
}
