package kaizo.co.WhisperVoiceKeyboard

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Asks GitHub for the newest release and remembers the answer. The app never does this by itself
 * unless the person switched it on, and then only when settings open; About can also ask on demand. It only
 * reads the version and the release page's address; installing is the person's own step.
 */
object Updates {
    const val AUTO_KEY = "update_auto"
    const val TAG_KEY = "update_tag"
    const val URL_KEY = "update_url"
    const val AT_KEY = "update_checked_at"
    const val ASSETS_KEY = "update_assets"
    const val RELEASES = "https://github.com/comm0n-s3nse/jargon/releases"
    private const val LATEST = "https://api.github.com/repos/comm0n-s3nse/jargon/releases/latest"

    /** One file of a release: its name, size, address, and the SHA-256 GitHub reports for it (empty when it does not). */
    class Asset(val name: String, val size: Long, val url: String, val sha256: String)

    class Result(val tag: String, val url: String, val assets: List<Asset> = emptyList())

    /** Debug builds only: the version this copy pretends to be, so the update path can be walked. */
    @Volatile var pretendInstalled: String? = null

    /** The installed version name, or what a debug launch asked this copy to pretend. */
    fun installedVersion(context: Context): String = pretendInstalled ?: try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }

    /**
     * The APK of [r] this copy should take: the one with the model inside for a copy that has one, the
     * no-model one otherwise, by the asset names the releases have used since 1.0.
     */
    fun assetFor(r: Result, bundled: Boolean): Asset? =
        r.assets.firstOrNull { it.name.endsWith(".apk") && it.name.endsWith("-nomodel.apk") != bundled }

    /** An F-Droid copy is signed by F-Droid: a GitHub APK would not install over it, so it gets no update of its own. */
    fun installedFromFdroid(context: Context): Boolean = try {
        val pm = context.packageManager
        val installer = if (android.os.Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(context.packageName).installingPackageName
        else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
        installer == "org.fdroid.fdroid" || installer == "org.fdroid.basic"
    } catch (e: Exception) {
        false
    }

    // stored one asset per line, tab-separated: name, size, url, sha256 (plain text, so a unit test can read it too)
    fun parseAssets(stored: String): List<Asset> = stored.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        val f = line.split('\t')
        if (f.size < 4) null else Asset(f[0], f[1].toLongOrNull() ?: 0L, f[2], f[3])
    }

    fun storeAssets(assets: List<Asset>): String =
        assets.joinToString("\n") { listOf(it.name, it.size.toString(), it.url, it.sha256).joinToString("\t") }

    /** Fetches the latest release and stores it; throws on any failure. */
    suspend fun check(prefs: SharedPreferences): Result = withContext(Dispatchers.IO) {
        val conn = URL(LATEST).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "jargon-keyboard")
        try {
            if (conn.responseCode != 200) throw IllegalStateException("HTTP ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val assets = json.optJSONArray("assets")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val a = arr.getJSONObject(i)
                    // GitHub reports "sha256:<hex>" for each file; the install checks the file against it
                    Asset(
                        a.getString("name"), a.optLong("size"), a.getString("browser_download_url"),
                        a.optString("digest").removePrefix("sha256:").lowercase(),
                    )
                }
            }.orEmpty()
            val result = Result(json.getString("tag_name"), json.optString("html_url", RELEASES), assets)
            prefs.edit()
                .putString(TAG_KEY, result.tag)
                .putString(URL_KEY, result.url)
                .putString(ASSETS_KEY, storeAssets(assets))
                .putLong(AT_KEY, System.currentTimeMillis())
                .apply()
            result
        } finally {
            conn.disconnect()
        }
    }

    /** Whether opening settings should ask now: whenever the switch is on. */
    fun due(prefs: SharedPreferences): Boolean = prefs.getBoolean(AUTO_KEY, false)

    /** The remembered newer release, if the last answer was newer than [installed]. */
    fun available(prefs: SharedPreferences, installed: String): Result? {
        val tag = prefs.getString(TAG_KEY, null) ?: return null
        if (!isNewer(tag, installed)) return null
        val assets = try { parseAssets(prefs.getString(ASSETS_KEY, null) ?: "[]") } catch (e: Exception) { emptyList() }
        return Result(tag, prefs.getString(URL_KEY, null) ?: RELEASES, assets)
    }

    /** "v1.2" is newer than "1.1.3"; anything that is not numbers and dots compares as 0. */
    fun isNewer(tag: String, installed: String): Boolean {
        val a = parts(tag)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
        .split('.').map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
}
