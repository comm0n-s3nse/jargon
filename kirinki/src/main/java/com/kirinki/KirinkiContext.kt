package com.kirinki

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** What Kirinki heard: the text, and the language it settled on when left to tell ("" when it did not say). */
data class KirinkiHearing(val text: String, val language: String)

/** A loaded Kirinki model (a .kbin file). Calls are serialized on one thread, as the runtime's ABI asks. */
class KirinkiContext private constructor(private var ptr: Long) {
    private val scope = CoroutineScope(Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    /** [language] is a code such as "pt", or "auto". [verbatim] keeps fillers; false strips them (Kirinki's "clean"). */
    suspend fun hear(samples: FloatArray, language: String, verbatim: Boolean = true): KirinkiHearing =
        withContext(scope.coroutineContext) {
            require(ptr != 0L)
            val r = KirinkiLib.transcribe(ptr, samples, language, verbatim)
                ?: throw RuntimeException("kirinki: ${KirinkiLib.lastError()}")
            KirinkiHearing(r[0] ?: "", r[1] ?: "")
        }

    suspend fun release() = withContext(scope.coroutineContext) {
        if (ptr != 0L) {
            KirinkiLib.free(ptr)
            ptr = 0
        }
    }

    companion object {
        /** [threads] 0 lets the runtime choose the performance cores. */
        fun load(path: String, threads: Int = 0): KirinkiContext {
            val ptr = KirinkiLib.load(path, threads)
            if (ptr == 0L) throw RuntimeException("Couldn't load $path: ${KirinkiLib.lastError()}")
            return KirinkiContext(ptr)
        }

        fun version(): String = KirinkiLib.version()
    }
}

private object KirinkiLib {
    init {
        System.loadLibrary("kirinki_jni")
    }

    external fun load(path: String, threads: Int): Long
    external fun lastError(): String
    external fun free(ctx: Long)
    external fun transcribe(ctx: Long, audio: FloatArray, language: String, verbatim: Boolean): Array<String?>?
    external fun version(): String
}
