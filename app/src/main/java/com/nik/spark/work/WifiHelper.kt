package com.nik.spark.work

import android.content.Context
import android.net.wifi.WifiManager

object WifiHelper {
    @Suppress("DEPRECATION")
    fun currentSsid(c: Context): String {
        val wm = c.applicationContext.getSystemService(WifiManager::class.java) ?: return ""
        return clean(runCatching { wm.connectionInfo?.ssid }.getOrNull())
    }

    fun clean(s: String?): String = (s ?: "").trim('"').let { if (it == "<unknown ssid>") "" else it }
}
