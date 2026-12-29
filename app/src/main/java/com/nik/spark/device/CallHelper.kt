package com.nik.spark.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.nik.spark.core.Prefs

object CallHelper {
    data class Match(val name: String, val number: String, val trusted: Boolean)

    fun find(c: Context, query: String): Match? {
        val q = query.lowercase().trim().removePrefix("to ").removePrefix("my ").trim()
        if (q.isBlank()) return null
        val favs = Prefs.favourites(c)
        favs[q]?.let { return Match(q, it, true) }
        favs.entries.firstOrNull { q.contains(it.key) }?.let { return Match(it.key, it.value, true) }
        if (q.count { it.isDigit() } >= 5) return Match(q, q.filter { it.isDigit() || it == '+' }, false)
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val cur = c.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", arrayOf("%$q%"), null
        ) ?: return null
        cur.use { if (it.moveToFirst()) return Match(it.getString(0), it.getString(1), false) }
        return null
    }

    /** TelecomManager.placeCall works from the background service, so calls work while locked. */
    @SuppressLint("MissingPermission")
    fun call(c: Context, number: String): Boolean {
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return false
        return try {
            c.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), Bundle())
            true
        } catch (e: Exception) { false }
    }
}
