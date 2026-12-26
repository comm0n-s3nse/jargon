package kaizo.co.WhisperVoiceKeyboard

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Brings a newer release in without the browser: Android's download manager fetches the APK of the
 * release (the one with or without the model, as this copy is), the file is checked against the
 * SHA-256 GitHub reports and against this copy's own signing key and package, and then the system
 * installer is opened on it. The installer still asks, and Android's own scan still runs; what goes
 * is the browser, the Downloads folder and the hunt for the right file. An F-Droid copy never gets
 * here (see [Updates.installedFromFdroid]).
 */
class Updater(private val context: Context) {
    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val prefs = context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    private val dir get() = File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }

    sealed interface State {
        data object Idle : State
        data class Running(val percent: Int) : State
        data class Done(val file: File) : State
        data class Failed(val reason: String) : State
    }

    private fun fileFor(asset: Updates.Asset) = File(dir, asset.name)

    /** Starts the download, or does nothing when the file is already here whole. */
    fun start(asset: Updates.Asset) {
        require(asset.url.startsWith("https://")) { "updates are only downloaded over https" }
        val f = fileFor(asset)
        if (f.exists() && (asset.size <= 0 || f.length() == asset.size)) return
        f.delete()
        val request = DownloadManager.Request(Uri.parse(asset.url))
            .setTitle(context.getString(R.string.app_name) + " " + asset.name)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, "updates", asset.name)
        prefs.edit().putLong(KEY, dm.enqueue(request)).apply()
    }

    fun poll(asset: Updates.Asset): State {
        val f = fileFor(asset)
        val id = prefs.getLong(KEY, -1L)
        if (id < 0) return if (f.exists() && (asset.size <= 0 || f.length() == asset.size)) State.Done(f) else State.Idle
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) {
                prefs.edit().remove(KEY).apply()
                return if (f.exists() && f.length() == asset.size) State.Done(f) else State.Idle
            }
            return when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> { prefs.edit().remove(KEY).apply(); State.Done(f) }
                DownloadManager.STATUS_FAILED -> {
                    prefs.edit().remove(KEY).apply()
                    State.Failed("error " + c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)))
                }
                else -> {
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    State.Running(if (total > 0) (done * 100 / total).toInt() else 0)
                }
            }
        }
    }

    fun cancel() {
        val id = prefs.getLong(KEY, -1L)
        if (id >= 0) dm.remove(id)
        prefs.edit().remove(KEY).apply()
    }

    /**
     * Why [file] must not be installed, or null when it checks out: its SHA-256 against what GitHub
     * reported, its package against this one, its signing key against this copy's. A debug copy
     * reports the last two and goes on, since it is signed with the debug key and named .debug.
     */
    suspend fun problemWith(file: File, asset: Updates.Asset): String? = withContext(Dispatchers.IO) {
        if (asset.sha256.isNotEmpty()) {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
            }
            val got = md.digest().joinToString("") { "%02x".format(it) }
            if (got != asset.sha256) return@withContext context.getString(R.string.update_bad_checksum)
        }
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val theirs = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: return@withContext context.getString(R.string.update_not_an_apk)
        val ours = pm.getPackageInfo(context.packageName, flags)
        if (theirs.packageName != context.packageName) {
            if (!debuggable) return@withContext context.getString(R.string.update_other_app)
            Log.w(TAG, "debug copy: the update is ${theirs.packageName}, this is ${context.packageName}; going on")
        }
        if (!sameSigner(theirs.signers(), ours.signers())) {
            if (!debuggable) return@withContext context.getString(R.string.update_other_key)
            Log.w(TAG, "debug copy: the update is signed with another key; going on")
        }
        null
    }

    private fun android.content.pm.PackageInfo.signers(): List<Signature> =
        if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners?.toList().orEmpty()
        else @Suppress("DEPRECATION") signatures?.toList().orEmpty()

    private fun sameSigner(a: List<Signature>, b: List<Signature>): Boolean =
        a.isNotEmpty() && a.map { it.toCharsString() }.toSet() == b.map { it.toCharsString() }.toSet()

    /** Whether Android lets this app open the installer; if not, [askPermission] opens the switch. */
    fun mayInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun askPermission() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /**
     * Opens the system installer on [file]: the install action, which only the installer answers (a
     * plain view of an APK can bring up a chooser when another app, Termux for one, also claims the
     * type), with the view as the fallback on a phone that no longer answers the install action.
     */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        @Suppress("DEPRECATION")
        val direct = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            .addFlags(flags)
        try {
            context.startActivity(direct)
        } catch (e: android.content.ActivityNotFoundException) {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(flags)
            )
        }
    }

    /** Throws away downloaded installers that are not newer than what runs now. */
    fun sweep(installed: String) {
        dir.listFiles()?.forEach { f ->
            val v = Regex("""jargon-([0-9.]+)(-nomodel)?\.apk""").find(f.name)?.groupValues?.get(1)
            if (v == null || !Updates.isNewer(v, installed)) f.delete()
        }
    }

    companion object {
        private const val TAG = "Updater"
        private const val KEY = "update_download_id"
    }
}
