package fr.gardefou

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var root: LinearLayout
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.FRANCE)
    private val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(48))
        }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        render()
        if (Updater.isCheckDue(prefs)) checkForUpdate(manual = false)
    }

    // ---------- Mise à jour automatique ----------

    private fun checkForUpdate(manual: Boolean) {
        if (manual) toast("Recherche de mise à jour…")
        Thread {
            val result = runCatching { Updater.fetchUpdate(this) }
            prefs.lastUpdateCheck = System.currentTimeMillis()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { update ->
                    when {
                        update != null -> proposeUpdate(update)
                        manual -> toast("Tu as déjà la dernière version ✅")
                    }
                }.onFailure {
                    if (manual) toast("Impossible de vérifier : ${it.message}")
                }
                render()
            }
        }.start()
    }

    private fun proposeUpdate(u: Updater.Update) {
        AlertDialog.Builder(this)
            .setTitle("Nouvelle version ${u.versionName}")
            .setMessage(u.notes.ifBlank { "Une mise à jour est disponible." })
            .setPositiveButton("Installer") { _, _ -> installUpdate(u) }
            .setNegativeButton("Plus tard", null)
            .show()
    }

    private fun installUpdate(u: Updater.Update) {
        // Android exige une autorisation « Installer des applis inconnues » pour Garde-Fou.
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Autorise Garde-Fou à installer des applis, puis relance la mise à jour.")
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        toast("Téléchargement de la version ${u.versionName}…")
        Thread {
            val result = runCatching { Updater.downloadAndInstall(this, u) }
            runOnUiThread {
                result.onFailure { toast("Échec de la mise à jour : ${it.message}") }
            }
        }.start()
    }

    private fun render() {
        root.removeAllViews()
        title("🛡️ Garde-Fou")
        text("Le clavier qui t'empêche d'envoyer ce que tu regretteras en décuvant.")

        // 1. Installation
        section("1. Installer le clavier")
        text(if (isKeyboardEnabled()) "✅ Clavier activé" else "⚠️ Clavier pas encore activé")
        button("Activer Garde-Fou dans les réglages") {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        button("Choisir Garde-Fou comme clavier") {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }

        // 2. Mode soirée
        section("2. Mode soirée")
        if (prefs.partyActive) {
            text("🍻 Actif jusqu'à ${timeFmt.format(prefs.partyUntil)}")
            button("Désactiver (test de sobriété)") { sobrietyTest() }
        } else {
            text("Inactif. Active-le avant de sortir.")
            button("🍻 Je sors ce soir") { pickEnd() }
        }

        // 3. Sujets interdits
        section("3. Sujets interdits")
        text("Une expression par ligne. Les accents, majuscules et lettres répétées (« manqueeee ») sont ignorés.")
        val edit = EditText(this).apply {
            setText(prefs.keywordsRaw)
            minLines = 6
            gravity = Gravity.TOP
            isEnabled = !prefs.partyActive
        }
        root.addView(edit)
        if (prefs.partyActive) {
            text("🔒 Verrouillé pendant le mode soirée.")
        } else {
            button("Enregistrer") {
                prefs.keywordsRaw = edit.text.toString()
                toast("Enregistré")
            }
        }

        // 4. Messages mis de côté
        val held = prefs.held()
        section("4. Messages mis de côté (${held.size})")
        when {
            prefs.partyActive -> text("🔒 Tu les reliras à jeun, à la fin du mode soirée.")
            held.isEmpty() -> text("Aucun. Bravo 👏")
            else -> held.forEachIndexed { i, m -> heldCard(i, m) }
        }

        // 5. Mises à jour
        section("5. Mises à jour")
        val last = prefs.lastUpdateCheck
        text(
            "Version ${Updater.currentVersionName(this)}\n" +
                "Vérification automatique une fois par jour" +
                (if (last > 0) " (dernière : ${dateFmt.format(last)})" else "")
        )
        button("Vérifier maintenant") { checkForUpdate(manual = true) }
    }

    private fun heldCard(index: Int, m: HeldMessage) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#F1EEF6"))
            }
        }
        card.addView(TextView(this).apply {
            text = "${m.app} · ${dateFmt.format(m.time)}\n${m.reason}"
            textSize = 12f
            setTextColor(Color.GRAY)
        })
        card.addView(TextView(this).apply {
            text = m.text
            textSize = 16f
            setPadding(0, dp(6), 0, dp(6))
        })
        val actions = LinearLayout(this)
        actions.addView(Button(this).apply {
            text = "Copier"
            setOnClickListener {
                (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("message", m.text))
                toast("Copié. Tu assumes ? 😏")
            }
        })
        actions.addView(Button(this).apply {
            text = "Supprimer"
            setOnClickListener { prefs.removeHeld(index); render() }
        })
        card.addView(actions)
        root.addView(card, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
    }

    private fun pickEnd() {
        TimePickerDialog(this, { _, h, min ->
            val end = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, min)
                set(Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            prefs.partyUntil = end.timeInMillis
            toast("Bonne soirée ! Je veille jusqu'à ${timeFmt.format(end.timeInMillis)} 🛡️")
            render()
        }, 10, 0, true).apply { setTitle("Me protéger jusqu'à…") }.show()
    }

    /** Calcul mental chronométré. En cas d'échec : pas de nouvel essai avant 20 min. */
    private fun sobrietyTest() {
        val waitMs = prefs.testBlockedUntil - System.currentTimeMillis()
        if (waitMs > 0) {
            toast("Raté tout à l'heure. Réessaie dans ${waitMs / 60000 + 1} min.")
            return
        }
        val a = Random.nextInt(13, 40)
        val b = Random.nextInt(3, 10)
        val c = Random.nextInt(11, 99)
        val answer = a * b - c
        val start = System.currentTimeMillis()
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED
            hint = "Ta réponse"
        }
        AlertDialog.Builder(this)
            .setTitle("Test de sobriété")
            .setMessage("Tu as 20 secondes :\n\n$a × $b − $c = ?")
            .setView(input)
            .setPositiveButton("Valider") { _, _ ->
                val tooSlow = System.currentTimeMillis() - start > 20_000
                if (!tooSlow && input.text.toString().trim().toIntOrNull() == answer) {
                    prefs.partyUntil = 0
                    toast("OK, tu as l'air frais. Mode soirée désactivé.")
                } else {
                    prefs.testBlockedUntil = System.currentTimeMillis() + 20 * 60_000
                    toast(if (tooSlow) "Trop lent 🐢 Réessaie dans 20 min." else "Raté ($answer) 🍺 Réessaie dans 20 min.")
                }
                render()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun isKeyboardEnabled(): Boolean =
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .enabledInputMethodList.any { it.packageName == packageName }

    // ---------- Petits helpers d'UI ----------

    private fun title(s: String) = root.addView(TextView(this).apply {
        text = s; textSize = 28f; setTypeface(typeface, Typeface.BOLD)
    })

    private fun section(s: String) = root.addView(TextView(this).apply {
        text = s; textSize = 19f; setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(26), 0, dp(6))
    })

    private fun text(s: String) = root.addView(TextView(this).apply {
        text = s; textSize = 15f; setPadding(0, dp(4), 0, dp(4))
    })

    private fun button(s: String, onClick: () -> Unit) = root.addView(Button(this).apply {
        text = s; isAllCaps = false; setOnClickListener { onClick() }
    }, LinearLayout.LayoutParams(MATCH, WRAP))

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
