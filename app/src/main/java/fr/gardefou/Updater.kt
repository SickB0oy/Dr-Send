package fr.gardefou

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Mise à jour automatique hors Play Store.
 *
 * L'appli lit un petit fichier version.json sur ton serveur (ou GitHub Releases) :
 * {
 *   "versionCode": 2,
 *   "versionName": "0.2",
 *   "apkUrl": "https://…/DrSend-0.2.apk",
 *   "sha256": "…",
 *   "notes": "Ce qui change"
 * }
 * Si versionCode est plus grand que la version installée, l'APK est téléchargé,
 * son empreinte SHA-256 est vérifiée, puis il est installé via PackageInstaller.
 * Android refuse de toute façon une mise à jour signée avec une autre clé.
 */
object Updater {

    /**
     * Rempli automatiquement à la compilation sur GitHub :
     * https://github.com/<toi>/<dépôt>/releases/latest/download/version.json
     */
    val UPDATE_URL: String = BuildConfig.UPDATE_URL

    private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L
    const val ACTION_INSTALL_STATUS = "fr.gardefou.INSTALL_STATUS"

    data class Update(
        val versionCode: Long,
        val versionName: String,
        val apkUrl: String,
        val sha256: String,
        val notes: String,
    )

    fun currentVersionCode(ctx: Context): Long =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode

    fun currentVersionName(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"

    fun isCheckDue(prefs: Prefs): Boolean =
        System.currentTimeMillis() - prefs.lastUpdateCheck > CHECK_INTERVAL_MS

    /** Appel réseau : à lancer hors du thread principal. Renvoie null si déjà à jour. */
    fun fetchUpdate(ctx: Context): Update? {
        val conn = open(UPDATE_URL)
        val body = try { conn.inputStream.bufferedReader().readText() } finally { conn.disconnect() }
        val json = JSONObject(body)
        val update = Update(
            versionCode = json.getLong("versionCode"),
            versionName = json.getString("versionName"),
            apkUrl = json.getString("apkUrl"),
            sha256 = json.getString("sha256").lowercase().trim(),
            notes = json.optString("notes", ""),
        )
        return if (update.versionCode > currentVersionCode(ctx)) update else null
    }

    /** Télécharge, vérifie et lance l'installation. Hors du thread principal. */
    fun downloadAndInstall(ctx: Context, update: Update) {
        val file = File(ctx.cacheDir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")

        val conn = open(update.apkUrl)
        try {
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        digest.update(buf, 0, n)
                        output.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (hash != update.sha256) {
            file.delete()
            throw SecurityException("Fichier corrompu ou modifié (empreinte SHA-256 différente)")
        }
        install(ctx, file)
    }

    private fun install(ctx: Context, apk: File) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            // Android 12+ : installation sans confirmation quand c'est possible
            // (si l'appli s'est déjà installée elle-même une fois).
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val intent = Intent(ctx, UpdateReceiver::class.java).setAction(ACTION_INSTALL_STATUS)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(ctx, sessionId, intent, flags)
            session.commit(pending.intentSender)
        }
    }

    private fun open(url: String): HttpURLConnection {
        require(url.startsWith("https://")) { "Seules les adresses HTTPS sont acceptées" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Cache-Control", "no-cache")
            if (responseCode == 404) {
                disconnect()
                throw IllegalStateException("aucune version publiée pour l'instant")
            }
            if (responseCode !in 200..299) {
                disconnect()
                throw IllegalStateException("le serveur répond HTTP $responseCode")
            }
        }
    }
}
