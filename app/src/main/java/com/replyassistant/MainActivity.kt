package com.replyassistant
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.widget.*
import java.io.File
class MainActivity:Activity(){
 private lateinit var status:TextView
 private lateinit var about:EditText
 private lateinit var paused:CheckBox
 private lateinit var downloadButton:Button
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  val d=resources.displayMetrics.density
  fun px(v:Int)=(v*d).toInt()
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(px(20),px(28),px(20),px(24))}
  fun heading(t:String)=TextView(this).apply{text=t;textSize=14f;setTextColor(Color.DKGRAY);setPadding(0,px(16),0,px(5))}
  root.addView(TextView(this).apply{text="GAZ AI";textSize=28f;setTextColor(Color.BLACK)})
  root.addView(TextView(this).apply{text="Your personal offline AI keyboard and messaging assistant. Replies are generated locally. No Gemini key, OpenAI key or paid AI API.";textSize=14f;setPadding(0,px(8),0,0)})
  status=TextView(this).apply{textSize=13f;setPadding(0,px(14),0,0)};root.addView(status)
  root.addView(Button(this).apply{text="1. Enable GAZ AI chat-reading service";setOnClickListener{startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}})
  root.addView(Button(this).apply{text="2. Enable GAZ AI keyboard";setOnClickListener{startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))}})
  root.addView(heading("Offline AI model"))
  root.addView(TextView(this).apply{text="Gemma 3 1B (4-bit), about 557 MiB. Download once over Wi-Fi; after installation, AI replies work offline. Allow at least 1.5 GB free storage. Phone performance varies. Gemma terms apply.";textSize=12f;setTextColor(Color.DKGRAY)})
  downloadButton=Button(this).apply{text="Download offline AI model (about 557 MB)";setOnClickListener{downloadModel()}};root.addView(downloadButton)
  root.addView(TextView(this).apply{text="The model download is checksum-verified before use.";textSize=11f;setTextColor(Color.DKGRAY)})
  root.addView(heading("Your reply style"))
  about=EditText(this).apply{hint="E.g. natural Nigerian English, warm and playful, not robotic; use emojis naturally.";minLines=3;setText(Prefs.aboutMe(this@MainActivity))};root.addView(about)
  paused=CheckBox(this).apply{text="Pause automatic chat suggestions";isChecked=Prefs.paused(this@MainActivity)};root.addView(paused)
  root.addView(Button(this).apply{text="Save GAZ AI settings";setOnClickListener{Prefs.save(this@MainActivity,about.text.toString(),paused.isChecked);Toast.makeText(this@MainActivity,"Settings saved on this phone.",Toast.LENGTH_SHORT).show();refreshStatus()}})
  setContentView(ScrollView(this).apply{addView(root)});refreshStatus()
 }
 private fun downloadModel(){
  downloadButton.isEnabled=false;status.text="Preparing model download…"
  Thread {
   try {
    val file=ModelDownloader.download(this){percent->runOnUiThread{status.text="Downloading offline model: " + percent + "%"}}
    runOnUiThread{status.text="Offline AI ready: " + file.name + ". It now works without internet.";downloadButton.text="Offline AI model installed";downloadButton.isEnabled=true}
   } catch(e:Exception) {runOnUiThread{status.text="Model download failed: " + e.message;downloadButton.isEnabled=true}}
  }.start()
 }
 override fun onResume(){super.onResume();refreshStatus()}
 private fun refreshStatus(){
  val enabled=Settings.Secure.getString(contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName + "/")==true
  val installed=Prefs.offlineModelPath(this)?.let{File(it).exists()}==true
  status.text="Offline model: "+(if(installed)"installed" else "not installed")+"\nChat-reading service: "+(if(enabled)"enabled" else "not enabled")
  if(installed&&::downloadButton.isInitialized){downloadButton.text="Offline AI model installed";downloadButton.isEnabled=true}
 }
}