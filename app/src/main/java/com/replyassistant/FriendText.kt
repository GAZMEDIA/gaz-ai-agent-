package com.replyassistant

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

/** One message between the user and GAZ. [plans] are schedule items and [reply] a message to send that GAZ proposed with it. */
data class Turn(val fromUser: Boolean, val text: String, val plans: List<PlanItem> = emptyList(), val reply: String? = null)

/** One thing on the user's schedule. */
data class PlanItem(val at: Long, val title: String)

/** A model answer: the [text] to show, plus what it asked the app to do. */
data class Answer(val text: String, val plans: List<PlanItem>, val facts: List<String>, val search: String?, val reply: String?)

/** Text handling with no Android dependencies, so it can be unit tested. */
object FriendText {
    private val planLine = Regex("""^[\s*\-•]*PLAN:\s*(\d{4}-\d{2}-\d{2})[ T](\d{1,2}:\d{2})\s*\|\s*(.+?)[\s*]*$""", RegexOption.IGNORE_CASE)
    private val factLine = Regex("""^[\s*\-•]*REMEMBER:\s*(.+?)[\s*]*$""")
    private val searchLine = Regex("""^[\s*\-•]*SEARCH:\s*(.+?)[\s*]*$""")
    private val replyLine = Regex("""^[\s*\-•]*REPLY:[\s*]*(.*)$""")
    private val commandLine = Regex("""^[\s*\-•]*(PLAN|REMEMBER|SEARCH|REPLY):.*$""")
    private val citation = Regex("""【[^】]*】""")
    private val thinking = Regex("""<think>.*?(</think>|$)""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val meLabel = Regex("""(?im)^\s*me:\s*""")
    private val secretWords = Regex("""\b(otp|passcode|password|pin|cvv|(verification|security|confirmation|login|one[- ]time) (code|password))\b""", RegexOption.IGNORE_CASE)
    private val codeWord = Regex("""\bcode\b""", RegexOption.IGNORE_CASE)
    private val codeDigits = Regex("""\b\d{3}[- ]?\d{3}\b|\b\d{4,8}\b""")

    /** Splits a model answer into what the user reads and the instructions it left for the app. */
    fun parseAnswer(raw: String): Answer {
        val plans = mutableListOf<PlanItem>()
        val facts = mutableListOf<String>()
        var search: String? = null
        val reply = mutableListOf<String>()
        var inReply = false
        val kept = stripThinking(raw).replace(citation, "").lines().filter { line ->
            val replyStart = replyLine.matchEntire(line)
            // A reply may run over several lines, up to an empty line or the next instruction.
            if (inReply && line.isNotBlank() && !commandLine.matches(line)) { reply.add(line.trim()); return@filter false }
            inReply = replyStart != null && reply.isEmpty()
            if (inReply) replyStart?.groupValues?.get(1)?.takeIf { it.isNotBlank() }?.let { reply.add(it.trim()) }
            planLine.matchEntire(line)?.let { m ->
                parseTime(m.groupValues[1] + " " + m.groupValues[2])?.let { plans.add(PlanItem(it, m.groupValues[3].take(120))) }
            }
            factLine.matchEntire(line)?.let { m -> if (!isSecret(m.groupValues[1])) facts.add(m.groupValues[1].take(160)) }
            searchLine.matchEntire(line)?.let { m -> if (search == null) search = m.groupValues[1].take(200) }
            !commandLine.matches(line) && !planLine.matches(line)
        }
        return Answer(kept.joinToString("\n").trim(), plans.distinct(), facts.distinct().take(3), search, reply.joinToString("\n").let(::cleanReply).ifBlank { null })
    }

    fun parseTime(text: String): Long? = try {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { isLenient = false }.parse(text.trim())?.time
    } catch (_: ParseException) { null }

    fun stripThinking(raw: String) = raw.replace(thinking, "").trim()

    /** A reply meant to be sent as is: no labels and no surrounding quotes. */
    fun cleanReply(raw: String): String {
        // Small models sometimes chat first and then label the message "Me:".
        val t = stripThinking(raw).split(meLabel).lastOrNull { it.isNotBlank() }.orEmpty().trim()
        return if (t.length > 1 && t.first() in "\"“" && t.last() in "\"”") t.substring(1, t.length - 1).trim() else t
    }

    /** Adds the user's [new] messages to [old] writing samples. Skips one-word, very long and repeated ones. */
    fun mergeSamples(old: List<String>, new: List<String>, max: Int): List<String> {
        val good = new.map { it.replace("\n", " ").trim() }.filter { it.length in 6..200 && ' ' in it && !isSecret(it) && "://" !in it }
        return (old + good.filter { it !in old }).distinct().takeLast(max)
    }

    /** Login codes and passwords must never be stored or shown to an AI. */
    fun isSecret(line: String) =
        (secretWords.containsMatchIn(line) && line.any { it.isDigit() }) ||
            (codeWord.containsMatchIn(line) && codeDigits.containsMatchIn(line))

    /**
     * Models need turns that start with the user and alternate. Keeps the newest turns that
     * fit in [maxChars], and always keeps the last one.
     */
    fun fitTurns(turns: List<Turn>, maxChars: Int): List<Turn> {
        val out = ArrayDeque<Turn>()
        var used = 0
        for (t in turns.asReversed()) {
            if (out.isNotEmpty() && used + t.text.length > maxChars) break
            used += t.text.length
            val next = out.firstOrNull()
            if (next != null && next.fromUser == t.fromUser) out[0] = Turn(t.fromUser, t.text + "\n" + next.text)
            else out.addFirst(Turn(t.fromUser, t.text.take(maxChars)))
        }
        while (out.isNotEmpty() && !out.first().fromUser) out.removeFirst()
        return out.toList()
    }
}
