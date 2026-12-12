package com.papanda.buds.nativecore

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

class Store private constructor(context: Context): SQLiteOpenHelper(context, "buds.db", null, 1) {
  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL("CREATE TABLE samples(id INTEGER PRIMARY KEY, ts INTEGER NOT NULL, seconds REAL NOT NULL, device TEXT NOT NULL, volume INTEGER NOT NULL, max_volume INTEGER NOT NULL, gain REAL, lat REAL, lon REAL, accuracy REAL)")
    db.execSQL("CREATE INDEX sample_ts ON samples(ts)")
    db.execSQL("CREATE TABLE battery(id INTEGER PRIMARY KEY, ts INTEGER NOT NULL, device TEXT NOT NULL, level INTEGER NOT NULL)")
    db.execSQL("CREATE INDEX battery_ts ON battery(ts)")
  }
  override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) { error("Migration required") }
  fun insertSample(s: AudioState, ts: Long, seconds: Double, loc: android.location.Location?) {
    val v = ContentValues().apply { put("ts",ts); put("seconds",seconds); put("device",s.device); put("volume",s.volume); put("max_volume",s.max); s.gain?.let { put("gain",it) }; loc?.let { put("lat",it.latitude); put("lon",it.longitude); put("accuracy",it.accuracy) } }
    writableDatabase.insertOrThrow("samples",null,v)
  }
  fun battery(device: String, level: Int) {
    val same = readableDatabase.rawQuery("SELECT level FROM battery WHERE device=? ORDER BY ts DESC,id DESC LIMIT 1", arrayOf(device)).use { it.moveToFirst() && it.getInt(0)==level }
    if(!same) writableDatabase.insertOrThrow("battery",null,ContentValues().apply { put("ts",System.currentTimeMillis()); put("device",device); put("level",level) })
  }
  fun query(sql: String, args: Array<String>): JSONArray = readableDatabase.rawQuery(sql,args).use { c ->
    val a=JSONArray(); while(c.moveToNext()) { val o=JSONObject(); for(i in 0 until c.columnCount) { val v:Any=when(c.getType(i)){ 0->JSONObject.NULL; 1->c.getLong(i); 2->c.getDouble(i); else->c.getString(i) }; o.put(c.getColumnName(i),v) }; a.put(o) }; a
  }
  fun report(since: Long, device: String?): String {
    val args=arrayOf(since.toString()); val percent="(100.0*volume/max_volume)"
    return JSONObject().apply {
      put("distribution",query("SELECT volume,max_volume,SUM(seconds) seconds FROM samples WHERE ts>=? GROUP BY volume,max_volume",args))
      put("days",query("SELECT date(ts/1000,'unixepoch','localtime') day,SUM(seconds) seconds,SUM(seconds*$percent)/SUM(seconds) mean,MAX($percent) peak FROM samples WHERE ts>=? GROUP BY day ORDER BY day",args))
      put("devices",query("SELECT device,SUM(seconds) seconds,SUM(seconds*$percent)/SUM(seconds) mean FROM samples WHERE ts>=? GROUP BY device ORDER BY seconds DESC",args))
      put("places",query("SELECT ROUND(lat,3) lat,ROUND(lon,3) lon,SUM(seconds) seconds,SUM(seconds*$percent)/SUM(seconds) mean FROM samples WHERE ts>=? AND lat IS NOT NULL GROUP BY ROUND(lat,3),ROUND(lon,3) ORDER BY seconds DESC LIMIT 100",args))
      put("battery",query("SELECT ts,device,level FROM battery WHERE ts>=? ORDER BY ts DESC,id DESC LIMIT 500",args))
      put("lastBattery", if (device == null) JSONArray() else query(
        "SELECT ts,device,level FROM battery WHERE device=? ORDER BY ts DESC,id DESC LIMIT 1",
        arrayOf(device)
      ))
      put("lastPlace", query(
        "SELECT ts,lat,lon,accuracy FROM samples WHERE lat IS NOT NULL ORDER BY ts DESC,id DESC LIMIT 1",
        emptyArray()
      ))
    }.toString()
  }
  fun export(file: java.io.File) {
    file.bufferedWriter().use { w ->
      w.write("{\"schema\":1,\"samples\":[")
      fun table(name:String) { readableDatabase.rawQuery("SELECT * FROM $name ORDER BY id",null).use { c -> var first=true; while(c.moveToNext()) { if(!first) w.write(","); first=false; val o=JSONObject(); for(i in 0 until c.columnCount) { val v:Any=when(c.getType(i)){0->JSONObject.NULL;1->c.getLong(i);2->c.getDouble(i);else->c.getString(i)}; o.put(c.getColumnName(i),v) }; w.write(o.toString()) } } }
      table("samples"); w.write("],\"battery\":["); table("battery"); w.write("]}")
    }
  }
  companion object { @Volatile private var instance: Store?=null; fun get(c:Context):Store = instance ?: synchronized(this){ instance ?: Store(c.applicationContext).also{instance=it} } }
}
