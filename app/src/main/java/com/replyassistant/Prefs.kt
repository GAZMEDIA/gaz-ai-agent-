package com.replyassistant
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
object Prefs {
 private const val FILE="gaz_ai_settings"
 private const val KEY_ALIAS="gaz_ai_provider_key"
 const val DEFAULT_URL="https://generativelanguage.googleapis.com/v1beta/models"
 const val DEFAULT_MODEL="gemini-2.5-flash"
 private fun sp(c:Context)=c.getSharedPreferences(FILE,Context.MODE_PRIVATE)
 fun apiKey(c:Context):String {
  val p=sp(c);val encrypted=p.getString("api_key_cipher",null);val iv=p.getString("api_key_iv",null)
  if(encrypted!=null&&iv!=null)return try {
   val cipher=Cipher.getInstance("AES/GCM/NoPadding")
   cipher.init(Cipher.DECRYPT_MODE,secretKey(),GCMParameterSpec(128,Base64.decode(iv,Base64.NO_WRAP)))
   String(cipher.doFinal(Base64.decode(encrypted,Base64.NO_WRAP)),Charsets.UTF_8)
  }catch(_:Exception){""}
  val legacy=c.getSharedPreferences("reply_assistant",Context.MODE_PRIVATE).getString("api_key","").orEmpty()
  if(legacy.isNotBlank()){saveKey(c,legacy);c.getSharedPreferences("reply_assistant",Context.MODE_PRIVATE).edit().remove("api_key").apply();return legacy}
  return ""
 }
 fun apiUrl(c:Context)=sp(c).getString("api_url",DEFAULT_URL)?.ifBlank{DEFAULT_URL}?:DEFAULT_URL
 fun model(c:Context)=sp(c).getString("model",DEFAULT_MODEL)?.ifBlank{DEFAULT_MODEL}?:DEFAULT_MODEL
 fun aboutMe(c:Context)=sp(c).getString("about_me","")?:""
 fun paused(c:Context)=sp(c).getBoolean("paused",false)
 fun offlineMode(c:Context)=sp(c).getBoolean("offline_mode",false)
 fun offlineModelPath(c:Context)=sp(c).getString("offline_model_path",null)
 fun save(c:Context,apiKey:String,apiUrl:String,model:String,aboutMe:String,paused:Boolean,offlineMode:Boolean){
  saveKey(c,apiKey.trim())
  sp(c).edit().putString("api_url",apiUrl.trim()).putString("model",model.trim()).putString("about_me",aboutMe.trim()).putBoolean("paused",paused).putBoolean("offline_mode",offlineMode).apply()
 }
 fun setOfflineModelPath(c:Context,path:String){sp(c).edit().putString("offline_model_path",path).apply()}
 private fun saveKey(c:Context,value:String){
  if(value.isBlank()){sp(c).edit().remove("api_key_cipher").remove("api_key_iv").apply();return}
  val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,secretKey())
  val encrypted=cipher.doFinal(value.toByteArray(Charsets.UTF_8))
  sp(c).edit().putString("api_key_cipher",Base64.encodeToString(encrypted,Base64.NO_WRAP)).putString("api_key_iv",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)).apply()
 }
 private fun secretKey():SecretKey{
  val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
  (store.getKey(KEY_ALIAS,null) as? SecretKey)?.let{return it}
  val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
  generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
  return generator.generateKey()
 }
}