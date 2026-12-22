package com.llamacpp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * A loaded llama.cpp language model (a GGUF file), used for one short exchange at a time: a system
 * instruction, a user message, the reply. Nothing is remembered between calls. Calls are serialized
 * on one thread.
 */
class LlmContext private constructor(private var ptr: Long) {
    private val scope = CoroutineScope(Executors.newSingleThreadExecutor().asCoroutineDispatcher())

    /** The model's reply to [user] under the [system] instruction, at most [maxTokens] tokens long. */
    suspend fun complete(system: String, user: String, maxTokens: Int = 256): String =
        withContext(scope.coroutineContext) {
            require(ptr != 0L)
            val bytes = LlmLib.complete(ptr, system.toByteArray(), user.toByteArray(), maxTokens)
                ?: throw RuntimeException("llm failed: ${LlmLib.lastError()}")
            String(bytes, Charsets.UTF_8)
        }

    /** The model's continuation of [prompt], already written in the model's own format, at most [maxTokens] long. */
    suspend fun completeRaw(prompt: String, maxTokens: Int = 256): String =
        withContext(scope.coroutineContext) {
            require(ptr != 0L)
            val bytes = LlmLib.completeRaw(ptr, prompt.toByteArray(), maxTokens)
                ?: throw RuntimeException("llm failed: ${LlmLib.lastError()}")
            String(bytes, Charsets.UTF_8)
        }

    suspend fun release() = withContext(scope.coroutineContext) {
        if (ptr != 0L) {
            LlmLib.free(ptr)
            ptr = 0
        }
    }

    companion object {
        /** Loads the model with [threads] for inference and room for [contextTokens] of prompt plus reply. */
        fun load(path: String, threads: Int, contextTokens: Int = 1024): LlmContext {
            val ptr = LlmLib.load(path, threads, contextTokens)
            if (ptr == 0L) throw RuntimeException("Couldn't load $path: ${LlmLib.lastError()}")
            return LlmContext(ptr)
        }
    }
}

private object LlmLib {
    init {
        System.loadLibrary("llm_jni")
    }

    external fun load(path: String, threads: Int, nCtx: Int): Long
    external fun lastError(): String
    external fun free(ctx: Long)
    external fun complete(ctx: Long, system: ByteArray, user: ByteArray, maxTokens: Int): ByteArray?
    external fun completeRaw(ctx: Long, prompt: ByteArray, maxTokens: Int): ByteArray?
}
