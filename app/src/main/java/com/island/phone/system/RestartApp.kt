package com.island.phone.system

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

// 覆盖导入或清空数据后，数据已经换掉，必须重新打开才能读到新数据
fun restartApp(context: Context) {
    val app = context.applicationContext
    val intent = app.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    app.startActivity(intent)
    Handler(Looper.getMainLooper()).postDelayed({ Runtime.getRuntime().exit(0) }, 300)
}
