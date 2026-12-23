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

    fun neededPermissions(): Array<String> = listOfNotNull(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG,
        audioPermission(),
        if (Build.VERSION.SDK_INT <= 29) Manifest.permission.WRITE_EXTERNAL_STORAGE else null
    ).toTypedArray()

    /** Android 12+: has the telecaller allowed "Media management", so recordings can be deleted without a prompt? */
    fun canDeleteSilently(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31) MediaStore.canManageMedia(ctx) else true

    fun openMediaManagementSetting(ctx: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        try {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_MANAGE_MEDIA, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /**
     * Deletes the phone's copy of recordings. Returns null when done directly; otherwise returns the
     * system request the activity must launch (with "Media management" allowed it completes without a prompt).
     */
    fun deleteRecordings(ctx: Context, uris: List<Uri>): android.content.IntentSender? {
        if (uris.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= 30) {
            return MediaStore.createDeleteRequest(ctx.contentResolver, uris).intentSender
        }
        var ask: android.content.IntentSender? = null
        for (u in uris) {
            try {
                ctx.contentResolver.delete(u, null, null)
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT == 29 && e is android.app.RecoverableSecurityException && ask == null)
                    ask = e.userAction.actionIntent.intentSender
            } catch (_: Exception) { }
        }
        return ask
    }

    fun startCall(ctx: Context, leadId: String, mobile: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString("lead", leadId).putString("mobile", mobile)
            .putLong("start", System.currentTimeMillis()).apply()
        val uri = Uri.parse("tel:+91$mobile")
        val intent = if (has(ctx, Manifest.permission.CALL_PHONE))
            Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        simHandle(ctx, simChoice(ctx))?.let { intent.putExtra(android.telecom.TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    }

    // ---- Per-phone calling settings: which SIM to call from, which WhatsApp to open ----
    private const val SETTINGS = "call_settings"
    const val WA_BUSINESS = "com.whatsapp.w4b"
    const val WA_NORMAL = "com.whatsapp"

    /** -1 = phone default, 0 = SIM 1, 1 = SIM 2 */
    fun simChoice(ctx: Context): Int = ctx.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getInt("sim", -1)
    fun setSimChoice(ctx: Context, v: Int) = ctx.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().putInt("sim", v).apply()

    fun installed(ctx: Context, pkg: String): Boolean =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    fun waChoice(ctx: Context): String = ctx.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE)
        .getString("wa", null) ?: if (installed(ctx, WA_BUSINESS)) WA_BUSINESS else WA_NORMAL
    fun setWaChoice(ctx: Context, v: String) = ctx.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit().putString("wa", v).apply()

    /** SIM labels on this phone, e.g. ["Jio", "Airtel"]; empty without the phone-state permission. */
    @Suppress("MissingPermission")
    fun simLabels(ctx: Context): List<String> {
        if (!has(ctx, Manifest.permission.READ_PHONE_STATE)) return emptyList()
        return runCatching {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager
            tm.callCapablePhoneAccounts.map { tm.getPhoneAccount(it)?.label?.toString().orEmpty() }
        }.getOrDefault(emptyList())
    }

    @Suppress("MissingPermission")
    private fun simHandle(ctx: Context, idx: Int): android.telecom.PhoneAccountHandle? {
        if (idx < 0 || !has(ctx, Manifest.permission.READ_PHONE_STATE)) return null
        return runCatching {
            val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as android.telecom.TelecomManager
            tm.callCapablePhoneAccounts.getOrNull(idx)
        }.getOrNull()
    }

    /** Opens a WhatsApp chat in the WhatsApp app chosen for this phone (Business by default). */
    fun openWhatsApp(ctx: Context, mobile: String) {
        val uri = Uri.parse("https://wa.me/91$mobile")
        val pkg = waChoice(ctx)
        val i = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (installed(ctx, pkg)) i.setPackage(pkg)
        try { ctx.startActivity(i) } catch (_: Exception) { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
        val last10 = mobile.filter { it.isDigit() }.takeLast(10)
        if (last10.length < 10) return 0
        return sweepCallLog(ctx, setOf(last10), 0L)
    }

    /**
     * Deletes call-log rows (last 30 days) whose number is one of [numbers] (last 10 digits)
     * and that are older than [olderThanMs]. Matches on digits only, so numbers saved as
     * "+91 98260-31666" or "098260 31666" are caught too.
     */
    fun sweepCallLog(ctx: Context, numbers: Set<String>, olderThanMs: Long): Int {
        if (numbers.isEmpty()) return 0
        if (!has(ctx, Manifest.permission.WRITE_CALL_LOG) || !has(ctx, Manifest.permission.READ_CALL_LOG)) return 0
        val now = System.currentTimeMillis()
        return try {
            val ids = mutableListOf<Long>()
            ctx.contentResolver.query(
                CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE),
                "${CallLog.Calls.DATE} >= ?", arrayOf((now - 30L * 86_400_000L).toString()), null
            )?.use { c ->
                while (c.moveToNext()) {
                    val num = (c.getString(1) ?: "").filter { it.isDigit() }.takeLast(10)
                    val date = c.getLong(2)
                    if (num.length == 10 && num in numbers && now - date >= olderThanMs) ids.add(c.getLong(0))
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
