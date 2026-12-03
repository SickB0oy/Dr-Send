package fr.gardefou

import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Clavier AZERTY Dr Send. En mode soirée, dans une messagerie, il analyse le texte
 * à chaque touche. Si le message est à risque, il le retire du champ
 * (il n'y a donc plus rien à envoyer) et le garde pour le lendemain.
 */
class DrSendKeyboardService : InputMethodService() {

    private lateinit var prefs: Prefs
    private lateinit var banner: TextView
    private lateinit var keys: LinearLayout
    private val stats = TypingStats()
    private val handler = Handler(Looper.getMainLooper())

    private var shift = false
    private var symbols = false
    private var lockedUntil = 0L
    private var lastReason: String? = null

    // Détection des envois : le champ passe d'un coup de « du texte » à « vide ».
    private var lastLen = 0
    private var clearingByUs = false

    // ---------- Palette (suit le mode clair / sombre du téléphone) ----------

    private data class Palette(
        val background: Int, val key: Int, val special: Int, val text: Int,
        val muted: Int, val ripple: Int, val accent: Int, val onAccent: Int,
    )

    private val palette: Palette
        get() {
            val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            return if (dark) Palette(
                background = 0xFF0E1322.toInt(), key = 0xFF262E42.toInt(), special = 0xFF1A2133.toInt(),
                text = 0xFFF1F5F9.toInt(), muted = 0xFF8B97AD.toInt(), ripple = 0x40FFFFFF,
                accent = 0xFF2DD4BF.toInt(), onAccent = 0xFF042F2E.toInt(),
            ) else Palette(
                background = 0xFFE7ECF2.toInt(), key = 0xFFFFFFFF.toInt(), special = 0xFFCDD6E1.toInt(),
                text = 0xFF0F172A.toInt(), muted = 0xFF64748B.toInt(), ripple = 0x30000000,
                accent = 0xFF0E9F8E.toInt(), onAccent = 0xFFFFFFFF.toInt(),
            )
        }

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
            setPadding(dp(4), dp(6), dp(4), dp(10))
        }
        banner = TextView(this).apply {
            textSize = 12.5f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(7), dp(14), dp(7))
        }
        root.addView(banner, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(4), 0, dp(4), dp(4))
        })
        keys = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(keys)
        applyTheme(root)
        buildKeys()
        updateBanner()
        return root
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) stats.reset()
        lastLen = fieldLength()
        shift = false
        if (::keys.isInitialized) {
            applyTheme(keys.parent as View)
            buildKeys()
        }
        updateBanner()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!guarded()) { lastLen = 0; return }
        val len = fieldLength()
        if (lastLen >= 2 && len == 0 && !clearingByUs) prefs.recordSend(currentPackage())
        clearingByUs = false
        lastLen = len
    }

    private fun fieldLength(): Int {
        val ic = currentInputConnection ?: return 0
        return (ic.getTextBeforeCursor(5000, 0)?.length ?: 0) + (ic.getTextAfterCursor(5000, 0)?.length ?: 0)
    }

    private fun applyTheme(root: View) = root.setBackgroundColor(palette.background)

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
        val reason = MessageFilter.check(
            text = text,
            stats = stats,
            enabled = prefs.enabledFilters,
            custom = prefs.customKeywords,
            hour = hour,
            recentSends = prefs.recentSendCount(currentPackage()),
        ) ?: return false

        clearingByUs = true
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length, after.length)
        ic.endBatchEdit()

        val app = Prefs.WATCHED_APPS[currentPackage()] ?: currentPackage()
        prefs.addHeld(HeldMessage(text, app, System.currentTimeMillis(), reason))

        stats.reset()
        lastReason = reason
        lockedUntil = System.currentTimeMillis() + LOCK_MS
        keys.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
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
        val p = palette
        val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val (text, bg, fg) = when {
            isLocked() -> {
                val s = (lockedUntil - System.currentTimeMillis()) / 1000 + 1
                Triple(
                    "🛑 Message mis de côté jusqu'à demain\n${lastReason ?: ""}\nPause ${s}s — va boire un verre d'eau 💧",
                    0xFFE11D48.toInt(), Color.WHITE,
                )
            }
            guarded() -> Triple("🩺 Dr Send veille jusqu'à ${fmt.format(prefs.partyUntil)}", 0xFFF59E0B.toInt(), 0xFF451A03.toInt())
            prefs.partyActive -> Triple("🩺 Mode soirée · cette appli n'est pas surveillée", p.special, p.muted)
            else -> Triple("🩺 Dr Send", Color.TRANSPARENT, p.muted)
        }
        banner.text = text
        banner.setTextColor(fg)
        banner.background = rounded(bg, 14)
    }

    private fun buildKeys() {
        keys.removeAllViews()
        row(listOf("é", "è", "ê", "à", "â", "ç", "ù", "û", "ô", "î").map { Key(it, small = true) }, height = 38)

        if (!symbols) {
            row("azertyuiop".map { Key(it.toString()) })
            row("qsdfghjklm".map { Key(it.toString()) })
            row(
                listOf(Key(if (shift) "⬆" else "⇧", 1.5f, style = if (shift) Style.ACCENT else Style.SPECIAL) {
                    shift = !shift; buildKeys()
                }) +
                    "wxcvbn".map { Key(it.toString()) } +
                    listOf(Key("'"), Key(DELETE, 1.5f, style = Style.SPECIAL))
            )
        } else {
            row("1234567890".map { Key(it.toString()) })
            row(listOf("@", "#", "€", "&", "_", "-", "(", ")", "/", ":").map { Key(it) })
            row(
                listOf("!", "?", "\"", ";", "*", "+", "=", "%").map { Key(it) } +
                    listOf(Key(DELETE, 1.5f, style = Style.SPECIAL))
            )
        }

        row(
            listOf(
                Key(if (symbols) "ABC" else "?123", 1.4f, style = Style.SPECIAL, small = true) {
                    symbols = !symbols; buildKeys()
                },
                Key("🌐", 1f, style = Style.SPECIAL) { switchToNextInputMethod(false) },
                Key(","),
                Key("Dr Send", 4.4f, small = true, muted = true) { onText(" ") },
                Key("."),
                Key("↵", 1.5f, style = Style.ACCENT) { onEnter() },
            )
        )
    }

    private enum class Style { NORMAL, SPECIAL, ACCENT }

    private data class Key(
        val label: String,
        val weight: Float = 1f,
        val style: Style = Style.NORMAL,
        val small: Boolean = false,
        val muted: Boolean = false,
        val action: (() -> Unit)? = null,
    )

    @SuppressLint("ClickableViewAccessibility")
    private fun row(list: List<Key>, height: Int = 48) {
        val p = palette
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (k in list) {
            val label = if (shift && k.action == null && k.label.length == 1) k.label.uppercase() else k.label
            val (bg, fg) = when (k.style) {
                Style.NORMAL -> p.key to (if (k.muted) p.muted else p.text)
                Style.SPECIAL -> p.special to p.text
                Style.ACCENT -> p.accent to p.onAccent
            }
            val v = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                setTextColor(fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (k.small || label.length > 2) 14f else 21f)
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                background = RippleDrawable(ColorStateList.valueOf(p.ripple), rounded(bg, 9), null)
                elevation = dp(1).toFloat()
                isSoundEffectsEnabled = true
            }
            if (k.label == DELETE) {
                attachRepeatingDelete(v)
            } else {
                v.setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    k.action?.invoke() ?: onText(k.label)
                }
            }
            r.addView(v, LinearLayout.LayoutParams(0, dp(height), k.weight).apply {
                setMargins(dp(3), dp(4), dp(3), dp(4))
            })
        }
        keys.addView(r, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    /** Effacer en continu tant qu'on garde le doigt sur ⌫. */
    @SuppressLint("ClickableViewAccessibility")
    private fun attachRepeatingDelete(v: View) {
        val repeat = object : Runnable {
            override fun run() {
                onDelete()
                handler.postDelayed(this, 55)
            }
        }
        v.setOnTouchListener { view, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    view.isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onDelete()
                    handler.postDelayed(repeat, 420)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    handler.removeCallbacks(repeat)
                }
            }
            true
        }
    }

    private fun rounded(color: Int, radiusDp: Int) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        private const val LOCK_MS = 60_000L
        private const val DELETE = "⌫"
    }
}
