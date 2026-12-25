package kaizo.co.WhisperVoiceKeyboard.tune

import android.content.SharedPreferences
import com.whispercpp.whisper.WhisperContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One measured thread count: how long one speech-sized matrix multiply took, in microseconds. */
data class TuneStep(val threads: Int, val micros: Long)

/** What the tune has seen so far: the steps done, the thread count being timed now, and progress. */
data class TuneProgress(val steps: List<TuneStep>, val testing: Int?, val done: Int, val total: Int)

/**
 * Sizes up the phone without a model: times whisper.cpp's matrix multiply at a few thread counts
 * through the same picker the keyboard used per model, and keeps the winner for every model.
 * Measured on a ThinkPhone, Whisper Tiny, Parakeet Redux and Cohere Nano all peaked on exactly the
 * fast cores and all fell off the same cliff one efficiency core later, so the model is not a factor.
 */
object PhoneTune {
    // each thread count is timed twice, in two short passes, and the better pass counts: the first
    // launch after an install shares the cores with Android's own optimizing of the app, and one
    // busy moment must not pick a thread count the phone will live with
    const val PASS_MS = 220

    /**
     * Runs the tune, reporting every step as it lands, saves the result and returns it. The
     * decision is made among the fast cores only: on every phone measured, a thread on an
     * efficiency core made the real models 2 to 5 times slower, however a short benchmark at a
     * busy moment may come out. Two counts past the fast cores are timed as well, for the chart.
     */
    suspend fun run(prefs: SharedPreferences, totalCores: Int, onProgress: (TuneProgress) -> Unit): Int {
        val steps = mutableListOf<TuneStep>()
        var done = 0
        var total = 0
        val fast = Threads.fastCores(totalCores)
        val extra = (fast + 1..minOf(totalCores, fast + 2)).toList()
        suspend fun time(t: Int): Long {
            onProgress(TuneProgress(steps.toList(), t, done, total))
            val us = withContext(Dispatchers.Default) {
                minOf(WhisperContext.benchMatMul(t, PASS_MS), WhisperContext.benchMatMul(t, PASS_MS))
            }
            steps += TuneStep(t, us)
            return us
        }
        val best = pickThreads(fast, { d, t ->
            done = d; total = t + extra.size
            onProgress(TuneProgress(steps.toList(), null, done, total))
        }) { t -> time(t) }
        Threads.savePhone(prefs.edit(), best).apply()
        for (t in extra) {
            time(t)
            done++
            onProgress(TuneProgress(steps.toList(), null, done, total))
        }
        onProgress(TuneProgress(steps.toList(), null, total, total))
        return best
    }
}
