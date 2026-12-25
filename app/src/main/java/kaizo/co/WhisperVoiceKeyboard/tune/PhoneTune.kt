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
    const val BUDGET_MS = 400

    /** Runs the tune, reporting every step as it lands, saves the result and returns it. */
    suspend fun run(prefs: SharedPreferences, totalCores: Int, onProgress: (TuneProgress) -> Unit): Int {
        val steps = mutableListOf<TuneStep>()
        var done = 0
        var total = 0
        // two past the fast cores, so the chart shows the cliff the fast-core filter is there to avoid
        val cores = minOf(totalCores, Threads.fastCores(totalCores) + 2)
        val best = pickThreads(cores, { d, t ->
            done = d; total = t
            onProgress(TuneProgress(steps.toList(), null, done, total))
        }) { t ->
            onProgress(TuneProgress(steps.toList(), t, done, total))
            val us = withContext(Dispatchers.Default) { WhisperContext.benchMatMul(t, BUDGET_MS) }
            steps += TuneStep(t, us)
            us
        }
        Threads.savePhone(prefs.edit(), best).apply()
        onProgress(TuneProgress(steps.toList(), null, total, total))
        return best
    }
}
