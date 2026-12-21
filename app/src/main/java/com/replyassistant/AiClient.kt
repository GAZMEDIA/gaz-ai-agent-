package com.replyassistant
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
object AiClient {
 fun suggestReply(url:String,apiKey:String,model:String,appName:String,chatTitle:String,aboutMe:String,transcript:String,notThis:String?,useOffline:Boolean=false,offlineModelPath:String?=null,onModelChanged:(String)->Unit={}):String {
  val system=buildString {
   append("You help the user reply in their $appName chat.")
   if(chatTitle.isNotBlank()) append(" The chat is with \"$chatTitle\".")
   append(" 'Me' is the user and 'Them' is the other person. Ignore interface labels and timestamps.")
   append("\nWrite ONE natural next message. Match language, tone, slang and typical length. Sound like a real person texting, not an AI assistant. No quotes or explanations. Never invent facts or disclose private details.")
   if(aboutMe.isNotBlank()) append("\nUser style/profile:\n$aboutMe")
  }
  var prompt="Conversation:\n$transcript"
  if(notThis!=null) prompt+="\n\nGive a different reply from this one: \"$notThis\""
  if(useOffline) {
   val path=offlineModelPath?.takeIf{it.isNotBlank()} ?: throw IllegalStateException("Choose a compatible .litertlm model in GAZ AI settings first.")
   return OfflineAiClient.generate(path,system,prompt)
  }
  return try { gemini(url,apiKey,model,system,prompt) }
  catch(e:Exception) {
   val path=offlineModelPath?.takeIf{it.isNotBlank()}
   if(path!=null) OfflineAiClient.generate(path,system,prompt) else throw e
  }
 }
 private fun gemini(baseUrl:String,apiKey:String,model:String,system:String,prompt:String):String {
  if(apiKey.isBlank()) throw IllegalStateException("Add your Gemini API key in GAZ AI settings.")
  val endpoint=baseUrl.trimEnd('/') + "/" + URLEncoder.encode(model,"UTF-8") + ":generateContent"
  val body=JSONObject()
   .put("systemInstruction",JSONObject().put("parts",JSONArray().put(JSONObject().put("text",system))))
   .put("contents",JSONArray().put(JSONObject().put("role","user").put("parts",JSONArray().put(JSONObject().put("text",prompt)))))
   .put("generationConfig",JSONObject().put("temperature",0.8).put("maxOutputTokens",220))
  val conn=(URL(endpoint).openConnection() as HttpURLConnection).apply {
   requestMethod="POST";connectTimeout=10000;readTimeout=30000
   setRequestProperty("x-goog-api-key",apiKey);setRequestProperty("Content-Type","application/json");doOutput=true
  }
  try {
   conn.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}
   val code=conn.responseCode
   val response=(if(code in 200..299)conn.inputStream else conn.errorStream)?.bufferedReader()?.use{it.readText()}.orEmpty()
   if(code==429) throw IllegalStateException("Gemini free-tier limit reached. Wait a little and try again.")
   if(code==401||code==403) throw IllegalStateException("Gemini API key rejected. Check your key in GAZ AI settings.")
   if(code !in 200..299) throw IllegalStateException("Gemini error " + code + ": " + response.take(180))
   val parts=JSONObject(response).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
    ?:throw IllegalStateException("Gemini returned no reply.")
   val answer=(0 until parts.length()).mapNotNull{parts.optJSONObject(it)?.optString("text")}.joinToString("").trim()
   if(answer.isBlank())throw IllegalStateException("Gemini returned an empty reply.")
   return answer
  } finally {conn.disconnect()}
 }
}