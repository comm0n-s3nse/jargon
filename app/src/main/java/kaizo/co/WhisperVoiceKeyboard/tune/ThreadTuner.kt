package kaizo.co.WhisperVoiceKeyboard.tune

import android.content.SharedPreferences
import java.io.File

/**
 * Which thread count whisper uses. More threads is not faster: on a phone with mixed cores,
 * using all of them lets a slow or busy core hold up every pass (measured on a OnePlus 15:
 * 8 threads took up to 3x longer than 6). So the keyboard times itself once and keeps the
 * fastest setting.
 */
object Threads {
    // set while a tune is running; still set at the next start means the tune never finished
    const val TUNING_STARTED = "tuning_started"

    // One value for the phone. Measured on a ThinkPhone (2026-12-25), Whisper Tiny, Parakeet Redux
    // and Cohere Nano all ran fastest on exactly the fast cores and all slowed 2 to 5 times the
    // moment an efficiency core joined, so the model is not a factor. The welcome screen sets this
    // without a model; an upgraded install sets it the first time the keyboard tunes.
    private const val PHONE_TUNED = "tuned_threads_phone"

    // older builds kept one tuned value per model; still read when the phone has none
    private const val TUNED_PREFIX = "tuned_threads_"

    // older builds kept a single value for whichever model was tuned last
    private const val LEGACY_TUNED = "tuned_threads"
    private const val LEGACY_TUNED_MODEL = "tuned_model"

    // used until the first tune has run
    private const val UNTUNED_DEFAULT = 4

    private var fastCoresCache = 0

    /**
     * How many cores are worth using: the ones near the fastest core's speed. The efficiency
     * cores of a big.LITTLE chip are left out, because a pass waits for its slowest thread
     * (on a ThinkPhone, 6 to 8 threads ran 5 to 50 times slower than 4). Needs no permission;
     * if the speeds cannot be read, half the cores is the cautious guess.
     */
    fun fastCores(totalCores: Int): Int {
        if (fastCoresCache > 0) return fastCoresCache
        val speeds = (0 until totalCores).mapNotNull { cpu ->
            try {
                File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq").readText().trim().toInt()
            } catch (e: Exception) {
                null
            }
        }
        val fast = if (speeds.size == totalCores) fastCoreCount(speeds) else maxOf(2, totalCores / 2)
        fastCoresCache = fast.coerceIn(1, totalCores)
        return fastCoresCache
    }

    /** What to use when there is no tuned value, or tuning could not finish. */
    fun safeDefault(totalCores: Int): Int = minOf(UNTUNED_DEFAULT, fastCores(totalCores))

    /**
     * The phone's tuned thread count, or 0 if it has not been tuned. A saved count above the fast
     * cores (a tune taken at a busy moment, by a build before the cap) counts as no tune, so the
     * phone is timed again rather than living with it.
     */
    fun tunedPhone(prefs: SharedPreferences, cap: Int = defaultCap()): Int {
        val v = prefs.getInt(PHONE_TUNED, 0)
        return if (v > cap) 0 else v
    }

    /** The most threads a saved tune may claim: the phone's fast cores. Tests pass their own. */
    fun defaultCap(): Int = fastCores(Runtime.getRuntime().availableProcessors())

    fun savePhone(edit: SharedPreferences.Editor, threads: Int): SharedPreferences.Editor =
        edit.putInt(PHONE_TUNED, threads)

    /** The tuned thread count for [modelId]: the phone's, else the model's own, or 0 if neither. */
    fun tuned(prefs: SharedPreferences, modelId: String, cap: Int = defaultCap()): Int {
        val phone = tunedPhone(prefs, cap)
        if (phone > 0) return phone
        val own = prefs.getInt(TUNED_PREFIX + modelId, 0)
        if (own > 0) return own
        val legacy = prefs.getInt(LEGACY_TUNED, 0)
        return if (legacy > 0 && prefs.getString(LEGACY_TUNED_MODEL, null) == modelId) legacy else 0
    }

    fun saveTuned(edit: SharedPreferences.Editor, modelId: String, threads: Int): SharedPreferences.Editor =
        edit.putInt(TUNED_PREFIX + modelId, threads)

    /** Forgets every model's tuned value, so each is timed again the next time it loads. */
    fun forgetTuned(prefs: SharedPreferences, edit: SharedPreferences.Editor): SharedPreferences.Editor {
        for (key in prefs.all.keys) {
            if (key.startsWith(TUNED_PREFIX) || key == PHONE_TUNED || key == LEGACY_TUNED || key == LEGACY_TUNED_MODEL) edit.remove(key)
        }
        return edit
    }

    // an explicit choice in settings wins, then the model's tuned value, then a safe guess
    fun effective(prefs: SharedPreferences, userKey: String, cores: Int, modelId: String? = null, cap: Int = defaultCap()): Int {
        if (prefs.contains(userKey)) return prefs.getInt(userKey, cores).coerceIn(1, cores)
        val tuned = if (modelId != null) tuned(prefs, modelId, cap) else 0
        return (if (tuned > 0) tuned else safeDefault(cores)).coerceIn(1, cores)
    }

    fun needsTuning(prefs: SharedPreferences, userKey: String, modelId: String, cap: Int = defaultCap()): Boolean =
        !prefs.contains(userKey) && tuned(prefs, modelId, cap) <= 0
}

/** Cores whose top speed (kHz) is within 70% of the fastest core's. */
fun fastCoreCount(maxFreqsKhz: List<Int>): Int {
    val top = maxFreqsKhz.maxOrNull() ?: return 0
    return maxFreqsKhz.count { it >= top * 0.7 }
}

/**
 * Times a few thread counts and returns a good one. Tries 2, 4, 6, 8 and all cores (up to
 * [cores], which should be the fast cores), then the two neighbors of the winner. [timeMs]
 * runs one trial at that thread count and returns how long it took. Anything within 10% of
 * the fastest counts as equally fast, and the fewest threads among those wins: a smaller
 * thread count holds up better when other apps compete for the cores, and draws less power.
 */
suspend fun pickThreads(
    cores: Int,
    onProgress: (done: Int, total: Int) -> Unit,
    timeMs: suspend (threads: Int) -> Long,
): Int {
    val coarse = (listOf(2, 4, 6, 8) + cores).filter { it in 1..cores }.distinct().sorted()
    val total = coarse.size + 2
    val results = LinkedHashMap<Int, Long>()
    var done = 0

    for (t in coarse) {
        results[t] = timeMs(t)
        onProgress(++done, total)
    }
    val best = results.entries.minByOrNull { it.value }!!.key
    for (t in listOf(best - 1, best + 1)) {
        if (t in 1..cores && t !in results) results[t] = timeMs(t)
        onProgress(++done, total)
    }
    val fastest = results.getValue(results.entries.minByOrNull { it.value }!!.key)
    return results.entries.filter { it.value <= fastest * 1.10 }.minOf { it.key }
}
