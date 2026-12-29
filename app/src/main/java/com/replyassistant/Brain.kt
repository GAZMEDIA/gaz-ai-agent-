package com.replyassistant

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * The one place that talks to an AI model. Uses the model on the phone unless the user has
 * switched on the online AI and saved a key.
 */
object Brain {
    private const val IDLE_MINUTES = 3L

    // One worker: the phone can only run one local answer at a time.
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val main = Handler(Looper.getMainLooper())

    // Only touched on [worker]. Loading takes many seconds, so the engine stays loaded between answers.
    private var engine: Engine? = null
    private var enginePath = ""
    private var unload: ScheduledFuture<*>? = null

    /** Why no answer is possible yet, or null when ready. */
    fun notReady(c: Context): String? = when {
        Prefs.online(c) -> null
        Prefs.offlineModelPath(c)?.let { File(it).exists() } == true -> null
        else -> "Open GAZ AI settings first: download the offline AI, or switch on the online AI."
    }

    /**
     * Answers the last of [turns]. [stillWanted] is checked just before starting, so old requests
     * don't hold up new ones. [done] runs on the main thread.
     */
    fun ask(c: Context, system: String, turns: List<Turn>, search: Boolean = false, stillWanted: () -> Boolean = { true }, done: (Result<String>) -> Unit) {
        val app = c.applicationContext
        worker.execute {
            if (!stillWanted()) return@execute
            val result = try {
                notReady(app)?.let { throw IllegalStateException(it) }
                val text = if (Prefs.online(app)) online(app, system, turns, search)
                else local(app, system, FriendText.fitTurns(turns, 3500))
                if (FriendText.stripThinking(text).isBlank()) throw IllegalStateException("The AI gave an empty answer. Try again.")
                Result.success(text)
            } catch (e: Exception) { Result.failure(e) }
            main.post { done(result) }
        }
    }

    /** Falls back to the phone's own AI when the online one can't be reached or is used up. */
    private fun online(c: Context, system: String, turns: List<Turn>, search: Boolean): String = try {
        OnlineAi.answer(c, system, FriendText.fitTurns(turns, 8000), search)
    } catch (e: OnlineAi.Unavailable) {
        val hasLocal = Prefs.offlineModelPath(c)?.let { File(it).exists() } == true
        if (search || !hasLocal) throw e
        // Online prompts can be longer than the small model accepts.
        local(c, system.take(6000), FriendText.fitTurns(turns, 3500))
    }

    private fun local(c: Context, system: String, turns: List<Turn>): String {
        unload?.cancel(false)
        try {
            val path = Prefs.offlineModelPath(c)!!
            val e = engine?.takeIf { enginePath == path } ?: run {
                release()
                val fresh = Engine(EngineConfig(modelPath = path, backend = Backend.CPU(), cacheDir = c.cacheDir.path))
                fresh.initialize()
                engine = fresh; enginePath = path
                fresh
            }
            val config = ConversationConfig(
                systemInstruction = Contents.of(system),
                initialMessages = turns.dropLast(1).map { if (it.fromUser) Message.user(it.text) else Message.model(it.text) },
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.8),
            )
            return e.createConversation(config).use { it.sendMessage(turns.last().text).toString().trim() }
        } catch (e: Exception) {
            release() // don't keep an engine that may be broken
            throw e
        } finally {
            unload = worker.schedule({ release() }, IDLE_MINUTES, TimeUnit.MINUTES)
        }
    }

    private fun release() {
        try { engine?.close() } catch (_: Exception) {}
        engine = null; enginePath = ""
    }
}
