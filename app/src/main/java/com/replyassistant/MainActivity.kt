package com.replyassistant
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*
import java.io.File
import java.io.FileOutputStream
class MainActivity:Activity(){
 private lateinit var status:TextView
 private lateinit var key:EditText
 private lateinit var model:EditText
 private lateinit var about:EditText
 private lateinit var offline:CheckBox
 private lateinit var paused:CheckBox
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val dp=resources.displayMetrics.density
  fun px(v:Int)=(v*dp).toInt()
  val col=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(px(20),px(30),px(20),px(24))}
  fun heading(t:String)=TextView(this).apply{text=t;textSize=14f;setTextColor(Color.DKGRAY);setPadding(0,px(16),0,px(4))}
  col.addView(TextView(this).apply{text="GAZ AI";textSize=28f;setTextColor(Color.BLACK)})
  col.addView(TextView(this).apply{text="Your personal AI keyboard and messaging assistant. It reads visible chat text only when you enable Accessibility. Review every suggestion before sending.";textSize=14f;setPadding(0,px(6),0,0)})
  status=TextView(this).apply{textSize=14f;setPadding(0,px(14),0,0)};col.addView(status)
  col.addView(Button(this).apply{text="1. Enable GAZ AI chat-reading service";setOnClickListener{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}})
  col.addView(Button(this).apply{text="2. Enable GAZ AI keyboard";setOnClickListener{startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))}})
  col.addView(heading("3. Gemini API key (free tier)"))
  key=EditText(this).apply{hint="Paste your Google AI Studio key";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD;setText(Prefs.apiKey(this@MainActivity))}
  col.addView(key)
  col.addView(TextView(this).apply{text="Create a key at aistudio.google.com. Free-tier limits apply. The key is encrypted on this phone and must never be committed to GitHub.";textSize=12f;setTextColor(Color.DKGRAY)})
  col.addView(heading("Gemini model"))
  model=EditText(this).apply{setText(Prefs.model(this@MainActivity));textSize=14f};col.addView(model)
  col.addView(heading("Your reply style (optional)"))
  about=EditText(this).apply{hint="E.g. natural Nigerian English, warm and playful, not robotic; use emojis naturally.";minLines=3;setText(Prefs.aboutMe(this@MainActivity)};col.addView(about)
  col.addView(heading("Offline AI model"))
  col.addView(TextView(this).apply{text="Offline replies run on your phone using LiteRT-LM. Download a compatible .litertlm model separately, then select it below. Model files may be hundreds of MB or larger.";textSize=12f;setTextColor(Color.DKGRAY)})
  col.addView(Button(this).apply{text="Choose downloaded .litertlm model";setOnClickListener{val pick=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="*/*"};startActivityForResult(pick,REQUEST_MODEL)}})
  col.addView(TextView(this).apply{text=Prefs.offlineModelPath(this@MainActivity)?.let{"Offline model installed: \${File(it).name}"}?:"No offline model selected yet.";textSize=12f;setTextColor(Color.DKGRAY)})
  offline=CheckBox(this).apply{text="Prefer offline AI when a local model is installed";isChecked=Prefs.offlineMode(this@MainActivity)};col.addView(offline)
  paused=CheckBox(this).apply{text="Pause automatic chat suggestions";isChecked=Prefs.paused(this@MainActivity)};col.addView(paused)
  col.addView(Button(this).apply{text="Save GAZ AI settings";setOnClickListener{
   Prefs.save(this@MainActivity,key.text.toString(),Prefs.apiUrl(this@MainActivity),model.text.toString(),about.text.toString(),paused.isChecked,offline.isChecked)
   Toast.makeText(this@MainActivity,"GAZ AI settings saved on this phone.",Toast.LENGTH_SHORT).show();refreshStatus()
  }})
  setContentView(ScrollView(this).apply{addView(col)});refreshStatus()
 }
 @Deprecated("Uses Android document picker result")
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
  super.onActivityResult(requestCode,resultCode,data)
  if(requestCode==REQUEST_MODEL&&resultCode==RESULT_OK){
   val uri:Uri=data?.data?:return
   try{
    val destination=File(filesDir,"gaz-ai-offline-model.litertlm")
    contentResolver.openInputStream(uri)?.use{input->FileOutputStream(destination).use{output->input.copyTo(output)}}?:throw IllegalStateException("Could not read selected model.")
    Prefs.setOfflineModelPath(this,destination.absolutePath);Toast.makeText(this,"Offline model copied to GAZ AI storage.",Toast.LENGTH_LONG).show();recreate()
   }catch(e:Exception){Toast.makeText(this,"Model import failed: \${e.message}",Toast.LENGTH_LONG).show()}
  }
 }
 private fun refreshStatus(){
  val enabled=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains("$packageName/")==true
  status.text=if(enabled)"Chat-reading service: enabled" else "Chat-reading service: not enabled yet"
 }
 companion object{private const val REQUEST_MODEL=8201}
}