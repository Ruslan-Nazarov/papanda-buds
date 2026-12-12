package com.papanda.buds.nativecore
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import org.json.JSONObject
import java.io.File

class BudsModule:Module(){
  private fun ctx():Context=appContext.reactContext ?: error("Android context unavailable")
  override fun definition()=ModuleDefinition {
    Name("PapandaBuds")
    AsyncFunction("status"){val c=ctx();JSONObject(AudioState.read(c).json()).apply{put("running",MonitorService.running);val p=c.getSharedPreferences("buds",Context.MODE_PRIVATE);put("threshold",p.getInt("threshold",80));put("minutes",p.getInt("minutes",20));put("location",p.getBoolean("location",false));put("lastError",c.getSharedPreferences("buds",Context.MODE_PRIVATE).getString("lastError",null) ?: JSONObject.NULL)}.toString()}
    AsyncFunction("start"){location:Boolean->val c=ctx();c.getSharedPreferences("buds",Context.MODE_PRIVATE).edit().putBoolean("location",location).apply();ContextCompat.startForegroundService(c,Intent(c,MonitorService::class.java).putExtra("location",location));true}
    AsyncFunction("stop"){val c=ctx();c.stopService(Intent(c,MonitorService::class.java));true}
    AsyncFunction("report") { since: Double, device: String? ->
      Store.get(ctx()).report(since.toLong(), device)
    }
    AsyncFunction("setVolume"){level:Int->val a=ctx().getSystemService(Context.AUDIO_SERVICE) as AudioManager;a.setStreamVolume(AudioManager.STREAM_MUSIC,level.coerceIn(0,a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)),0);true}
    AsyncFunction("settings"){threshold:Int,minutes:Int->ctx().getSharedPreferences("buds",Context.MODE_PRIVATE).edit().putInt("threshold",threshold.coerceIn(50,100)).putInt("minutes",minutes.coerceIn(1,120)).apply();true}
    AsyncFunction("export"){val c=ctx();val dir=File(c.cacheDir,"exports").apply{mkdirs()};val file=File(dir,"papanda-buds-${System.currentTimeMillis()}.json");Store.get(c).export(file);val uri=FileProvider.getUriForFile(c,"${c.packageName}.budsfiles",file);val send=Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);c.startActivity(Intent.createChooser(send,"Экспорт статистики (включая координаты)").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));true}
  }
}
