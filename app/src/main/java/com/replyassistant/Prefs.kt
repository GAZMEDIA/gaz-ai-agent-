package com.replyassistant
import android.content.Context
object Prefs {
 private const val FILE="gaz_ai_settings"
 private fun sp(c:Context)=c.getSharedPreferences(FILE,Context.MODE_PRIVATE)
 fun aboutMe(c:Context)=sp(c).getString("about_me","")?:""
 fun paused(c:Context)=sp(c).getBoolean("paused",false)
 fun offlineModelPath(c:Context)=sp(c).getString("offline_model_path",null)
 fun save(c:Context,aboutMe:String,paused:Boolean){sp(c).edit().putString("about_me",aboutMe.trim()).putBoolean("paused",paused).apply()}
 fun setOfflineModelPath(c:Context,path:String){sp(c).edit().putString("offline_model_path",path).apply()}
}