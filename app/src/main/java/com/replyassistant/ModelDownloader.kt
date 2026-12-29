package com.replyassistant
import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
object ModelDownloader {
 const val MODEL_BYTES=584417280L
 private const val MODEL_URL="https://huggingface.co/cuesetac/gemma-3-1b-it-litertlm/resolve/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm"
 private const val SHA256="1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be"
 fun modelFile(context:Context)=File(context.filesDir,"gaz-gemma3-1b-int4.litertlm")
 fun download(context:Context,onProgress:(Int)->Unit):File {
  val target=modelFile(context)
  if(target.exists()&&sha256(target)==SHA256){Prefs.setOfflineModelPath(context,target.absolutePath);onProgress(100);return target}
  val partial=File(context.cacheDir,"gaz-model-download.part")
  val connection=(URL(MODEL_URL).openConnection() as HttpURLConnection).apply { instanceFollowRedirects=true;connectTimeout=30000;readTimeout=120000;setRequestProperty("User-Agent","GAZ-AI-Android") }
  try {
   val code=connection.responseCode
   if(code !in 200..299)throw IllegalStateException("Model download failed (HTTP " + code + ").")
   connection.inputStream.use { input -> FileOutputStream(partial).use { output ->
    val buffer=ByteArray(1024*1024);var total=0L;var last=-1
    while(true){val count=input.read(buffer);if(count<0)break;output.write(buffer,0,count);total+=count
     val percent=((total*100L)/MODEL_BYTES).toInt().coerceIn(0,99);if(percent!=last){last=percent;onProgress(percent)}
    };output.fd.sync()
   } }
  } finally { connection.disconnect() }
  val actual=partial.length()
  if(actual!=MODEL_BYTES){partial.delete();throw IllegalStateException("Incomplete model download (" + actual + " bytes). Retry on Wi-Fi.")}
  if(sha256(partial)!=SHA256){partial.delete();throw IllegalStateException("Model checksum mismatch. Download discarded.")}
  if(target.exists())target.delete()
  if(!partial.renameTo(target))throw IllegalStateException("Could not save model in app storage.")
  Prefs.setOfflineModelPath(context,target.absolutePath);onProgress(100);return target
 }
 private fun sha256(file:File):String {
  val digest=MessageDigest.getInstance("SHA-256")
  file.inputStream().use{input->val buffer=ByteArray(1024*1024);while(true){val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n)}}
  return digest.digest().joinToString(""){"%02x".format(it)}
 }
}