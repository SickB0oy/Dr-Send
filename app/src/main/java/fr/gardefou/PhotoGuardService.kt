package fr.gardefou

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityService.ScreenshotResult
import android.accessibilityservice.AccessibilityService.TakeScreenshotCallback
import androidx.annotation.RequiresApi
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * Filtre « Photos intimes ».
 *
 * Pendant le mode soirée, quand une messagerie surveillée (ou la galerie / l'appareil photo
 * ouverts depuis elle) est à l'écran, le service prend une capture toutes les ~1,5 s
 * si l'écran a changé, et la fait analyser par l'IA embarquée. Si une photo intime
 * est détectée, il fait « Retour » : l'aperçu d'envoi se ferme et la photo n'est pas envoyée.
 *
 * Les captures restent en mémoire le temps de l'analyse et ne sont jamais enregistrées.
 */
class PhotoGuardService : AccessibilityService() {

    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var classifier: NsfwClassifier? = null
    private var imePackages: Set<String> = emptySet()

    private var activeApp: String? = null     // messagerie concernée, null = rien à surveiller
    private var lastWatchedAt = 0L
    private var dirty = false
    private var busy = false
    private var nextScanAt = 0L
    private var lastLoggedAt = 0L

    override fun onServiceConnected() {
        prefs = Prefs(this)
        imePackages = (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .inputMethodList.map { it.packageName }.toSet()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!::prefs.isInitialized) return
        val pkg = event.packageName?.toString() ?: return
        // Le clavier, la barre d'état et Dr Send lui-même ne changent pas l'appli au premier plan.
        if (pkg == packageName || pkg == "com.android.systemui" || pkg in imePackages) return

        val now = System.currentTimeMillis()
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            activeApp = when {
                pkg in Prefs.WATCHED_APPS -> { lastWatchedAt = now; pkg }
                pkg in MEDIA_PACKAGES && now - lastWatchedAt < 2 * 60_000 -> activeApp ?: pkg
                else -> null
            }
        }
        if (activeApp != null) {
            if (pkg in Prefs.WATCHED_APPS) lastWatchedAt = now
            dirty = true
            scheduleScan()
        }
    }

    private fun enabled(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            prefs.partyActive && "photos" in prefs.enabledFilters

    private fun scheduleScan() {
        if (busy || activeApp == null || !enabled()) return
        busy = true
        val wait = (nextScanAt - System.currentTimeMillis()).coerceAtLeast(150)
        main.postDelayed({
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) scanNow() else busy = false
        }, wait)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun scanNow() {
        if (activeApp == null || !dirty || !enabled()) {
            busy = false
            return
        }
        dirty = false
        takeScreenshot(Display.DEFAULT_DISPLAY, worker, object : TakeScreenshotCallback {
            override fun onSuccess(result: ScreenshotResult) {
                val score = runCatching { analyse(result) }.getOrDefault(0f)
                main.post { onScanned(score) }
            }

            override fun onFailure(errorCode: Int) {
                main.post { onScanned(0f) }
            }
        })
    }

    /** Tourne sur le thread de travail. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun analyse(result: ScreenshotResult): Float {
        val buffer = result.hardwareBuffer
        val screen = try {
            Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
        } finally {
            buffer.close()
        } ?: return 0f
        return try {
            val clf = classifier ?: NsfwClassifier(this).also { classifier = it }
            clf.scoreScreen(screen)
        } finally {
            screen.recycle()
        }
    }

    private fun onScanned(score: Float) {
        busy = false
        nextScanAt = System.currentTimeMillis() + SCAN_INTERVAL_MS
        if (score >= THRESHOLD) block(score)
        if (dirty) scheduleScan()
    }

    private fun block(score: Float) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        Toast.makeText(this, "📸 Photo intime détectée : Dr Send l'a retirée de l'écran", Toast.LENGTH_LONG).show()

        val now = System.currentTimeMillis()
        if (now - lastLoggedAt > 60_000) {
            lastLoggedAt = now
            val app = activeApp?.let { Prefs.WATCHED_APPS[it] ?: it } ?: "?"
            prefs.addHeld(
                HeldMessage(
                    text = PHOTO_MARKER + " Photo intime retirée de l'écran",
                    app = app,
                    time = now,
                    reason = "📸 Photos intimes (IA : ${(score * 100).toInt()} %)",
                )
            )
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        worker.execute { classifier?.close(); classifier = null }
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        const val PHOTO_MARKER = "📸"
        private const val THRESHOLD = 0.75f
        private const val SCAN_INTERVAL_MS = 1500L

        /** Galeries, sélecteurs de fichiers et appareils photo qu'une messagerie peut ouvrir. */
        private val MEDIA_PACKAGES = setOf(
            "com.google.android.documentsui", "com.android.documentsui",
            "com.google.android.providers.media.module", "com.android.providers.media.module",
            "com.google.android.apps.photos", "com.android.gallery3d", "com.sec.android.gallery3d",
            "com.miui.gallery", "com.coloros.gallery3d", "com.oneplus.gallery", "com.huawei.photos",
            "com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2",
            "com.oplus.camera", "com.oppo.camera", "com.sec.android.app.camera", "com.huawei.camera",
            "com.motorola.camera3", "com.oneplus.camera", "org.codeaurora.snapcam",
        )
    }
}
