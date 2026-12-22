package com.atharvafinvisor.crm

import android.Manifest
import android.content.Context
import android.telephony.TelephonyManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Removes a dialled customer number from the phone's call log about 5 minutes after the call.
 * Runs through WorkManager, so it still happens if the telecaller closes the app or never
 * comes back to it after the call.
 */
class CallLogCleaner(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val mobile = inputData.getString(KEY_MOBILE) ?: return Result.success()
        val tries = inputData.getInt(KEY_TRIES, 0)
        // Call still going on: try again in 5 minutes (at most ~2 hours).
        if (onCall(applicationContext) && tries < 24) {
            schedule(applicationContext, mobile, tries + 1)
            return Result.success()
        }
        CallHelper.deleteFromCallLog(applicationContext, mobile)
        return Result.success()
    }

    companion object {
        private const val KEY_MOBILE = "mobile"
        private const val KEY_TRIES = "tries"
        const val DELAY_MIN = 5L

        /** (Re)starts the 5-minute timer for this number. The newest call to a number wins. */
        fun schedule(ctx: Context, mobile: String, tries: Int = 0) {
            val last10 = mobile.filter { it.isDigit() }.takeLast(10)
            if (last10.length < 10) return
            val req = OneTimeWorkRequestBuilder<CallLogCleaner>()
                .setInitialDelay(DELAY_MIN, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_MOBILE to last10, KEY_TRIES to tries))
                .addTag("clearCallLog")
                .build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniqueWork("clearCallLog_$last10", ExistingWorkPolicy.REPLACE, req)
        }

        @Suppress("DEPRECATION")
        private fun onCall(ctx: Context): Boolean = try {
            if (!CallHelper.has(ctx, Manifest.permission.READ_PHONE_STATE)) false
            else (ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).callState == TelephonyManager.CALL_STATE_OFFHOOK
        } catch (e: Exception) { false }
    }
}
