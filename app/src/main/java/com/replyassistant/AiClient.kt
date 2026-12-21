package com.replyassistant
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
/** Local-only reply generation. No cloud provider or API key. */
object AiClient {
 fun suggestReply(appName:String,chatTitle:String,aboutMe:String,transcript:String,notThis:String?,modelPath:String,cacheDir:String):String {
  require(modelPath.isNotBlank() && java.io.File(modelPath).exists()) { "Download the offline model in GAZ AI settings first." }
  val system=buildString {
   append("You help the user reply in their " + appName + " chat.")
   if(chatTitle.isNotBlank())append(" The chat is with \"" + chatTitle + "\".")
   append(" 'Me' is the user and 'Them' is the other person. Ignore interface labels and timestamps.")
   append("\nWrite ONE natural next message. Match language, tone, slang and typical length.")
   append("\nSound like a real person texting, not an AI assistant. No quotes or explanations. Never invent facts or disclose private details.")
   if(aboutMe.isNotBlank())append("\nUser style/profile:\n" + aboutMe)
  }
  val prompt="Conversation:\n" + transcript + (if(notThis!=null)"\n\nGive a different reply from this one: \"" + notThis + "\"" else "")
  val engine=Engine(EngineConfig(modelPath=modelPath,backend=Backend.CPU(),cacheDir=cacheDir))
  try { engine.initialize(); return engine.createConversation(ConversationConfig(systemInstruction=Contents.of(system))).use { it.sendMessage(prompt).toString().trim() }.also { if(it.isBlank())throw IllegalStateException("Offline model returned an empty reply.") } }
  finally { engine.close() }
 }
}