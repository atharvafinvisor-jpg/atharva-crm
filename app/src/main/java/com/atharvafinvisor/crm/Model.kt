package com.atharvafinvisor.crm

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Disp(
    val key: String,
    val label: String,
    val connected: Boolean,
    val stage: String,
    val needsFollowUp: Boolean
)

object C {
    val STAGES = listOf(
        "New" to "New", "Contacted" to "Contacted", "Interested" to "Interested",
        "Follow-up" to "Follow-up", "Docs Pending" to "Documents pending", "Login" to "Login",
        "Approved" to "Approved", "Disbursed" to "Disbursed", "Rejected" to "Rejected",
        "Not Interested" to "Not interested", "Not Eligible" to "Not eligible",
        "Dead" to "Dead / wrong number"
    )
    val CLOSED = setOf("Disbursed", "Rejected", "Not Interested", "Not Eligible", "Dead")
    val ADVANCED = setOf("Login", "Approved", "Disbursed")
    val APPROVED_ROLES = setOf("Admin", "Team Leader", "Telecaller", "Sub-DSA", "Founder", "Operation Head", "RSM", "ASM", "Partner", "Referral", "Sales Manager")
    val MGR_ROLES = setOf("Sub-DSA", "RSM", "ASM", "Operation Head", "Sales Manager", "Team Leader", "Partner")   // see and allot their own team
    val ADMIN_ROLES = setOf("Admin", "Founder")   // only the Admin manages settings, data, numbers and recordings

    // Customer profile (product). Values match the web CRM's product list.
    val PROFILES = listOf(
        "DL - Doctor Loan" to "Doctor loan", "CA Loan" to "CA", "BL - Business Loan" to "BL",
        "LAP" to "LAP", "HL - Home Loan" to "HL", "PL - Personal Loan" to "PL"
    )

    // Same keys as the web CRM so both read the same data.
    val DISPS = listOf(
        Disp("Interested", "Interested", true, "Interested", true),
        Disp("Call Back", "Call back / follow-up", true, "Follow-up", true),
        Disp("Docs Pending", "Documents pending", true, "Docs Pending", true),
        Disp("Not Interested", "Not interested", true, "Not Interested", false),
        Disp("Not Eligible", "Not eligible", true, "Not Eligible", false),
        Disp("Already Taken", "Already took loan", true, "Not Interested", false),
        Disp("DND", "DND / do not call", true, "Dead", false),
        Disp("Ringing", "Ringing - not picked", false, "", true),
        Disp("Busy", "Busy / cut the call", false, "", true),
        Disp("Switched Off", "Switched off", false, "", true),
        Disp("Not Reachable", "Not reachable", false, "", true),
        Disp("Wrong Number", "Wrong number", false, "Dead", false)
    )

    fun disp(key: String?): Disp? = DISPS.firstOrNull { it.key == key }
    /** Outcomes after which the telecaller is offered the WhatsApp message with reply links. */
    val WA_DISPS = setOf("Ringing", "Busy", "Switched Off", "Not Reachable")
    fun stageLabel(s: String?): String {
        val k = if (s.isNullOrEmpty()) "New" else s
        return STAGES.firstOrNull { it.first == k }?.second ?: k
    }

    private val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun today(): String = dayFmt.format(Date())
    fun addDays(n: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, n)
        return dayFmt.format(c.time)
    }

    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    fun shortDate(s: String): String {
        val p = s.split("-")
        if (p.size != 3) return s
        val m = p[1].toIntOrNull() ?: return s
        return "${p[2].toIntOrNull() ?: p[2]} ${months.getOrElse(m - 1) { "" }}"
    }

    fun timeOf(ms: Long): String {
        if (ms <= 0) return ""
        return SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(ms))
    }
}

class Lead(val id: String, private val m: Map<String, Any?>) {
    fun s(k: String): String = when (val v = m[k]) {
        null -> ""
        is String -> v
        is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
        else -> v.toString()
    }

    private fun n(k: String): Long = (m[k] as? Number)?.toLong() ?: 0L

    val name get() = s("name")
    val mobile get() = s("mobile")
    val city get() = s("city")
    val product get() = s("product")
    val amount get() = s("amount")
    val source get() = s("source")
    val stage get() = s("stage").ifEmpty { "New" }
    val nextFU get() = s("nextFU")
    val fuTime get() = s("fuTime")
    val lastDisp get() = s("lastDisp")
    val notes get() = s("notes")
    val bank get() = s("bank")
    val attempts get() = n("attempts")
    val lastCallAt get() = n("lastCallAt")
    val createdAt get() = n("createdAt")
    val isClosed get() = stage in C.CLOSED
    val waAns get() = s("waAns")
    val waAt get() = n("waAt")
    /** Number as shown to telecallers: first 2 and last 2 digits only. */
    val maskedMobile: String get() = if (mobile.length >= 4) mobile.take(2) + "xxxxxx" + mobile.takeLast(2) else "xxxxxxxxxx"

    @Suppress("UNCHECKED_CAST")
    val hist: List<Map<String, Any?>>
        get() = (m["hist"] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()
}

data class Outcome(
    val leadId: String,
    val connected: Boolean?,
    val durationSec: Long,
    val recordingUri: String?,
    val recordingName: String?,
    val note: String,
    val recUrl: String? = null
)
