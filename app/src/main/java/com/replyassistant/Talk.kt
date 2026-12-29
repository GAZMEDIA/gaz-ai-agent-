package com.replyassistant

import android.annotation.SuppressLint
import android.content.Context

/** The chat with another person that is open on screen. */
data class ScreenChat(val pkg: String, val app: String, val title: String, val transcript: String) {
    fun sameAs(other: ScreenChat?) = other != null && pkg == other.pkg && title == other.title
}

/**
 * A conversation with GAZ. With a [chat] it is about what to say there and lasts while that chat is
 * open; without one it is the ongoing, saved conversation. Use from the main thread.
 */
class Talk private constructor(private val c: Context, var chat: ScreenChat?) {
    enum class State { IDLE, THINKING, SEARCHING }

    var state = State.IDLE; private set
    var error: String? = null; private set
    val listeners = mutableSetOf<() -> Unit>()

    private val ownTurns = mutableListOf<Turn>()
    private var closed = false

    val turns: List<Turn> get() = if (chat == null) FriendStore.turns(c) else ownTurns.toList()

    /** True once the user has said something here themselves. */
    val userSpoke get() = turns.any { it.fromUser && it.text != SUGGEST }

    fun say(text: String) {
        if (state != State.IDLE || text.isBlank()) return
        add(Turn(true, text.trim()))
        think()
    }

    /** Asks for a first idea of what to reply. */
    fun suggest() = say(SUGGEST)

    /** Answers the user's last message, for example again after an error. */
    fun think() {
        val all = turns
        val last = all.lastOrNull()
        if (state != State.IDLE || last?.fromUser != true) return
        Brain.notReady(c)?.let { update(State.IDLE, it); return }
        val online = Prefs.online(c)
        val open = chat
        // The small model on the phone can't follow the friend rules and write a reply at once.
        val replyOnly = open != null && !online
        val system = if (replyOnly) AiClient.replyPrompt(open!!.app, open.title, Prefs.aboutMe(c).take(500), VoiceStore.examples(c, 700)) +
            AiClient.discussReply(open.transcript.takeLast(1800))
        else AiClient.friendPrompt(
            aboutMe = Prefs.aboutMe(c).take(if (online) 1500 else 500),
            voice = VoiceStore.examples(c, if (online) 2000 else 300),
            facts = MemoryStore.all(c).takeLast(if (online) 40 else 12),
            // The free online plan and the small model both limit how much fits. While replying to one
            // person, other people's chats stay out so they can't slip into the reply.
            chats = when {
                open != null -> ""
                online -> RecentChatStore.forFriend(c, last.text, 6, 5000)
                else -> RecentChatStore.forFriend(c, last.text, 2, 1400)
            },
            plan = PlanStore.text(c).take(if (online) 1500 else 400),
            canSearch = online,
            open = open?.copy(transcript = open.transcript.takeLast(4000)),
        )
        val forModel = all.map {
            if (it.reply == null) it else Turn(false, if (replyOnly) it.reply else (it.text + "\nREPLY: " + it.reply).trim())
        }
        update(State.THINKING)
        Brain.ask(c, system, forModel, stillWanted = { !closed }) { result ->
            if (closed) return@ask
            result.onSuccess { raw ->
                if (replyOnly) { finish(Answer("", emptyList(), emptyList(), null, FriendText.cleanReply(raw))); return@onSuccess }
                val answer = FriendText.parseAnswer(raw)
                when {
                    // Nobody but the other person has spoken, so only take a reply from this answer.
                    last.text == SUGGEST -> finish(Answer(answer.text, emptyList(), emptyList(), null, answer.reply))
                    answer.search != null && online -> search(answer.search)
                    else -> finish(answer)
                }
            }.onFailure { update(State.IDLE, it.message) }
        }
    }

    private fun search(query: String) {
        update(State.SEARCHING)
        Brain.ask(c, AiClient.searchPrompt(), listOf(Turn(true, query)), search = true, stillWanted = { !closed }) { result ->
            if (closed) return@ask
            result.onSuccess {
                // Web pages may not change the user's plan or memories, so only the text is used.
                finish(Answer("🔎 " + FriendText.parseAnswer(it).text, emptyList(), emptyList(), null, null))
            }.onFailure { update(State.IDLE, "I couldn't search the web. " + it.message) }
        }
    }

    private fun finish(answer: Answer) {
        MemoryStore.add(c, answer.facts)
        val notes = answer.facts.joinToString("") { "\n📝 I'll remember: $it" }
        var text = (answer.text + notes).trim()
        if (text.isEmpty() && answer.reply == null) {
            text = if (answer.plans.isEmpty()) "Sorry, I lost my words there. Say that again?" else "Here's what I'd put on your plan:"
        }
        add(Turn(false, text, answer.plans, answer.reply))
        update(State.IDLE)
    }

    fun clear() { FriendStore.clear(c); update(State.IDLE) }

    private fun add(turn: Turn) { if (chat == null) FriendStore.add(c, turn) else ownTurns.add(turn) }

    private fun update(s: State, problem: String? = null) { state = s; error = problem; listeners.toList().forEach { it() } }

    /** Drops any answer still on its way. */
    fun close() { closed = true; listeners.clear() }

    @SuppressLint("StaticFieldLeak") // holds the application context only
    companion object {
        /** Stands in for the user when GAZ offers a reply by itself. Never shown. */
        const val SUGGEST = "Suggest what I should say next in this chat."

        private var main: Talk? = null
        fun main(c: Context) = main ?: Talk(c.applicationContext, null).also { main = it }
        fun about(c: Context, chat: ScreenChat) = Talk(c.applicationContext, chat)
    }
}
