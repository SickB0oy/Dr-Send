package fr.gardefou

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max

/**
 * Clavier dessiné à la main, sur le modèle de Gboard :
 * bulle d'aperçu, appui long pour chiffres et accents (on glisse pour choisir),
 * effacement continu, glisser sur la barre d'espace pour déplacer le curseur.
 */
@SuppressLint("ViewConstructor")
class KeyboardView(
    context: Context,
    private val listener: Listener,
    private val overlay: PopupOverlay,
) : View(context) {

    interface Listener {
        fun onKey(key: Key)
        fun onText(text: String)
        fun onDeleteKey()
        fun onCursorMove(steps: Int)
        fun onSpaceLongPress()
    }

    enum class Type { CHAR, SHIFT, DELETE, ENTER, SPACE, TO_SYMBOLS, TO_SYMBOLS2, TO_LETTERS, EMOJI }
    enum class Shift { OFF, ONCE, LOCKED }

    class Key(
        val type: Type,
        val label: String,
        val weight: Float = 1f,
        val hint: String? = null,
        val alternates: List<String> = emptyList(),
    ) {
        val rect = RectF()
        val isFunction: Boolean get() = type != Type.CHAR && type != Type.SPACE
    }

    data class Colors(
        val background: Int,
        val key: Int,
        val function: Int,
        val text: Int,
        val hint: Int,
        val accent: Int,
        val onAccent: Int,
        val pressed: Int,
        val shadow: Int,
        val popup: Int,
    )

    var colors: Colors = Palettes.fallback(false)
        set(v) { field = v; overlay.colors = v; invalidate() }

    var rows: List<List<Key>> = emptyList()
        set(v) {
            cancelPress()
            field = v
            layoutKeys()
            requestLayout()
            invalidate()
        }

    var shift = Shift.OFF
        set(v) { if (field != v) { field = v; invalidate() } }

    var locked = false
        set(v) { if (field != v) { field = v; if (v) cancelPress(); invalidate() } }

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) = v * scaled

    private val rowHeight = dp(54f)
    private val gapH = dp(3f)
    private val gapV = dp(4.5f)
    private val padTop = dp(2f)
    private val padBottom = dp(6f)
    private val radius = dp(7f)

    /** Hauteur totale (4 rangées), utilisée aussi par le panneau emojis. */
    val keyboardHeight: Int get() = (padTop + padBottom + 4 * rowHeight).toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        textSize = sp(10.5f)
    }
    private val tmp = RectF()

    // ---------- Mise en page ----------

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), keyboardHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) = layoutKeys()

    private fun layoutKeys() {
        if (width == 0) return
        val side = dp(3f)
        val unit = (width - 2 * side) / 10f
        rows.forEachIndexed { r, row ->
            val total = row.sumOf { it.weight.toDouble() }.toFloat()
            var x = side + (10f - total) * unit / 2f
            val top = padTop + r * rowHeight
            for (k in row) {
                val w = k.weight * unit
                k.rect.set(x + gapH, top + gapV, x + w - gapH, top + rowHeight - gapV)
                x += w
            }
        }
    }

    // ---------- Dessin ----------

    fun labelFor(k: Key): String = when (k.type) {
        Type.CHAR -> if (shift != Shift.OFF) k.label.uppercase() else k.label
        Type.SHIFT -> when (shift) { Shift.LOCKED -> "⇪"; Shift.ONCE -> "⬆"; Shift.OFF -> "⇧" }
        else -> k.label
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(colors.background)
        for (row in rows) for (k in row) drawKey(canvas, k)
        if (locked) canvas.drawColor((colors.background and 0x00FFFFFF) or 0xA0000000.toInt())
    }

    private fun drawKey(c: Canvas, k: Key) {
        val bg = when {
            k.type == Type.ENTER -> colors.accent
            k === pressedKey -> colors.pressed
            k.type == Type.SHIFT && shift == Shift.LOCKED -> colors.pressed
            k.isFunction -> colors.function
            else -> colors.key
        }
        if (colors.shadow != 0 && k.type != Type.ENTER) {
            tmp.set(k.rect); tmp.offset(0f, dp(1f))
            fill.color = colors.shadow
            c.drawRoundRect(tmp, radius, radius, fill)
        }
        fill.color = bg
        c.drawRoundRect(k.rect, radius, radius, fill)

        val label = labelFor(k)
        textPaint.color = when (k.type) {
            Type.ENTER -> colors.onAccent
            Type.SPACE -> colors.hint
            else -> colors.text
        }
        textPaint.textSize = when {
            k.type == Type.SPACE -> sp(13f)
            k.type == Type.CHAR && label.length == 1 -> sp(23f)
            k.type == Type.SHIFT || k.type == Type.DELETE || k.type == Type.ENTER || k.type == Type.EMOJI -> sp(21f)
            else -> sp(15f)
        }
        val fm = textPaint.fontMetrics
        c.drawText(label, k.rect.centerX(), k.rect.centerY() - (fm.ascent + fm.descent) / 2f, textPaint)

        k.hint?.let {
            hintPaint.color = colors.hint
            c.drawText(it, k.rect.right - dp(6f), k.rect.top + dp(13f), hintPaint)
        }
    }

    // ---------- Toucher ----------

    private val handler = Handler(Looper.getMainLooper())
    private var pressedKey: Key? = null
    private var pointerId = -1
    private var longPressed = false
    private var sliding = false
    private var downX = 0f
    private var slideAnchorX = 0f

    // Sélecteur d'accents (coordonnées dans cette vue)
    private var altOptions: List<String> = emptyList()
    private var altLeft = 0f
    private var altCellW = 0f
    private var altSelected = 0

    private val longPress = Runnable { onLongPress() }
    private val repeatDelete = object : Runnable {
        override fun run() {
            listener.onDeleteKey()
            handler.postDelayed(this, 50)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (locked) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Frappe rapide à deux pouces : on valide la touche précédente.
                if (pressedKey != null) release(commit = true)
                val i = e.actionIndex
                pointerId = e.getPointerId(i)
                press(e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                val i = e.findPointerIndex(pointerId)
                if (i >= 0) move(e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (e.getPointerId(e.actionIndex) == pointerId) {
                    release(commit = true)
                    pointerId = -1
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                release(commit = false)
                pointerId = -1
            }
        }
        return true
    }

    private fun keyAt(x: Float, y: Float): Key? {
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (row in rows) for (k in row) {
            val dx = max(max(k.rect.left - x, 0f), x - k.rect.right)
            val dy = max(max(k.rect.top - y, 0f), y - k.rect.bottom)
            val d = dx * dx + dy * dy
            if (d < bestD) { bestD = d; best = k }
        }
        return best
    }

    private fun press(x: Float, y: Float) {
        val k = keyAt(x, y) ?: return
        pressedKey = k
        longPressed = false
        sliding = false
        downX = x
        slideAnchorX = x
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        when (k.type) {
            Type.DELETE -> {
                listener.onDeleteKey()
                handler.postDelayed(repeatDelete, 400)
            }
            Type.CHAR -> {
                showPreview(k)
                if (k.alternates.isNotEmpty()) handler.postDelayed(longPress, LONG_PRESS_MS)
            }
            Type.SPACE -> handler.postDelayed(longPress, 500)
            else -> Unit
        }
        invalidate()
    }

    private fun move(x: Float, y: Float) {
        val k = pressedKey ?: return
        if (altOptions.isNotEmpty()) {
            val i = ((x - altLeft) / altCellW).toInt().coerceIn(0, altOptions.lastIndex)
            if (i != altSelected) {
                altSelected = i
                overlay.setAltSelected(i)
            }
            return
        }
        when (k.type) {
            Type.SPACE -> {
                val step = dp(14f)
                if (!sliding && abs(x - downX) > dp(18f)) {
                    sliding = true
                    handler.removeCallbacks(longPress)
                    slideAnchorX = x
                }
                if (sliding) {
                    val steps = ((x - slideAnchorX) / step).toInt()
                    if (steps != 0) {
                        listener.onCursorMove(steps)
                        slideAnchorX += steps * step
                    }
                }
            }
            Type.DELETE -> Unit
            else -> {
                val other = keyAt(x, y)
                if (other != null && other !== k && !longPressed) {
                    handler.removeCallbacks(longPress)
                    pressedKey = other
                    if (other.type == Type.CHAR) {
                        showPreview(other)
                        if (other.alternates.isNotEmpty()) handler.postDelayed(longPress, LONG_PRESS_MS)
                    } else {
                        overlay.hidePreview()
                    }
                    invalidate()
                }
            }
        }
    }

    private fun release(commit: Boolean) {
        val k = pressedKey
        handler.removeCallbacks(longPress)
        handler.removeCallbacks(repeatDelete)
        overlay.hidePreview()
        if (altOptions.isNotEmpty()) {
            val chosen = altOptions.getOrNull(altSelected)
            altOptions = emptyList()
            overlay.hideAlternates()
            if (commit && chosen != null) listener.onText(chosen)
        } else if (commit && k != null && !longPressed && k.type != Type.DELETE && !(k.type == Type.SPACE && sliding)) {
            listener.onKey(k)
        }
        pressedKey = null
        longPressed = false
        sliding = false
        invalidate()
    }

    private fun cancelPress() {
        if (pressedKey != null || altOptions.isNotEmpty()) release(commit = false)
    }

    private fun onLongPress() {
        val k = pressedKey ?: return
        longPressed = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        when (k.type) {
            Type.SPACE -> listener.onSpaceLongPress()
            Type.CHAR -> {
                overlay.hidePreview()
                showAlternates(k)
            }
            else -> Unit
        }
    }

    // ---------- Bulles (dessinées par l'overlay, au-dessus de la barre de suggestions) ----------

    private fun offsetInOverlay(): Pair<Float, Float> {
        val a = IntArray(2); val b = IntArray(2)
        getLocationInWindow(a); overlay.getLocationInWindow(b)
        return (a[0] - b[0]).toFloat() to (a[1] - b[1]).toFloat()
    }

    private fun showPreview(k: Key) {
        val (ox, oy) = offsetInOverlay()
        val w = max(k.rect.width() * 1.25f, dp(46f))
        val h = k.rect.height() * 1.55f
        val left = ox + k.rect.centerX() - w / 2f
        val bottom = oy + k.rect.bottom
        overlay.showPreview(RectF(left, bottom - h, left + w, bottom), labelFor(k))
    }

    private fun showAlternates(k: Key) {
        val options = k.alternates.map { if (shift != Shift.OFF) it.uppercase() else it }
        val cell = max(k.rect.width(), dp(36f))
        val total = cell * options.size + dp(8f)
        var left = k.rect.centerX() - cell / 2f - dp(4f)
        left = left.coerceIn(dp(2f), width - total - dp(2f))
        altOptions = options
        altLeft = left + dp(4f)
        altCellW = cell
        altSelected = 0
        val (ox, oy) = offsetInOverlay()
        val h = k.rect.height() * 1.1f
        val bottom = oy + k.rect.top + dp(4f)
        overlay.showAlternates(RectF(ox + left, bottom - h, ox + left + total, bottom), options, cell, 0)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    companion object {
        private const val LONG_PRESS_MS = 320L
    }
}

/** Couche transparente au-dessus du clavier pour dessiner les bulles sans être coupée. */
class PopupOverlay(context: Context) : View(context) {

    var colors: KeyboardView.Colors = Palettes.fallback(false)

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmp = RectF()

    private var previewRect: RectF? = null
    private var previewText = ""
    private var altRect: RectF? = null
    private var altOptions: List<String> = emptyList()
    private var altCell = 0f
    private var altSelected = 0

    init {
        isClickable = false
        isFocusable = false
    }

    fun showPreview(r: RectF, label: String) { previewRect = r; previewText = label; invalidate() }
    fun hidePreview() { if (previewRect != null) { previewRect = null; invalidate() } }

    fun showAlternates(r: RectF, options: List<String>, cell: Float, selected: Int) {
        altRect = r; altOptions = options; altCell = cell; altSelected = selected; invalidate()
    }
    fun setAltSelected(i: Int) { altSelected = i; invalidate() }
    fun hideAlternates() { if (altRect != null) { altRect = null; altOptions = emptyList(); invalidate() } }

    private fun bubble(c: Canvas, r: RectF) {
        val rad = 10 * density
        tmp.set(r); tmp.offset(0f, 2 * density)
        fill.color = 0x33000000
        c.drawRoundRect(tmp, rad, rad, fill)
        fill.color = colors.popup
        c.drawRoundRect(r, rad, rad, fill)
    }

    override fun onDraw(canvas: Canvas) {
        previewRect?.let { r ->
            bubble(canvas, r)
            text.color = colors.text
            text.textSize = 30 * scaled
            val fm = text.fontMetrics
            val cy = r.top + r.height() * 0.36f
            canvas.drawText(previewText, r.centerX(), cy - (fm.ascent + fm.descent) / 2f, text)
        }
        altRect?.let { r ->
            bubble(canvas, r)
            text.textSize = 22 * scaled
            val fm = text.fontMetrics
            altOptions.forEachIndexed { i, s ->
                val left = r.left + 4 * density + i * altCell
                if (i == altSelected) {
                    fill.color = colors.accent
                    tmp.set(left + 2 * density, r.top + 4 * density, left + altCell - 2 * density, r.bottom - 4 * density)
                    canvas.drawRoundRect(tmp, 8 * density, 8 * density, fill)
                }
                text.color = if (i == altSelected) colors.onAccent else colors.text
                canvas.drawText(s, left + altCell / 2f, r.centerY() - (fm.ascent + fm.descent) / 2f, text)
            }
        }
    }
}
