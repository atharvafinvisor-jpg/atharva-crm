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
        "New" to "नई", "Contacted" to "कॉन्टैक्टेड", "Interested" to "इंटरेस्टेड",
        "Follow-up" to "फॉलो-अप", "Docs Pending" to "डॉक्यूमेंट बाकी", "Login" to "लॉगिन",
        "Approved" to "अप्रूव्ड", "Disbursed" to "डिसबर्स्ड", "Rejected" to "रिजेक्ट",
        "Not Interested" to "इंटरेस्ट नहीं", "Not Eligible" to "एलिजिबल नहीं",
        "Dead" to "डेड / गलत नंबर"
    )
    val CLOSED = setOf("Disbursed", "Rejected", "Not Interested", "Not Eligible", "Dead")
    val ADVANCED = setOf("Login", "Approved", "Disbursed")
    val APPROVED_ROLES = setOf("Admin", "Team Leader", "Telecaller", "Sub-DSA")
    val ADMIN_ROLES = setOf("Admin", "Team Leader")

    // Same keys as the web CRM so both read the same data.
    val DISPS = listOf(
        Disp("Interested", "इंटरेस्टेड", true, "Interested", true),
        Disp("Call Back", "कॉल बैक / फॉलो-अप", true, "Follow-up", true),
        Disp("Docs Pending", "डॉक्यूमेंट बाकी", true, "Docs Pending", true),
        Disp("Not Interested", "इंटरेस्ट नहीं", true, "Not Interested", false),
        Disp("Not Eligible", "एलिजिबल नहीं", true, "Not Eligible", false),
        Disp("Already Taken", "लोन ले चुका", true, "Not Interested", false),
        Disp("DND", "DND / कॉल मत करो", true, "Dead", false),
        Disp("Ringing", "रिंग - नहीं उठाया", false, "", true),
        Disp("Busy", "बिज़ी / कट किया", false, "", true),
        Disp("Switched Off", "स्विच ऑफ", false, "", true),
        Disp("Not Reachable", "नॉट रीचेबल", false, "", true),
        Disp("Wrong Number", "गलत नंबर", false, "Dead", false)
    )

    fun disp(key: String?): Disp? = DISPS.firstOrNull { it.key == key }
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
    val note: String
)
