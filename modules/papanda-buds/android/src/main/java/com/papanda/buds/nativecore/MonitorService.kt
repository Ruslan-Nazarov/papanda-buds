package com.papanda.buds.nativecore
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.bluetooth.BluetoothDevice
import android.location.*
import android.os.*
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat

class MonitorService: Service() {
  private val worker=HandlerThread("buds-monitor")
  private lateinit var h:Handler
  private lateinit var store:Store
  private var previous:AudioState?=null
  private var previousTime=0L
  private var previousWall=0L
  private var previousLocation:Location?=null
  private var latestLocation:Location?=null
  private var locationEnabled=false
  private var tracking=false
  private var highSeconds=0.0
  private var warned=false
  private var registered=false
  private lateinit var lm:LocationManager
  private val prefs by lazy { getSharedPreferences("buds",MODE_PRIVATE) }
  private val listener=object:LocationListener { override fun onLocationChanged(location:Location){latestLocation=location}; override fun onProviderEnabled(provider:String){}; override fun onProviderDisabled(provider:String){}; override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?){} }
  private val batteryReceiver=object:BroadcastReceiver(){ override fun onReceive(c:Context,i:Intent){
    val level=i.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1)
    @Suppress("DEPRECATION") val d=i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
    if(level in 0..100 && d!=null) h.post { runCatching { val state=AudioState.read(this@MonitorService); if(state.address!=null && state.address.equals(d.address,true)) store.battery(state.device ?: return@runCatching,level) }.onFailure{problem(it)} }
  } }
  private fun problem(t:Throwable){prefs.edit().putString("lastError",t.javaClass.simpleName+": "+(t.message ?: "")).apply()}
  override fun onCreate(){super.onCreate(); worker.start(); h=Handler(worker.looper); store=Store.get(this); lm=getSystemService(LOCATION_SERVICE) as LocationManager
    val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(NotificationChannel("monitor","Мониторинг",NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel("volume","Громкость",NotificationManager.IMPORTANCE_DEFAULT))
    try { ContextCompat.registerReceiver(this,batteryReceiver,IntentFilter("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"),ContextCompat.RECEIVER_EXPORTED); registered=true } catch(t:Throwable){problem(t)}
  }
  override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
    if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
    locationEnabled=intent?.getBooleanExtra("location",false)==true && (ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(this,android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED)
    try { val type=if(Build.VERSION.SDK_INT>=34) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or (if(locationEnabled) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0) else if(locationEnabled) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
      if(Build.VERSION.SDK_INT>=29) startForeground(10,notification("Сбор статистики активен"),type) else startForeground(10,notification("Сбор статистики активен"))
    } catch(t:Throwable){problem(t);stopSelf();return START_NOT_STICKY}
    running=true; prefs.edit().remove("lastError").apply(); h.removeCallbacks(tick); h.post { previous=null; highSeconds=0.0; warned=false; stopLocation(); tick.run() }; return START_NOT_STICKY
  }
  private fun notification(text:String):Notification {
    val open=packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this,0,it,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
    val stop=PendingIntent.getService(this,1,Intent(this,MonitorService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
    return NotificationCompat.Builder(this,"monitor").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Papanda Buds").setContentText(text).setContentIntent(open).setOngoing(true).addAction(0,"Остановить",stop).build()
  }
  private fun startLocation(){ if(tracking || !locationEnabled)return; tracking=true; latestLocation=null
    for(provider in listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER)){runCatching{if(lm.isProviderEnabled(provider))lm.requestLocationUpdates(provider,30000L,40f,listener,worker.looper)}.onFailure{problem(it)}}
  }
  private fun stopLocation(){if(tracking)runCatching{lm.removeUpdates(listener)}; tracking=false; latestLocation=null}
  private fun freshLocation():Location?=latestLocation?.takeIf{ SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos in 0..120_000_000_000L && it.hasAccuracy() && it.accuracy<=500f }
  private val tick=object:Runnable{override fun run(){try{
    val now=SystemClock.elapsedRealtime();val wall=System.currentTimeMillis();val current=AudioState.read(this@MonitorService);val old=previous;val dt=(now-previousTime)/1000.0
    if(old!=null && old.active && current.active && old.device==current.device && old.address==current.address && dt>0 && dt<=20){
      store.insertSample(old,previousWall,dt,previousLocation)
      val threshold=prefs.getInt("threshold",80); val minutes=prefs.getInt("minutes",20)
      if(old.volume*100.0/old.max>=threshold && current.volume*100.0/current.max>=threshold){highSeconds+=dt;if(!warned && highSeconds>=minutes*60){warned=true;runCatching{(getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(11,NotificationCompat.Builder(this@MonitorService,"volume").setSmallIcon(android.R.drawable.ic_dialog_alert).setContentTitle("Длительная высокая громкость").setContentText("Системный уровень ≥ $threshold%. Это не измерение дБ SPL.").setAutoCancel(true).build())}}}else{highSeconds=0.0;warned=false}
    }else{highSeconds=0.0;warned=false}
    if(current.active)startLocation() else stopLocation();previous=current;previousTime=now;previousWall=wall;previousLocation=if(current.active && locationEnabled)freshLocation() else null
  }catch(t:Throwable){problem(t);previous=null;highSeconds=0.0;warned=false}finally{if(running)h.postDelayed(this,10000L)}}}
  override fun onDestroy(){running=false;h.removeCallbacks(tick);if(registered)runCatching{unregisterReceiver(batteryReceiver)}; h.post{stopLocation();worker.quitSafely()};super.onDestroy()}
  override fun onBind(intent:Intent?):IBinder?=null
  companion object {@Volatile var running=false;private set}
}
