package com.atharvafinvisor.crm

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.MediaStore
import androidx.core.content.ContextCompat

data class PendingCall(val leadId: String, val mobile: String, val start: Long)
data class CallInfo(val durationSec: Long, val date: Long)
data class Recording(val uri: Uri, val name: String)

/** Places SIM calls and reads back what happened from the phone's call log and recordings. */
object CallHelper {
    private const val PREF = "pending_call"

    fun has(ctx: Context, perm: String) =
        ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    fun audioPermission(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun neededPermissions(): Array<String> = arrayOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG,
        audioPermission()
    )

    fun startCall(ctx: Context, leadId: String, mobile: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString("lead", leadId).putString("mobile", mobile)
            .putLong("start", System.currentTimeMillis()).apply()
        val uri = Uri.parse("tel:+91$mobile")
        val intent = if (has(ctx, Manifest.permission.CALL_PHONE))
            Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    fun pending(ctx: Context): PendingCall? {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val lead = p.getString("lead", null) ?: return null
        return PendingCall(lead, p.getString("mobile", "") ?: "", p.getLong("start", 0L))
    }

    fun clearPending(ctx: Context) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply()
    }

    /** Latest call-log row for this number since the call was started. */
    fun findCall(ctx: Context, mobile: String, start: Long): CallInfo? {
        if (!has(ctx, Manifest.permission.READ_CALL_LOG) || mobile.length < 10) return null
        val proj = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.DURATION, CallLog.Calls.DATE)
        return try {
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI, proj,
                "${CallLog.Calls.DATE} >= ?", arrayOf((start - 20_000).toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val num = (c.getString(0) ?: "").filter { it.isDigit() }
                    if (num.endsWith(mobile.takeLast(10))) return@use CallInfo(c.getLong(1), c.getLong(2))
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Removes every call-log row for this customer's number, so customer numbers
     * don't pile up in the telecaller's Recents / call history. Returns rows removed.
     */
    fun deleteFromCallLog(ctx: Context, mobile: String): Int {
        if (!has(ctx, Manifest.permission.WRITE_CALL_LOG) || !has(ctx, Manifest.permission.READ_CALL_LOG)) return 0
        val last10 = mobile.filter { it.isDigit() }.takeLast(10)
        if (last10.length < 10) return 0
        return try {
            val ids = mutableListOf<Long>()
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER),
                "${CallLog.Calls.NUMBER} LIKE ?", arrayOf("%" + last10), null
            )?.use { c ->
                while (c.moveToNext()) {
                    val num = (c.getString(1) ?: "").filter { it.isDigit() }
                    if (num.endsWith(last10)) ids.add(c.getLong(0))
                }
            }
            var n = 0
            ids.forEach { id ->
                n += ctx.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} = ?", arrayOf(id.toString()))
            }
            n
        } catch (e: Exception) {
            0
        }
    }

    /** Newest audio file the phone's call recorder saved after the call started. */
    fun findRecording(ctx: Context, start: Long, mobile: String): Recording? {
        if (!has(ctx, audioPermission())) return null
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED
        )
        return try {
            ctx.contentResolver.query(
                base, proj,
                "${MediaStore.MediaColumns.DATE_ADDED} >= ?", arrayOf(((start / 1000) - 10).toString()),
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { c ->
                var fallback: Recording? = null
                while (c.moveToNext()) {
                    val size = c.getLong(2)
                    if (size <= 0) continue
                    val name = c.getString(1) ?: "recording"
                    val rec = Recording(ContentUris.withAppendedId(base, c.getLong(0)), name)
                    // Prefer a file whose name carries the customer's number.
                    if (name.filter { it.isDigit() }.contains(mobile.takeLast(10))) return@use rec
                    if (fallback == null) fallback = rec
                }
                fallback
            }
        } catch (e: Exception) {
            null
        }
    }
}
