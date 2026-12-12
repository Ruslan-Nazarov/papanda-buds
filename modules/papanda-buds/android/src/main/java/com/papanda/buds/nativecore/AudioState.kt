package com.papanda.buds.nativecore
import android.content.Context
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.os.Build
import org.json.JSONObject

data class AudioState(val device:String?,val address:String?,val active:Boolean,val volume:Int,val max:Int,val gain:Double?) {
  fun json()=JSONObject().apply { put("device",device ?: JSONObject.NULL); put("active",active); put("volume",volume); put("max",max); put("gain",gain ?: JSONObject.NULL) }.toString()
  companion object {
    @Suppress("DEPRECATION") fun read(c:Context): AudioState {
      val a=c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      val devices=a.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter{ it.type==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (Build.VERSION.SDK_INT>=31 && it.type==AudioDeviceInfo.TYPE_BLE_HEADSET) }
      val d=devices.singleOrNull(); val vol=a.getStreamVolume(AudioManager.STREAM_MUSIC); val max=a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
      val gain=if(d!=null && Build.VERSION.SDK_INT>=28) runCatching { a.getStreamVolumeDb(AudioManager.STREAM_MUSIC,vol,d.type).toDouble() }.getOrNull()?.takeIf{it.isFinite()} else null
      // Public Android 10 APIs do not expose another app's exact output route. Conservative inference.
      val active=d!=null && a.isMusicActive && (a.isBluetoothA2dpOn || (Build.VERSION.SDK_INT>=31 && d.type==AudioDeviceInfo.TYPE_BLE_HEADSET))
      return AudioState(d?.productName?.toString(), if(Build.VERSION.SDK_INT>=28) d?.address?.takeIf{it.isNotBlank()} else null,active,vol,max,gain)
    }
  }
}
