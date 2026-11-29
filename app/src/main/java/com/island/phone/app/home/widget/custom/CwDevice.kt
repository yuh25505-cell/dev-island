package com.island.phone.app.home.widget.custom

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.app.ActivityManager
import java.util.Locale
import java.util.TimeZone

// 组件脚本可以读的“岛屿机以外”的真实手机数据：电量、手机信息、天气等
internal object CwDevice {
    @Volatile
    var ctx: Context? = null

    // 桌面上正在显示的组件登记的“弹出定位权限”的方法，只在主线程用
    val askHooks = ArrayList<() -> Unit>()

    fun attach(c: Context) {
        if (ctx == null) ctx = c.applicationContext
    }
}

private fun round1(v: Double): Double = Math.round(v * 10.0) / 10.0

private fun gb(bytes: Long): Double = round1(bytes / 1073741824.0)

private fun readBattery(): JsObject {
    val o = JsObject()
    var available = false
    var level = -1.0
    var charging = false
    var full = false
    var plugged = "none"
    var status = "unknown"
    var temperature = -1.0
    var voltage = -1.0
    try {
        val c = CwDevice.ctx
        val it = if (c == null) null else c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (it != null) {
            val lv = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val sc = it.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (lv >= 0 && sc > 0) {
                level = Math.round(lv * 100.0 / sc).toDouble()
                available = true
            }
            val st = it.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            status = when (st) {
                BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
                BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
                BatteryManager.BATTERY_STATUS_FULL -> "full"
                BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "notcharging"
                else -> "unknown"
            }
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            full = st == BatteryManager.BATTERY_STATUS_FULL
            val pl = it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            plugged = when (pl) {
                BatteryManager.BATTERY_PLUGGED_AC -> "ac"
                BatteryManager.BATTERY_PLUGGED_USB -> "usb"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
                else -> "none"
            }
            val tp = it.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            if (tp != Int.MIN_VALUE) temperature = round1(tp / 10.0)
            val vt = it.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            if (vt > 0) voltage = Math.round(vt / 1000.0 * 100.0) / 100.0
        }
    } catch (e: Exception) {
        // 读不到就返回默认值
    }
    o.props["available"] = available
    o.props["level"] = level
    o.props["charging"] = charging
    o.props["full"] = full
    o.props["plugged"] = plugged
    o.props["status"] = status
    o.props["temperature"] = temperature
    o.props["voltage"] = voltage
    return o
}

private fun readInfo(): JsObject {
    val o = JsObject()
    o.props["brand"] = Build.BRAND ?: ""
    o.props["model"] = Build.MODEL ?: ""
    o.props["android"] = Build.VERSION.RELEASE ?: ""
    o.props["sdk"] = Build.VERSION.SDK_INT.toDouble()
    o.props["language"] = Locale.getDefault().toLanguageTag()
    o.props["timezone"] = TimeZone.getDefault().id
    var storageTotal = -1.0
    var storageFree = -1.0
    try {
        val sf = StatFs(Environment.getDataDirectory().path)
        storageTotal = gb(sf.totalBytes)
        storageFree = gb(sf.availableBytes)
    } catch (e: Exception) {
        // 读不到就用默认值
    }
    o.props["storageTotal"] = storageTotal
    o.props["storageFree"] = storageFree
    var memTotal = -1.0
    var memFree = -1.0
    try {
        val c = CwDevice.ctx
        val am = c?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            memTotal = gb(mi.totalMem)
            memFree = gb(mi.availMem)
        }
    } catch (e: Exception) {
        // 读不到就用默认值
    }
    o.props["memoryTotal"] = memTotal
    o.props["memoryFree"] = memFree
    return o
}

// 给脚本的全局对象 device：getBattery()、getInfo()、getWeather()、requestLocation()
internal fun Interp.installDevice() {
    val dev = JsObject()
    dev.props["getBattery"] = nf("getBattery") { _, _ -> readBattery() }
    dev.props["getInfo"] = nf("getInfo") { _, _ -> readInfo() }
    installWeather(dev)
    global.vars["device"] = dev
}
