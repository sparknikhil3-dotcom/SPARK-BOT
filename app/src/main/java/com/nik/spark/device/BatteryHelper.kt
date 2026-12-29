package com.nik.spark.device

import android.content.Context
import android.os.BatteryManager

object BatteryHelper {
    fun level(c: Context): Int =
        c.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1

    fun isCharging(c: Context): Boolean = c.getSystemService(BatteryManager::class.java)?.isCharging ?: false
}
