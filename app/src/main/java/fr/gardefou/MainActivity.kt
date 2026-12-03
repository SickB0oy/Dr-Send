package fr.gardefou

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {

    private lateinit var prefs: Prefs
    private val refresh = mutableIntStateOf(0)
    private var pendingUpdate by mutableStateOf<Updater.Update?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        prefs = Prefs(this)
        setContent {
            DrSendTheme {
                val tick = refresh.intValue
                DrSendScreen(
                    prefs = prefs,
                    tick = tick,
                    keyboardEnabled = isKeyboardEnabled(),
                    keyboardSelected = isKeyboardSelected(),
                    photoGuardOn = isPhotoGuardEnabled(),
                    onChanged = { refresh.intValue++ },
                    onCheckUpdate = { checkForUpdate(manual = true) },
                )
                pendingUpdate?.let { u ->
                    UpdateDialog(
                        update = u,
                        onInstall = { pendingUpdate = null; installUpdate(u) },
                        onDismiss = { pendingUpdate = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh.intValue++
        if (Updater.isCheckDue(prefs)) checkForUpdate(manual = false)
    }

    /** Le sélecteur de clavier est une fenêtre par-dessus : on rafraîchit quand il se ferme. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) refresh.intValue++
    }

    private fun isKeyboardEnabled(): Boolean =
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .enabledInputMethodList.any { it.packageName == packageName }

    private fun isPhotoGuardEnabled(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains("$packageName/") == true

    private fun isKeyboardSelected(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.startsWith("$packageName/") == true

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
                        update != null -> pendingUpdate = update
                        manual -> toast("Tu as déjà la dernière version ✅")
                    }
                }.onFailure {
                    if (manual) toast("Impossible de vérifier : ${it.message}")
                }
                refresh.intValue++
            }
        }.start()
    }

    private fun installUpdate(u: Updater.Update) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Autorise Dr Send à installer des applis, puis relance la mise à jour.")
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            return
        }
        toast("Téléchargement de la version ${u.versionName}…")
        Thread {
            val result = runCatching { Updater.downloadAndInstall(this, u) }
            runOnUiThread { result.onFailure { toast("Échec de la mise à jour : ${it.message}") } }
        }.start()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}

// =====================================================================
//  Écran principal
// =====================================================================

@Composable
fun DrSendScreen(
    prefs: Prefs,
    tick: Int,
    keyboardEnabled: Boolean,
    keyboardSelected: Boolean,
    photoGuardOn: Boolean,
    onChanged: () -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(tick) { now = System.currentTimeMillis() }
    LaunchedEffect(Unit) {
        while (true) { delay(15_000); now = System.currentTimeMillis() }
    }

    val partyUntil = prefs.partyUntil
    val partyActive = now < partyUntil
    val held = prefs.held()
    val custom = prefs.customKeywords
    val enabledFilters = prefs.enabledFilters

    var showTimePicker by remember { mutableStateOf(false) }
    var showSobriety by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                top = padding.calculateTopPadding() + 16.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { Header() }

            item {
                PartyCard(
                    active = partyActive,
                    until = partyUntil,
                    now = now,
                    heldCount = held.size,
                    onStart = { showTimePicker = true },
                    onStop = {
                        val wait = prefs.testBlockedUntil - System.currentTimeMillis()
                        if (wait > 0) ctx.toast("Raté tout à l'heure. Réessaie dans ${wait / 60_000 + 1} min.")
                        else showSobriety = true
                    },
                )
            }

            val photosWanted = "photos" in enabledFilters
            if (!keyboardEnabled || !keyboardSelected || (photosWanted && !photoGuardOn)) {
                item { SetupCard(keyboardEnabled, keyboardSelected, photoGuardOn, photosWanted) }
            }

            item { SectionTitle("Messages mis de côté", held.size) }
            when {
                partyActive -> item {
                    InfoCard("🔒", "Tu les reliras à jeun", "Ils apparaîtront ici à la fin du mode soirée.")
                }
                held.isEmpty() -> item {
                    InfoCard("👌", "Rien à signaler", "Aucun message à risque pour l'instant. Le docteur est fier de toi.")
                }
                else -> itemsIndexed(held.asReversed()) { i, m ->
                    HeldCard(
                        m = m,
                        onCopy = {
                            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                .setPrimaryClip(ClipData.newPlainText("message", m.text))
                            ctx.toast("Copié. Tu assumes ? 😏")
                        },
                        onDelete = { prefs.removeHeld(held.lastIndex - i); onChanged() },
                    )
                }
            }

            item {
                SectionTitle(
                    "Filtres",
                    count = 0,
                    subtitle = "${enabledFilters.size}/${Filters.allIds.size} actifs · ${Filters.keywordCount + custom.size} expressions",
                )
            }
            item {
                FiltersCard(
                    enabled = enabledFilters,
                    locked = partyActive,
                    onToggle = { id, on -> prefs.setFilterEnabled(id, on); onChanged() },
                )
            }
            item {
                KeywordsCard(
                    keywords = custom,
                    locked = partyActive,
                    onAdd = { prefs.addKeyword(it); onChanged() },
                    onRemove = { prefs.removeKeyword(it); onChanged() },
                )
            }

            item { Footer(prefs.lastUpdateCheck, onCheckUpdate) }
        }
    }

    if (showTimePicker) {
        PartyTimeDialog(
            onConfirm = { h, m ->
                val end = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }
                prefs.partyUntil = end.timeInMillis
                showTimePicker = false
                ctx.toast("Bonne soirée ! Je veille jusqu'à ${hhmm(end.timeInMillis)} 🩺")
                onChanged()
            },
            onDismiss = { showTimePicker = false },
        )
    }

    if (showSobriety) {
        SobrietyDialog(
            onSuccess = {
                prefs.partyUntil = 0
                showSobriety = false
                ctx.toast("OK, tu as l'air frais. Mode soirée désactivé.")
                onChanged()
            },
            onFail = { why ->
                prefs.testBlockedUntil = System.currentTimeMillis() + 20 * 60_000
                showSobriety = false
                ctx.toast("$why Réessaie dans 20 min.")
                onChanged()
            },
            onDismiss = { showSobriety = false },
        )
    }
}

// =====================================================================
//  Composants
// =====================================================================

@Composable
fun AppIcon(size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(60.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text("Dr Send", fontSize = 30.sp, fontWeight = FontWeight.Black)
            Text(
                "Le docteur qui relit tes messages avant toi.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.22f))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

@Composable
private fun PartyCard(
    active: Boolean,
    until: Long,
    now: Long,
    heldCount: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(if (active) Brand.partyGradient else Brand.calmGradient)
            .padding(24.dp)
    ) {
        Column {
            if (active) {
                Pill("● MODE SOIRÉE ACTIF")
                Spacer(Modifier.height(14.dp))
                Text(
                    "Sous surveillance\njusqu'à ${hhmm(until)}",
                    color = Color.White, fontSize = 28.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Encore ${remaining(until - now)} · " +
                        if (heldCount == 0) "aucun message bloqué" else "$heldCount message(s) en attente",
                    color = Color.White.copy(alpha = 0.88f),
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand.Rose),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("J'ai dessoûlé", fontWeight = FontWeight.SemiBold) }
            } else {
                Pill("🩺 CONSULTATION")
                Spacer(Modifier.height(14.dp))
                Text("Tu sors ce soir ?", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Active le mode soirée : je relis tout ce que tu écris dans tes messageries jusqu'au lendemain.",
                    color = Color.White.copy(alpha = 0.88f),
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand.MintBottom),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("🍻  Activer le mode soirée", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun SurfaceCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) { Column(Modifier.padding(20.dp)) { content() } }
}

@Composable
private fun SetupCard(enabled: Boolean, selected: Boolean, photoGuardOn: Boolean, photosWanted: Boolean) {
    val ctx = LocalContext.current
    SurfaceCard {
        Text("Installation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            if (photosWanted) "3 étapes pour que le docteur puisse veiller sur toi."
            else "2 étapes pour que le docteur puisse veiller sur toi.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        SetupStep(1, "Activer le clavier Dr Send", enabled) {
            ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
        }
        Spacer(Modifier.height(12.dp))
        SetupStep(2, "Le choisir comme clavier", selected) {
            (ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        if (photosWanted) {
            Spacer(Modifier.height(12.dp))
            SetupStep(3, "Autoriser le filtre photos (accessibilité)", photoGuardOn) {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            if (!photoGuardOn) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dans Accessibilité › Applis installées › « Dr Send · Filtre photos ». " +
                        "Si c'est grisé : Infos de l'appli › ⋮ › « Autoriser les paramètres restreints », puis réessaie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 44.dp),
                )
                TextButton(
                    onClick = {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        )
                    },
                    modifier = Modifier.padding(start = 36.dp),
                ) { Text("Ouvrir les infos de l'appli") }
            }
        }
    }
}

@Composable
private fun SetupStep(n: Int, label: String, done: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            else Text("$n", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (!done) FilledTonalButton(onClick = onClick) { Text("Ouvrir") }
    }
}

@Composable
private fun SectionTitle(title: String, count: Int, subtitle: String? = null) {
    Column(Modifier.padding(top = 8.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (count > 0) {
            Spacer(Modifier.width(10.dp))
            Text(
                "$count",
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
            )
        }
    }
    if (subtitle != null) {
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersCard(enabled: Set<String>, locked: Boolean, onToggle: (String, Boolean) -> Unit) {
    var expanded by remember { mutableStateOf<String?>(null) }
    SurfaceCard {
        Text("Sujets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            if (locked) "🔒 Verrouillés pendant le mode soirée." else "Touche un sujet pour voir ses expressions.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Filters.topics.forEach { f ->
            FilterRow(
                emoji = f.emoji,
                title = f.title,
                description = "${f.description} · ${f.keywords.size} expressions",
                checked = f.id in enabled,
                locked = locked,
                onToggle = { onToggle(f.id, it) },
                onClick = { expanded = if (expanded == f.id) null else f.id },
            )
            AnimatedVisibility(visible = expanded == f.id) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 44.dp, bottom = 12.dp),
                ) {
                    f.keywords.forEach { k ->
                        Text(
                            k,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text("Comportements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Ce n'est pas ce que tu écris, c'est comment tu l'écris.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Filters.patterns.forEach { f ->
            FilterRow(
                emoji = f.emoji,
                title = f.title,
                description = f.description,
                checked = f.id in enabled,
                locked = locked,
                onToggle = { onToggle(f.id, it) },
                onClick = null,
            )
        }
    }
}

@Composable
private fun FilterRow(
    emoji: String,
    title: String,
    description: String,
    checked: Boolean,
    locked: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
    ) {
        Text(emoji, fontSize = 22.sp, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onToggle, enabled = !locked)
    }
}

@Composable
private fun InfoCard(emoji: String, title: String, body: String) {
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HeldCard(m: HeldMessage, onCopy: () -> Unit, onDelete: () -> Unit) {
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                m.app,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                SimpleDateFormat("EEE d MMM · HH:mm", Locale.FRANCE).format(m.time),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(m.text, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(m.reason, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Supprimer")
            }
            Spacer(Modifier.width(8.dp))
            if (!m.text.startsWith(PhotoGuardService.PHOTO_MARKER)) {
                FilledTonalButton(onClick = onCopy) { Text("Copier") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordsCard(
    keywords: List<String>,
    locked: Boolean,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var newKeyword by remember { mutableStateOf("") }
    val add = {
        if (newKeyword.isNotBlank()) { onAdd(newKeyword); newKeyword = "" }
    }
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Mes expressions perso",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (locked) Icon(Icons.Filled.Lock, "Verrouillé", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (locked) "Verrouillés pendant le mode soirée : pas de triche 😉"
            else if (keywords.isEmpty()) "Ajoute tes propres mots : le prénom de ton ex, un surnom, un sujet sensible…"
            else "En plus des filtres. Accents, majuscules et lettres répétées sont ignorés.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            keywords.forEach { k ->
                val removeIcon: (@Composable () -> Unit)? =
                    if (locked) null else { { Icon(Icons.Filled.Close, "Retirer", Modifier.size(16.dp)) } }
                InputChip(
                    selected = false,
                    enabled = !locked,
                    onClick = { onRemove(k) },
                    label = { Text(k) },
                    trailingIcon = removeIcon,
                    shape = RoundedCornerShape(50),
                )
            }
        }
        if (!locked) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newKeyword,
                    onValueChange = { newKeyword = it },
                    placeholder = { Text("Ajouter une expression…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                FilledIconButton(onClick = { add() }, enabled = newKeyword.isNotBlank()) {
                    Icon(Icons.Filled.Add, "Ajouter")
                }
            }
        }
    }
}

@Composable
private fun Footer(lastCheck: Long, onCheckUpdate: () -> Unit) {
    val ctx = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(
            "Dr Send ${Updater.currentVersionName(ctx)}" +
                if (lastCheck > 0) " · vérifié le ${SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(lastCheck)}" else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onCheckUpdate) {
            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Rechercher une mise à jour")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "🔒 Tout reste sur ton téléphone. Aucun message ne quitte l'appareil.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

// =====================================================================
//  Dialogues
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartyTimeDialog(onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = 10, initialMinute = 0, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Je veille jusqu'à…") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                TimePicker(state = state)
            }
        },
        confirmButton = { Button(onClick = { onConfirm(state.hour, state.minute) }) { Text("C'est parti 🍻") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun SobrietyDialog(onSuccess: () -> Unit, onFail: (String) -> Unit, onDismiss: () -> Unit) {
    val a = remember { Random.nextInt(13, 40) }
    val b = remember { Random.nextInt(3, 10) }
    val c = remember { Random.nextInt(11, 99) }
    val answer = a * b - c
    var input by remember { mutableStateOf("") }
    var left by remember { mutableIntStateOf(20) }

    LaunchedEffect(Unit) {
        while (left > 0) { delay(1000); left-- }
        onFail("Trop lent 🐢")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test de sobriété") },
        text = {
            Column {
                Text("Résous ça en 20 secondes :")
                Text(
                    "$a × $b − $c = ?",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
                LinearProgressIndicator(
                    progress = { left / 20f },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { v -> input = v.filter { it.isDigit() || it == '-' } },
                    label = { Text("Ta réponse") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (input.trim().toIntOrNull() == answer) onSuccess() else onFail("Raté, c'était $answer 🍺")
            }) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
    )
}

@Composable
private fun UpdateDialog(update: Updater.Update, onInstall: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { AppIcon(48.dp) },
        title = { Text("Dr Send ${update.versionName} est dispo") },
        text = { Text(update.notes.ifBlank { "Une nouvelle version est disponible." }) },
        confirmButton = { Button(onClick = onInstall) { Text("Installer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Plus tard") } },
    )
}

// =====================================================================
//  Utilitaires
// =====================================================================

private fun hhmm(t: Long): String = SimpleDateFormat("HH:mm", Locale.FRANCE).format(t)

private fun remaining(ms: Long): String {
    val min = (ms / 60_000).coerceAtLeast(0)
    return if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
}

private fun Context.toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
