package com.replyassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FriendTextTest {
    @Test fun splitsPlansAndFactsFromText() {
        val a = FriendText.parseAnswer("Got you.\nPLAN: 2026-12-30 09:00 | Call Ada\n- PLAN: 2026-12-30 14:30 | Gym\nREMEMBER: Works at a bank")
        assertEquals("Got you.", a.text)
        assertEquals(listOf("Call Ada", "Gym"), a.plans.map { it.title })
        assertEquals(FriendText.parseTime("2026-12-30 14:30"), a.plans[1].at)
        assertEquals(listOf("Works at a bank"), a.facts)
        assertNull(a.search)
    }

    @Test fun dropsImpossibleDatesAndKeepsOrdinarySentences() {
        val a = FriendText.parseAnswer("Remember: be kind.\nPLAN: 2026-02-31 09:00 | Nope\nPLAN: tomorrow")
        assertEquals("Remember: be kind.", a.text)
        assertTrue(a.plans.isEmpty() && a.facts.isEmpty())
    }

    @Test fun findsSearchAndRemovesThinkingAndCitations() {
        assertEquals("naira to dollar rate today", FriendText.parseAnswer("<think>hmm</think>SEARCH: naira to dollar rate today").search)
        assertEquals("It rained.", FriendText.parseAnswer("It rained【2†L6-L10】.").text)
    }

    @Test fun separatesTheReplyFromTheTalk() {
        val a = FriendText.parseAnswer("Too stiff, my bad.\nREPLY: \"I dey come,\ngive me 5 mins\"\n\nThat one is softer.")
        assertEquals("I dey come,\ngive me 5 mins", a.reply)
        assertEquals("Too stiff, my bad.\n\nThat one is softer.", a.text)
        assertNull(FriendText.parseAnswer("Just call her.").reply)
    }

    @Test fun learnsOnlyUsefulSamples() {
        val s = FriendText.mergeSamples(listOf("how far now"), listOf("ok", "how far now", "my otp is 4821", "I dey come abeg", "see https://x.y z"), 80)
        assertEquals(listOf("how far now", "I dey come abeg"), s)
    }

    @Test fun cleansReplies() {
        assertEquals("How far?", FriendText.cleanReply("\"How far?\""))
        assertEquals("I dey", FriendText.cleanReply("Me: I dey"))
        assertEquals("I'm going! What time?", FriendText.cleanReply("Okay... let's go.\nme: I'm going! What time?"))
        assertEquals("", FriendText.cleanReply(""))
        assertEquals("\"yes\" she said", FriendText.cleanReply("\"yes\" she said"))
    }

    @Test fun hidesCodesButNotNormalMessages() {
        assertTrue(FriendText.isSecret("Your verification code is 482913"))
        assertTrue(FriendText.isSecret("482-913 is your WhatsApp code"))
        assertTrue(FriendText.isSecret("OTP: 4821"))
        assertFalse(FriendText.isSecret("Meet me at 5, bring 2000"))
        assertFalse(FriendText.isSecret("I forgot my password again lol"))
    }

    @Test fun turnsAlternateAndStartWithUser() {
        val t = FriendText.fitTurns(listOf(Turn(false, "hi"), Turn(true, "a"), Turn(true, "b"), Turn(false, "c"), Turn(true, "d")), 100)
        assertEquals(listOf("a\nb", "c", "d"), t.map { it.text })
        assertEquals(listOf(true, false, true), t.map { it.fromUser })
    }

    @Test fun keepsNewestTurnsWithinLimit() {
        val t = FriendText.fitTurns(listOf(Turn(true, "x".repeat(50)), Turn(false, "y".repeat(50)), Turn(true, "last")), 60)
        assertEquals(listOf("last"), t.map { it.text })
    }
}
