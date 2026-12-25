package kaizo.co.WhisperVoiceKeyboard.models

import android.os.Build
import android.util.Log
import java.io.File

/** The instruction-set features listed on the "Features" line of /proc/cpuinfo. */
fun parseCpuFeatures(cpuinfo: String): Set<String> =
    cpuinfo.lineSequence()
        .firstOrNull { it.startsWith("Features") }
        ?.substringAfter(':')
        ?.trim()
        ?.split(Regex("\\s+"))
        ?.filter { it.isNotEmpty() }
        ?.toSet()
        .orEmpty()

object CpuFeatures {
    /** Debug builds only: behave as a chip without the 8-bit instructions, to see that path. */
    @Volatile var pretendNoGguf = false

    private val features: Set<String> by lazy {
        val t0 = System.nanoTime()
        try {
            parseCpuFeatures(File("/proc/cpuinfo").readText())
        } catch (e: Exception) {
            emptySet()
        }.also {
            Log.i("CpuFeatures", "read /proc/cpuinfo in ${(System.nanoTime() - t0) / 1000} us: $it")
        }
    }

    /**
     * The parakeet.cpp and transcribe.cpp engines (GGUF models) are built for dot-product ("asimddp") and half-precision ("asimdhp")
     * instructions. A phone without them would crash with an illegal-instruction error, so it
     * is not offered parakeet models; whisper runs everywhere.
     */
    fun supportsGguf(): Boolean =
        !pretendNoGguf && Build.SUPPORTED_ABIS[0] == "arm64-v8a" && "asimddp" in features && "asimdhp" in features
}
