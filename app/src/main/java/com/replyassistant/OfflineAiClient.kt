package com.replyassistant
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import kotlinx.coroutines.runBlocking
object OfflineAiClient{
 fun generate(modelPath:String,system:String,prompt:String):String=runBlocking{
  val engine=Engine(EngineConfig(modelPath=modelPath,backend=Backend.CPU()))
  try{
   engine.initialize()
   engine.createConversation(ConversationConfig(systemInstruction=Contents.of(system))).use{conversation->conversation.sendMessage(prompt).toString().trim()}
  }finally{engine.close()}
 }
}