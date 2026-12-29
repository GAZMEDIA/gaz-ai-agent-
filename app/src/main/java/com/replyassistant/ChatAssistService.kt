package com.replyassistant

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.SharedPreferences
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast

/**
 * Reads the chat that is open on screen and runs the floating GAZ bubble, where the user can talk
 * about what to say. Nothing is sent unless the user taps "Send".
 */
class ChatAssistService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private lateinit var gaz: FloatingGaz
    private var lastSignature = ""      // last conversation state we handled
    private var talk: Talk? = null      // about the chat on screen

    private val analyzeRunnable = Runnable { analyzeScreen() }
    private val prefsChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> applyPause() }

    private data class Line(val me: Boolean, val text: String)
    private class OpenChat(val chat: ScreenChat, val root: AccessibilityNodeInfo, val input: AccessibilityNodeInfo, val mine: List<String>, val theirTurn: Boolean)

    override fun onServiceConnected() {
        gaz = FloatingGaz(this, onOpen = ::talkForScreen, onUse = ::useReply, onCopy = { copy(it) })
        Prefs.listen(this, prefsChanged)
        applyPause()
    }

    private fun applyPause() {
        if (Prefs.paused(this)) { gaz.hideAll(); dropTalk() } else gaz.showBubble()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || Prefs.paused(this)) return
        // Wait until the screen stops changing for a moment, then read it once.
        main.removeCallbacks(analyzeRunnable)
        main.postDelayed(analyzeRunnable, 700)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        main.removeCallbacks(analyzeRunnable)
        if (::gaz.isInitialized) { Prefs.unlisten(this, prefsChanged); gaz.hideAll(); dropTalk() }
        super.onDestroy()
    }

    // ------------------------------------------------------------------ reading the chat

    /** The supported messaging app on screen, even while GAZ's own window or a keyboard is in front. */
    private fun chatRoot(): AccessibilityNodeInfo? = windows
        .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.maxByOrNull { it.layer }
        ?.root?.takeIf { it.packageName?.toString() in CHAT_APPS }

    private fun readChat(): OpenChat? {
        val root = chatRoot() ?: return null
        val pkg = root.packageName.toString()
        val input = findInput(root) ?: return null // a chat list or profile, not a chat
        val dm = resources.displayMetrics
        val inputRect = Rect().also { input.getBoundsInScreen(it) }
        val lines = mutableListOf<Line>()
        collectMessages(root, dm.widthPixels, (dm.heightPixels * 0.11).toInt(), inputRect.top, lines)
        if (lines.isEmpty()) return null
        val recent = lines.takeLast(20)
        val transcript = recent.joinToString("\n") { (if (it.me) "Me: " else "Them: ") + it.text }
        return OpenChat(ScreenChat(pkg, appName(pkg), findTitle(root, dm.heightPixels), transcript), root, input, recent.filter { it.me }.map { it.text }, !recent.last().me)
    }

    private fun analyzeScreen() {
        val open = readChat()
        if (open == null) { if (!gaz.isOpen) dropTalk(); lastSignature = ""; return }
        val chat = open.chat
        val signature = chat.pkg + "|" + chat.title + "|" + chat.transcript.lines().takeLast(4)
        if (signature == lastSignature) return
        lastSignature = signature
        RecentChatStore.save(this, chat.app, chat.title, chat.transcript)

        VoiceStore.learn(this, open.mine)

        val current = talk
        if (current != null && chat.sameAs(current.chat) && gaz.isOpen && current.userSpoke) {
            current.chat = chat // keep the discussion going, with the newest messages
            return
        }
        // Don't swap the window to another conversation while the user is using it.
        if (gaz.isOpen && (current == null || !chat.sameAs(current.chat))) return
        dropTalk()
        if (!open.theirTurn || Brain.notReady(this) != null) { if (gaz.isOpen) gaz.show(startTalk(chat)); return }
        val fresh = startTalk(chat)
        if (gaz.isOpen) gaz.show(fresh)
        fresh.suggest()
    }

    private fun startTalk(chat: ScreenChat): Talk {
        val t = Talk.about(this, chat)
        t.listeners.add { if (!gaz.isOpen) gaz.setReady(t.turns.lastOrNull()?.reply != null) }
        talk = t
        return t
    }

    private fun dropTalk() { talk?.close(); talk = null; gaz.setReady(false) }

    /** What the bubble opens: help with the chat on screen, or the ongoing conversation with GAZ. */
    private fun talkForScreen(): Talk {
        val open = readChat() ?: return Talk.main(this)
        talk?.let { if (open.chat.sameAs(it.chat)) return it }
        dropTalk()
        return startTalk(open.chat).also { if (open.theirTurn) it.suggest() }
    }

    private fun findInput(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            findInput(node.getChild(i))?.let { return it }
        }
        return null
    }

    private fun findTitle(root: AccessibilityNodeInfo, screenH: Int): String {
        var best = ""
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || best.isNotEmpty()) return
            val t = n.text?.toString()?.trim().orEmpty()
            if (t.length in 2..40 && !n.isEditable) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.top in 1 until (screenH * 0.12).toInt() && !isNoise(t)) { best = t; return }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return best
    }

    private fun collectMessages(
        node: AccessibilityNodeInfo?, screenW: Int, top: Int, bottom: Int, out: MutableList<Line>,
    ) {
        if (node == null || !node.isVisibleToUser) return
        val text = node.text?.toString()?.trim()
        if (!text.isNullOrEmpty() && !node.isEditable && node.childCount == 0 && !isButton(node)) {
            val r = Rect(); node.getBoundsInScreen(r)
            if (r.top >= top && r.bottom <= bottom && !isNoise(text) && !FriendText.isSecret(text)) {
                // Bubbles on the right are the user's own messages.
                val me = r.centerX() > screenW / 2 && r.left > screenW * 0.2
                out.add(Line(me, text))
            }
        }
        for (i in 0 until node.childCount) collectMessages(node.getChild(i), screenW, top, bottom, out)
    }

    private fun isButton(n: AccessibilityNodeInfo): Boolean {
        fun button(x: AccessibilityNodeInfo?) = x?.className?.toString()?.endsWith("Button") == true
        return button(n) || button(n.parent)
    }

    private val timeRegex = Regex("""^\d{1,2}[:.]\d{2}([\s\u202f]?[aApP]\.?[mM]\.?)?(\s*•.*)?$""")
    private val noiseWords = setOf(
        "today", "yesterday", "seen", "delivered", "read", "sent", "online", "typing…", "typing...",
        "send", "message", "type a message", "edited", "you", "new messages", "unread messages",
        "report spam", "add contact", "block", "touch & hold to react", "not now", "saving this number will add a new contact",
    )

    private fun isNoise(t: String): Boolean {
        val l = t.lowercase()
        return t.length < 2 || timeRegex.matches(t) || l in noiseWords ||
            l.startsWith("last seen") || l.startsWith("texting with ") || l.matches(Regex("""^save [+\d\s()-]+\?$""")) || l.matches(Regex("""^\d+ unread messages?$"""))
    }

    private fun appName(pkg: String) = when {
        pkg.startsWith("com.whatsapp") -> "WhatsApp"
        pkg.startsWith("com.facebook") -> "Facebook Messenger"
        pkg == "com.instagram.android" -> "Instagram"
        pkg == "org.telegram.messenger" -> "Telegram"
        pkg == "com.tinder" -> "Tinder"
        pkg == "com.badoo.mobile" -> "Badoo"
        pkg == "com.bumble.app" -> "Bumble"
        pkg == "com.hinge.app" -> "Hinge"
        pkg == "com.snapchat.android" -> "Snapchat"
        else -> "messaging"
    }

    // ------------------------------------------------------------------ sending

    /** Puts [text] in the open chat's message box; if [send] is true, also taps the app's Send button. */
    private fun useReply(text: String, send: Boolean) {
        val open = readChat()
        if (open == null || !open.chat.sameAs(talk?.chat)) {
            // Never write to a different person than the one this reply was for.
            copy(text, quiet = true); toast("That chat isn't open now, so I copied the message instead."); return
        }
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        if (!open.input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            copy(text, quiet = true); toast("Couldn't fill in the message box, so I copied the message instead."); return
        }
        VoiceStore.wroteByGaz(this, text)
        gaz.closeWindow()
        if (!send) return
        main.postDelayed({
            val now = readChat()
            val button = now?.takeIf { it.chat.sameAs(open.chat) }?.let { findSendButton(it.root) }
            if (button == null || !clickNode(button)) toast("The message is in the box. Tap the app's Send button.")
        }, 350)
    }

    private fun copy(text: String, quiet: Boolean = false) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("GAZ", text))
        if (!quiet) toast("Copied")
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || found != null) return
            val id = n.viewIdResourceName?.lowercase().orEmpty()
            val desc = n.contentDescription?.toString()?.lowercase().orEmpty()
            val txt = n.text?.toString()?.lowercase().orEmpty()
            val looksLikeSend = id.endsWith("/send") || id.contains("send_button") || id.contains("send_btn") ||
                id.endsWith(":id/send") || desc == "send" || desc.startsWith("send ") ||
                desc == "envoyer" || txt == "send"
            if (looksLikeSend && n.isVisibleToUser && !n.isEditable) { found = n; return }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return found
    }

    private fun clickNode(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        return false
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

    companion object {
        /** The only apps GAZ reads. Keep the same as packageNames in accessibility_config.xml. */
        private val CHAT_APPS = setOf(
            "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "com.facebook.katana", "com.facebook.lite",
            "com.facebook.mlite", "com.instagram.android", "org.telegram.messenger", "com.tinder", "com.badoo.mobile",
            "com.bumble.app", "com.hinge.app", "com.snapchat.android", "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
        )
    }
}
