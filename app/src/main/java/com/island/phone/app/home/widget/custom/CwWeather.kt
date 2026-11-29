package com.island.phone.app.home.widget.custom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

// 一次查到的天气
internal class WeatherSnap(
    val temp: Double,
    val code: Int,
    val cond: String,
    val min: Double,
    val max: Double,
    val aqi: Double,
    val city: String,
    val updated: Long,
    val isDay: Boolean,
    val lat: Double,
    val lon: Double,
    val precise: Boolean,
)

private class IpLoc(val lat: Double, val lon: Double, val city: String)

// 组件脚本用的“真实天气”：由 App 自己定位、联网查询、缓存，脚本只拿现成结果
// 天气和空气数据来自 Open-Meteo，地点名来自 BigDataCloud，没有定位权限时用 ipwho.is 按网络地址大概定位
internal object CwWeather {
    @Volatile
    private var snap: WeatherSnap? = null

    @Volatile
    private var failed = false

    @Volatile
    private var lastTry = 0L

    @Volatile
    private var loaded = false

    private val loading = AtomicBoolean(false)
    private val io = Executors.newSingleThreadExecutor()
    private const val STALE_MS = 15 * 60 * 1000L

    fun hasPerm(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // 地点名如果是繁体字（比如“天河區”），手机不是繁体环境时转成简体
    private fun toHans(s: String): String {
        if (s.isEmpty()) return s
        val loc = Locale.getDefault()
        if (loc.language == "zh" && (loc.country == "TW" || loc.country == "HK" || loc.country == "MO")) return s
        return try {
            android.icu.text.Transliterator.getInstance("Hant-Hans").transliterate(s)
        } catch (e: Throwable) {
            s
        }
    }

    // 给脚本：device.getWeather()，马上返回现有的结果，过期了在后台自己去更新
    fun read(): JsObject {
        val o = JsObject()
        val c = CwDevice.ctx
        var s: WeatherSnap? = null
        var perm = false
        var status = "error"
        if (c != null) {
            load(c)
            perm = hasPerm(c)
            s = snap
            val now = System.currentTimeMillis()
            val stale = s == null || now - s.updated > STALE_MS
            if (stale && !loading.get() && now - lastTry > 60000L) startFetch(c)
            status = if (loading.get()) "loading" else if (s == null && failed) "error" else "ok"
        }
        o.props["available"] = s != null
        o.props["status"] = status
        o.props["permission"] = perm
        o.props["precise"] = if (s != null) s.precise else false
        o.props["temperature"] = if (s != null) Math.round(s.temp).toDouble() else -999.0
        o.props["condition"] = if (s != null) s.cond else ""
        o.props["code"] = if (s != null) s.code.toDouble() else -1.0
        o.props["min"] = if (s != null) Math.round(s.min).toDouble() else -999.0
        o.props["max"] = if (s != null) Math.round(s.max).toDouble() else -999.0
        o.props["aqi"] = if (s != null) s.aqi else -1.0
        o.props["air"] = if (s != null) aqiText(s.aqi) else ""
        o.props["city"] = if (s != null) toHans(s.city) else ""
        o.props["updated"] = if (s != null) s.updated.toDouble() else 0.0
        o.props["isDay"] = if (s != null) s.isDay else true
        return o
    }

    // 给脚本：device.requestLocation()，没有定位权限时弹出“允许定位”
    fun requestLocation(): Boolean {
        val c = CwDevice.ctx ?: return false
        if (hasPerm(c)) return true
        val h = CwDevice.askHooks.lastOrNull() ?: return false
        return try {
            h()
            true
        } catch (e: Exception) {
            false
        }
    }

    // 权限刚给完时：马上重新查一次
    fun refreshNow() {
        val c = CwDevice.ctx ?: return
        if (!loading.get()) startFetch(c)
    }

    private fun startFetch(c: Context) {
        if (!loading.compareAndSet(false, true)) return
        lastTry = System.currentTimeMillis()
        io.execute {
            try {
                failed = !fetch(c)
            } catch (e: Exception) {
                failed = true
            } finally {
                loading.set(false)
            }
        }
    }

    private fun fetch(c: Context): Boolean {
        var lat = Double.NaN
        var lon = Double.NaN
        var city = ""
        var precise = false
        val prev = snap
        if (hasPerm(c)) {
            val l = getLocation(c)
            if (l != null) {
                lat = l.latitude
                lon = l.longitude
                precise = true
            }
        }
        if (precise) {
            city = if (prev != null && prev.precise && prev.city.isNotEmpty() &&
                Math.abs(prev.lat - lat) < 0.03 && Math.abs(prev.lon - lon) < 0.03
            ) {
                prev.city
            } else {
                reverseCity(lat, lon)
            }
        } else {
            val ip = ipLocate()
            if (ip != null) {
                lat = ip.lat
                lon = ip.lon
                city = ip.city
            } else if (prev != null) {
                lat = prev.lat
                lon = prev.lon
                city = prev.city
            }
        }
        if (lat.isNaN() || lon.isNaN()) return false

        val wText = httpGet(
            "https://api.open-meteo.com/v1/forecast?latitude=" + fmt(lat) + "&longitude=" + fmt(lon) +
                "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min" +
                "&timezone=auto&forecast_days=1",
        ) ?: return false
        val temp: Double
        val code: Int
        val isDay: Boolean
        val tMax: Double
        val tMin: Double
        try {
            val j = JSONObject(wText)
            val cur = j.getJSONObject("current")
            temp = cur.getDouble("temperature_2m")
            code = cur.getInt("weather_code")
            isDay = cur.optInt("is_day", 1) == 1
            val daily = j.getJSONObject("daily")
            tMax = daily.getJSONArray("temperature_2m_max").getDouble(0)
            tMin = daily.getJSONArray("temperature_2m_min").getDouble(0)
        } catch (e: Exception) {
            return false
        }

        var aqi = -1.0
        val aText = httpGet(
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=" + fmt(lat) + "&longitude=" + fmt(lon) +
                "&current=us_aqi&timezone=auto",
        )
        if (aText != null) {
            try {
                aqi = JSONObject(aText).getJSONObject("current").optDouble("us_aqi", -1.0)
                if (aqi.isNaN()) aqi = -1.0
            } catch (e: Exception) {
                aqi = -1.0
            }
        }

        snap = WeatherSnap(temp, code, condText(code), tMin, tMax, aqi, city, System.currentTimeMillis(), isDay, lat, lon, precise)
        save(c)
        return true
    }

    private fun getLocation(c: Context): Location? {
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var best: Location? = null
        for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
            try {
                val l = lm.getLastKnownLocation(p)
                if (l != null && (best == null || l.time > best.time)) best = l
            } catch (e: Exception) {
                // 这个渠道读不到就换下一个
            }
        }
        if (best != null && System.currentTimeMillis() - best.time < 6 * 3600 * 1000L) return best
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<Location>(1)
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                holder[0] = location
                latch.countDown()
            }

            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

            override fun onProviderEnabled(provider: String) {}

            override fun onProviderDisabled(provider: String) {}
        }
        var started = false
        for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, 0L, 0f, listener, Looper.getMainLooper())
                    started = true
                }
            } catch (e: Exception) {
                // 没有这个渠道的权限就跳过
            }
        }
        if (started) {
            try {
                latch.await(12, TimeUnit.SECONDS)
            } catch (e: Exception) {
                // 等待被打断就算了
            }
            try {
                lm.removeUpdates(listener)
            } catch (e: Exception) {
                // 关不掉也没事
            }
        }
        return holder[0] ?: best
    }

    private fun reverseCity(lat: Double, lon: Double): String {
        val t = httpGet(
            "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=" + fmt(lat) +
                "&longitude=" + fmt(lon) + "&localityLanguage=zh",
        ) ?: return ""
        return try {
            val j = JSONObject(t)
            val loc = j.optString("locality", "")
            if (loc.isNotBlank()) loc else j.optString("city", "")
        } catch (e: Exception) {
            ""
        }
    }

    private fun ipLocate(): IpLoc? {
        val t = httpGet("https://ipwho.is/?lang=zh-CN") ?: return null
        return try {
            val j = JSONObject(t)
            if (!j.optBoolean("success", false)) {
                null
            } else {
                val la = j.optDouble("latitude", Double.NaN)
                val lo = j.optDouble("longitude", Double.NaN)
                if (la.isNaN() || lo.isNaN()) null else IpLoc(la, lo, j.optString("city", ""))
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)

    private fun httpGet(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "IslandPhone")
            if (conn.responseCode != 200) null else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (e: Exception) {
                // 关不掉也没事
            }
        }
    }

    private fun condText(code: Int): String = when (code) {
        0, 1 -> "晴"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55, 61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        56, 57, 66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "雪"
        80, 81 -> "阵雨"
        82 -> "暴雨"
        85, 86 -> "阵雪"
        95, 96, 99 -> "雷阵雨"
        else -> "多云"
    }

    private fun aqiText(aqi: Double): String = when {
        aqi < 0.0 -> ""
        aqi <= 50.0 -> "优"
        aqi <= 100.0 -> "良"
        aqi <= 150.0 -> "轻度污染"
        aqi <= 200.0 -> "中度污染"
        aqi <= 300.0 -> "重度污染"
        else -> "严重污染"
    }

    // 上次查到的天气存在手机文件里，重开 App 马上就有得显示
    private fun load(c: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            loaded = true
            try {
                val f = File(c.applicationContext.filesDir, "weather_cache.json")
                if (f.exists()) {
                    val j = JSONObject(f.readText())
                    snap = WeatherSnap(
                        temp = j.getDouble("temp"),
                        code = j.getInt("code"),
                        cond = j.optString("cond", ""),
                        min = j.getDouble("min"),
                        max = j.getDouble("max"),
                        aqi = j.optDouble("aqi", -1.0),
                        city = j.optString("city", ""),
                        updated = j.getLong("updated"),
                        isDay = j.optBoolean("isDay", true),
                        lat = j.getDouble("lat"),
                        lon = j.getDouble("lon"),
                        precise = j.optBoolean("precise", false),
                    )
                }
            } catch (e: Exception) {
                // 读不出来就当没有
            }
        }
    }

    private fun save(c: Context) {
        val s = snap ?: return
        try {
            val j = JSONObject()
            j.put("temp", s.temp)
            j.put("code", s.code)
            j.put("cond", s.cond)
            j.put("min", s.min)
            j.put("max", s.max)
            j.put("aqi", s.aqi)
            j.put("city", s.city)
            j.put("updated", s.updated)
            j.put("isDay", s.isDay)
            j.put("lat", s.lat)
            j.put("lon", s.lon)
            j.put("precise", s.precise)
            File(c.applicationContext.filesDir, "weather_cache.json").writeText(j.toString())
        } catch (e: Exception) {
            // 写不进去下次再存
        }
    }
}

// 给脚本的 device.getWeather() 和 device.requestLocation()
internal fun Interp.installWeather(dev: JsObject) {
    dev.props["getWeather"] = nf("getWeather") { _, _ -> CwWeather.read() }
    dev.props["requestLocation"] = nf("requestLocation") { _, _ -> CwWeather.requestLocation() }
}
