package fr.gardefou

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import fr.gardefou.KeyboardView.Key
import fr.gardefou.KeyboardView.Shift
import fr.gardefou.KeyboardView.Type
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Clavier Dr Send, disposition et gestes inspirés de Gboard (AZERTY français).
 * En mode soirée, dans une messagerie, il analyse le texte à chaque touche et
 * met de côté les messages à risque.
 */
class DrSendKeyboardService : InputMethodService(), KeyboardView.Listener {

    private enum class Mode { LETTERS, SYMBOLS, SYMBOLS2, EMOJI }

    private lateinit var prefs: Prefs
    private val stats = TypingStats()
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var kbView: KeyboardView
    private lateinit var overlay: PopupOverlay
    private lateinit var stripStatus: TextView
    private lateinit var stripSuggestions: LinearLayout
    private val suggestionViews = mutableListOf<TextView>()
    private lateinit var container: FrameLayout
    private var emojiPanel: View? = null

    private var colors = Palettes.fallback(false)
    private var mode = Mode.LETTERS
    private var shift = Shift.OFF
    private var autoShifted = false
    private var lastShiftTap = 0L
    private var lastSpaceAt = 0L

    private var lockedUntil = 0L
    private var lastReason: String? = null
    private var lastLen = 0
    private var clearingByUs = false

    private var learned: MutableMap<String, Int>? = null

    private val tick = object : Runnable {
        override fun run() {
            val locked = isLocked()
            if (::kbView.isInitialized) kbView.locked = locked
            refreshStrip()
            if (locked) handler.postDelayed(this, 1000)
        }
    }
    private val saveLearned = Runnable { learned?.let { prefs.saveLearnedWords(JSONObject(it as Map<*, *>).toString()) } }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // =====================================================================
    //  Vues
    // =====================================================================

    override fun onCreateInputView(): View {
        colors = Palettes.forContext(this)
        overlay = PopupOverlay(this)
        kbView = KeyboardView(this, this, overlay)
        kbView.colors = colors

        val strip = FrameLayout(this)
        stripSuggestions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        suggestionViews.clear()
        repeat(3) { i ->
            if (i > 0) stripSuggestions.addView(View(this).apply { alpha = 0.25f }, LinearLayout.LayoutParams(dp(1), dp(20)))
            val tv = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 16f
                maxLines = 1
                setPadding(dp(4), 0, dp(4), 0)
            }
            suggestionViews += tv
            stripSuggestions.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        stripStatus = TextView(this).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(14), dp(5), dp(14), dp(5))
        }
        strip.addView(stripSuggestions, FrameLayout.LayoutParams(MATCH, MATCH))
        strip.addView(stripStatus, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER))

        container = FrameLayout(this)
        container.addView(kbView, FrameLayout.LayoutParams(MATCH, WRAP))

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(strip, LinearLayout.LayoutParams(MATCH, dp(44)))
        column.addView(container, LinearLayout.LayoutParams(MATCH, WRAP))

        val root = FrameLayout(this)
        root.addView(column, FrameLayout.LayoutParams(MATCH, WRAP))
        root.addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
        applyColors(root)
        setMode(mode)
        return root
    }

    private fun applyColors(root: View? = null) {
        colors = Palettes.forContext(this)
        if (!::kbView.isInitialized) return
        kbView.colors = colors
        (root ?: kbView.rootView)?.setBackgroundColor(colors.background)
        emojiPanel = null
        suggestionViews.forEach { it.setTextColor(colors.text) }
        (stripSuggestions.parent as? View)?.setBackgroundColor(colors.background)
        for (i in 0 until stripSuggestions.childCount) {
            val v = stripSuggestions.getChildAt(i)
            if (v !is TextView) v.setBackgroundColor(colors.hint)
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (!restarting) stats.reset()
        lastLen = fieldLength()
        if (!::kbView.isInitialized) return
        applyColors()
        val cls = (info?.inputType ?: 0) and InputType.TYPE_MASK_CLASS
        mode = if (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE) Mode.SYMBOLS else Mode.LETTERS
        shift = Shift.OFF
        autoShifted = false
        setMode(mode)
        updateAutoShift()
        kbView.locked = isLocked()
        refreshStrip()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        handler.removeCallbacks(saveLearned)
        saveLearned.run()
    }

    // =====================================================================
    //  Dispositions (AZERTY français, comme Gboard)
    // =====================================================================

    private val accents = mapOf(
        "e" to listOf("é", "è", "ê", "ë"),
        "a" to listOf("à", "â", "æ", "ä"),
        "c" to listOf("ç"),
        "i" to listOf("î", "ï", "ì"),
        "o" to listOf("ô", "œ", "ö", "ò"),
        "u" to listOf("ù", "û", "ü"),
        "y" to listOf("ÿ"),
        "n" to listOf("ñ"),
        "'" to listOf("’", "\"", "«", "»"),
        "," to listOf(";", ":"),
        "." to listOf("!", "?", "…", "-", "@", "&", "#", "/", "%"),
        "-" to listOf("–", "—", "_", "·"),
        "€" to listOf("$", "£", "¥", "¢"),
        "!" to listOf("¡"),
        "?" to listOf("¿"),
        "\"" to listOf("«", "»", "“", "”"),
        "0" to listOf("°", "ⁿ", "∅"),
        "1" to listOf("¹", "½", "⅓", "¼"),
        "2" to listOf("²", "⅔"),
        "3" to listOf("³", "¾"),
        "*" to listOf("†", "★"),
        "+" to listOf("±"),
        "=" to listOf("≠", "≈"),
        "%" to listOf("‰"),
    )

    private fun ch(label: String, hint: String? = null) =
        Key(Type.CHAR, label, hint = hint, alternates = listOfNotNull(hint) + (accents[label] ?: emptyList()))

    private fun enterLabel(): String {
        val opts = currentInputEditorInfo?.imeOptions ?: 0
        if ((opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return "↵"
        return when (opts and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_SEARCH -> "⌕"
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            else -> "↵"
        }
    }

    private fun bottomRow(first: Key) = listOf(
        first,
        ch(","),
        Key(Type.EMOJI, "☺︎"),
        Key(Type.SPACE, "Français", 4f),
        ch("."),
        Key(Type.ENTER, enterLabel(), 1.5f),
    )

    private fun letters() = listOf(
        "azertyuiop".mapIndexed { i, c -> ch(c.toString(), "1234567890"[i].toString()) },
        "qsdfghjklm".map { ch(it.toString()) },
        listOf(Key(Type.SHIFT, "⇧", 1.5f)) + "wxcvbn".map { ch(it.toString()) } +
            listOf(ch("'"), Key(Type.DELETE, "⌫", 1.5f)),
        bottomRow(Key(Type.TO_SYMBOLS, "?123", 1.5f)),
    )

    private fun symbols() = listOf(
        "1234567890".map { ch(it.toString()) },
        listOf("@", "#", "€", "_", "&", "-", "+", "(", ")", "/").map { ch(it) },
        listOf(Key(Type.TO_SYMBOLS2, "=\\<", 1.5f)) +
            listOf("*", "\"", "'", ":", ";", "!", "?").map { ch(it) } +
            listOf(Key(Type.DELETE, "⌫", 1.5f)),
        bottomRow(Key(Type.TO_LETTERS, "ABC", 1.5f)),
    )

    private fun symbols2() = listOf(
        listOf("~", "`", "|", "•", "√", "π", "÷", "×", "¶", "∆").map { ch(it) },
        listOf("£", "¥", "$", "¢", "^", "°", "=", "{", "}", "\\").map { ch(it) },
        listOf(Key(Type.TO_SYMBOLS, "?123", 1.5f)) +
            listOf("%", "©", "®", "™", "✓", "[", "]").map { ch(it) } +
            listOf(Key(Type.DELETE, "⌫", 1.5f)),
        bottomRow(Key(Type.TO_LETTERS, "ABC", 1.5f)),
    )

    private fun setMode(m: Mode) {
        mode = m
        if (!::kbView.isInitialized) return
        if (m == Mode.EMOJI) {
            val panel = emojiPanel ?: buildEmojiPanel().also { emojiPanel = it }
            container.removeAllViews()
            container.addView(panel, FrameLayout.LayoutParams(MATCH, kbView.keyboardHeight))
            return
        }
        if (kbView.parent == null) {
            container.removeAllViews()
            container.addView(kbView, FrameLayout.LayoutParams(MATCH, WRAP))
        }
        kbView.rows = when (m) {
            Mode.LETTERS -> letters()
            Mode.SYMBOLS -> symbols()
            else -> symbols2()
        }
        kbView.shift = shift
    }

    // =====================================================================
    //  Panneau emojis
    // =====================================================================

    @SuppressLint("ClickableViewAccessibility")
    private fun buildEmojiPanel(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(colors.background)
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val recents = prefs.recentEmojis()
        val list = (recents + Emojis.all).distinct()
        list.chunked(8).forEach { chunk ->
            val row = LinearLayout(this)
            chunk.forEach { e ->
                row.addView(TextView(this).apply {
                    text = e
                    textSize = 26f
                    gravity = Gravity.CENTER
                    setOnClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        typeText(e)
                        prefs.addRecentEmoji(e)
                    }
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            repeat(8 - chunk.size) { row.addView(View(this), LinearLayout.LayoutParams(0, dp(48), 1f)) }
            grid.addView(row)
        }
        val scroll = ScrollView(this).apply { addView(grid) }
        panel.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), dp(4), dp(3), dp(6))
        }
        fun barKey(label: String, weight: Float, bg: Int, fg: Int) = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = if (label.length > 2) 15f else 21f
            setTextColor(fg)
            background = GradientDrawable().apply { cornerRadius = dp(7).toFloat(); setColor(bg) }
        }.also { bar.addView(it, LinearLayout.LayoutParams(0, dp(46), weight).apply { setMargins(dp(3), 0, dp(3), 0) }) }

        barKey("ABC", 1.5f, colors.function, colors.text).setOnClickListener { setMode(Mode.LETTERS) }
        barKey(" ", 5.5f, colors.key, colors.hint).setOnClickListener { typeText(" ") }
        val del = barKey("⌫", 1.5f, colors.function, colors.text)
        val repeat = object : Runnable {
            override fun run() { onDeleteKey(); handler.postDelayed(this, 50) }
        }
        del.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onDeleteKey()
                    handler.postDelayed(repeat, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(repeat)
            }
            true
        }
        panel.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        return panel
    }

    // =====================================================================
    //  Touches
    // =====================================================================

    override fun onKey(key: Key) {
        if (isLocked()) return
        when (key.type) {
            Type.CHAR -> typeText(if (shift != Shift.OFF) key.label.uppercase() else key.label)
            Type.SHIFT -> {
                val now = System.currentTimeMillis()
                shift = when {
                    shift == Shift.OFF -> Shift.ONCE
                    shift == Shift.ONCE && now - lastShiftTap < 350 -> Shift.LOCKED
                    else -> Shift.OFF
                }
                autoShifted = false
                lastShiftTap = now
                kbView.shift = shift
            }
            Type.ENTER -> onEnter()
            Type.SPACE -> onSpace()
            Type.TO_SYMBOLS -> setMode(Mode.SYMBOLS)
            Type.TO_SYMBOLS2 -> setMode(Mode.SYMBOLS2)
            Type.TO_LETTERS -> setMode(Mode.LETTERS)
            Type.EMOJI -> setMode(Mode.EMOJI)
            Type.DELETE -> Unit
        }
    }

    override fun onText(text: String) {
        if (isLocked()) return
        typeText(text)
    }

    private fun typeText(s: String) {
        if (isLocked()) return
        val ic = currentInputConnection ?: return
        ic.commitText(s, 1)
        stats.keys++
        if (shift == Shift.ONCE) {
            shift = Shift.OFF
            autoShifted = false
            if (::kbView.isInitialized) kbView.shift = shift
        }
        if (!checkAndMaybeBlock()) refreshStrip()
    }

    private fun onSpace() {
        val ic = currentInputConnection ?: return
        learn(currentWord())
        val now = System.currentTimeMillis()
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        // Double espace = point, comme sur Gboard.
        if (now - lastSpaceAt < 1500 && before.length == 2 && before[1] == ' ' && before[0].isLetterOrDigit()) {
            ic.deleteSurroundingText(1, 0)
            typeText(". ")
        } else {
            typeText(" ")
        }
        lastSpaceAt = now
        if (mode == Mode.SYMBOLS || mode == Mode.SYMBOLS2) setMode(Mode.LETTERS)
    }

    override fun onDeleteKey() {
        if (isLocked()) return
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) ic.commitText("", 1) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        stats.backspaces++
    }

    override fun onCursorMove(steps: Int) {
        val code = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(code) }
    }

    override fun onSpaceLongPress() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
    }

    private fun onEnter() {
        if (checkAndMaybeBlock()) return
        val ic = currentInputConnection ?: return
        learn(currentWord())
        val opts = currentInputEditorInfo?.imeOptions ?: 0
        val action = opts and EditorInfo.IME_MASK_ACTION
        val noAction = (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noAction && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
            ic.performEditorAction(action)
        } else {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    /** Majuscule automatique en début de phrase. */
    private fun updateAutoShift() {
        if (!::kbView.isInitialized || shift == Shift.LOCKED) return
        val info = currentInputEditorInfo ?: return
        if ((info.inputType and InputType.TYPE_MASK_CLASS) != InputType.TYPE_CLASS_TEXT) return
        val caps = currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0
        if (caps != 0) {
            if (shift == Shift.OFF) { shift = Shift.ONCE; autoShifted = true }
        } else if (autoShifted && shift == Shift.ONCE) {
            shift = Shift.OFF
            autoShifted = false
        }
        kbView.shift = shift
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateAutoShift()
        refreshStrip()
        if (!guarded()) { lastLen = 0; return }
        // Détection des envois : le champ passe d'un coup de « du texte » à « vide ».
        val len = fieldLength()
        if (lastLen >= 2 && len == 0 && !clearingByUs) prefs.recordSend(currentPackage())
        clearingByUs = false
        lastLen = len
    }

    private fun fieldLength(): Int {
        val ic = currentInputConnection ?: return 0
        return (ic.getTextBeforeCursor(5000, 0)?.length ?: 0) + (ic.getTextAfterCursor(5000, 0)?.length ?: 0)
    }

    // =====================================================================
    //  Barre de suggestions / statut
    // =====================================================================

    private val wordRegex = Regex("[\\p{L}-]+$")

    private fun currentWord(): String {
        val before = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() ?: return ""
        return wordRegex.find(before)?.value ?: ""
    }

    private fun isPasswordField(): Boolean {
        val t = currentInputEditorInfo?.inputType ?: return false
        val v = t and InputType.TYPE_MASK_VARIATION
        return v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
    }

    private fun refreshStrip() {
        if (!::stripStatus.isInitialized) return
        val fmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
        val word = if (isPasswordField() || mode == Mode.EMOJI) "" else currentWord()

        val status: Triple<String, Int, Int>? = when {
            isLocked() -> {
                val s = (lockedUntil - System.currentTimeMillis()) / 1000 + 1
                Triple("🛑 Mis de côté jusqu'à demain · pause ${s}s 💧", 0xFFE11D48.toInt(), Color.WHITE)
            }
            word.isNotEmpty() -> null
            guarded() -> Triple("🩺 Dr Send veille jusqu'à ${fmt.format(prefs.partyUntil)}", 0xFFF59E0B.toInt(), 0xFF451A03.toInt())
            prefs.partyActive -> Triple("🩺 Mode soirée · appli non surveillée", colors.function, colors.text)
            else -> null
        }
        if (status != null) {
            stripSuggestions.visibility = View.INVISIBLE
            stripStatus.visibility = View.VISIBLE
            stripStatus.text = status.first
            stripStatus.setTextColor(status.third)
            stripStatus.background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(status.second) }
            return
        }
        stripStatus.visibility = View.GONE
        stripSuggestions.visibility = View.VISIBLE
        val sugg = if (word.isEmpty()) emptyList() else suggestionsFor(word)
        val shown = listOf(if (word.isNotEmpty()) "« $word »" else "", sugg.getOrNull(0) ?: "", sugg.getOrNull(1) ?: "")
        // Comme Gboard : la meilleure suggestion au milieu.
        val order = listOf(shown[0], shown[1], shown[2])
        suggestionViews.forEachIndexed { i, tv ->
            tv.text = order[i]
            tv.typeface = if (i == 1) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.setTextColor(colors.text)
            val value = when (i) { 0 -> word; else -> order[i] }
            tv.setOnClickListener(if (value.isEmpty()) null else View.OnClickListener { pickSuggestion(word, value) })
        }
    }

    private fun strip(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun learnedWords(): MutableMap<String, Int> =
        learned ?: prefs.learnedWords().let { json ->
            val o = JSONObject(json)
            o.keys().asSequence().associateWith { o.optInt(it) }.toMutableMap()
        }.also { learned = it }

    private fun suggestionsFor(word: String): List<String> {
        val key = strip(word)
        if (key.isEmpty()) return emptyList()
        val base = FrenchWords.list
        val learnedMap = learnedWords()
        val scores = HashMap<String, Double>()
        base.forEachIndexed { i, w ->
            if (strip(w).startsWith(key) && w.lowercase() != word.lowercase()) {
                scores[w] = 1.0 - i.toDouble() / base.size
            }
        }
        for ((w, n) in learnedMap) {
            if (strip(w).startsWith(key) && w != word.lowercase()) scores[w] = (scores[w] ?: 0.0) + n * 0.6
        }
        val capitalize = word.first().isUpperCase()
        return scores.entries.sortedByDescending { it.value }.take(2).map {
            if (capitalize) it.key.replaceFirstChar { c -> c.uppercase() } else it.key
        }
    }

    private fun pickSuggestion(word: String, value: String) {
        if (isLocked()) return
        val ic = currentInputConnection ?: return
        ic.deleteSurroundingText(word.length, 0)
        learn(value)
        typeText("$value ")
    }

    private fun learn(word: String) {
        if (word.length < 2 || isPasswordField() || prefs.partyActive) return
        val map = learnedWords()
        val w = word.lowercase()
        map[w] = (map[w] ?: 0) + 1
        if (map.size > 3000) map.entries.minByOrNull { it.value }?.let { map.remove(it.key) }
        handler.removeCallbacks(saveLearned)
        handler.postDelayed(saveLearned, 3000)
    }

    // =====================================================================
    //  Garde Dr Send
    // =====================================================================

    private fun currentPackage(): String = currentInputEditorInfo?.packageName ?: ""

    private fun guarded(): Boolean {
        if (!prefs.partyActive || isPasswordField()) return false
        val pkg = currentPackage()
        if (pkg.isEmpty() || pkg == packageName) return false
        return pkg in Prefs.WATCHED_APPS || "allapps" in prefs.enabledFilters
    }

    private fun appLabel(pkg: String): String = Prefs.WATCHED_APPS[pkg] ?: runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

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

        val app = appLabel(currentPackage())
        prefs.addHeld(HeldMessage(text, app, System.currentTimeMillis(), reason))

        stats.reset()
        lastReason = reason
        lockedUntil = System.currentTimeMillis() + LOCK_MS
        if (::kbView.isInitialized) kbView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        handler.removeCallbacks(tick)
        handler.post(tick)
        return true
    }

    override fun onDestroy() {
        saveLearned.run()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private const val LOCK_MS = 60_000L
    }
}
