@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.atharvafinvisor.crm

import androidx.compose.ui.draw.clip
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

private val Ink = Color(0xFF111214)
private val Accent = Color(0xFFFF4F00)
private val Alu = Color(0xFFE9EAEC)
private val Ok = Color(0xFF137A3E)
private val Bad = Color(0xFFB42318)
private val Muted = Color(0xFF5D626B)

@Composable
fun CrmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Accent, onPrimary = Color.White, secondary = Ink,
            background = Alu, surface = Color.White
        ),
        content = content
    )
}

@Composable
fun AppRoot(vm: AppViewModel) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snack.showSnackbar(it); vm.message = null }
    }
    Scaffold(snackbarHost = { SnackbarHost(snack) }, containerColor = Alu) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                vm.uid == null -> AuthScreen(vm)
                !vm.profileLoaded -> Loading("Loading profile…")
                !vm.approved -> PendingScreen(vm)
                vm.openLeadId != null && vm.lead(vm.openLeadId) != null -> LeadScreen(vm, vm.lead(vm.openLeadId)!!)
                vm.showAdminWeb && vm.isAdmin -> AdminWebScreen(vm)
                vm.showTeam && vm.isAdmin -> TeamScreen(vm)
                else -> HomeScreen(vm)
            }
            if (vm.checkingCall) Loading("Checking the call details…", overlay = true)
            vm.nextCall?.let { AutoDialDialog(vm, it) }
        }
    }
}

@Composable
private fun Loading(text: String, overlay: Boolean = false) {
    Box(
        Modifier.fillMaxSize().background(if (overlay) Color(0x99000000) else Alu),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Accent)
            Spacer(Modifier.height(12.dp))
            Text(text, color = if (overlay) Color.White else Ink)
        }
    }
}

// ---------------- auth ----------------
@Composable
private fun AuthScreen(vm: AppViewModel) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.mipmap.logo),
            contentDescription = "Atharva Finvisor",
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth
        )
        Text(if (register) "Create a new account" else "Log in to the telecalling CRM", color = Muted)
        if (register) {
            OutlinedTextField(name, { name = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(
                mobile, { mobile = it }, label = { Text("Mobile") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            )
        }
        OutlinedTextField(
            email, { email = AppViewModel.cleanEmail(it) }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrect = false)
        )
        OutlinedTextField(
            pass, { pass = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Button(
            onClick = { if (register) vm.register(name, mobile, email, pass) else vm.login(email, pass) },
            enabled = !vm.busy, modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(if (vm.busy) "Please wait…" else if (register) "Register" else "Login") }
        if (!register) TextButton(onClick = { vm.resetPassword(email) }, modifier = Modifier.fillMaxWidth()) {
            Text("Forgot password?", color = Ink)
        }
        TextButton(onClick = { register = !register }, modifier = Modifier.fillMaxWidth()) {
            Text(if (register) "Already have an account? Log in" else "New user? Register", color = Ink)
        }
    }
}

@Composable
private fun PendingScreen(vm: AppViewModel) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(R.mipmap.logo),
            contentDescription = "Atharva Finvisor",
            modifier = Modifier.fillMaxWidth(0.8f).clip(RoundedCornerShape(16.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text("Hello ${vm.name}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (vm.profile?.get("active") == false) "Your account has been deactivated. Please contact the Admin."
            else "Your account is waiting for Admin approval. Your leads will appear here once approved.",
            color = Muted
        )
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { vm.logout() }) { Text("Log out") }
    }
}

// ---------------- home ----------------
@Composable
private fun HomeScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { !it }) vm.message = "Allow call, call log and recording access so everything is recorded automatically"
    }
    LaunchedEffect(Unit) {
        val missing = CallHelper.neededPermissions().filter { !CallHelper.has(ctx, it) }
        if (missing.isNotEmpty()) perms.launch(missing.toTypedArray())
    }
    var tab by rememberSaveable { mutableStateOf(0) }
    val lists = listOf(
        "Today/overdue" to vm.dueFollowUps(), "New" to vm.fresh(),
        "Upcoming" to vm.upcoming(), "All" to vm.all()
    )
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Atharva CRM", fontWeight = FontWeight.Bold)
                    Text("${vm.name} · ${vm.role.ifEmpty { "Admin" }}", fontSize = 12.sp, color = Color(0xFFB9BEC6))
                }
            },
            actions = {
                if (vm.isAdmin) TextButton(onClick = { vm.openTeam() }) { Text("Team", color = Color.White) }
                if (vm.isAdmin && BuildConfig.WEB_URL.isNotEmpty()) {
                    TextButton(onClick = {
                        vm.showAdminWeb = true
                    }) { Text("Admin", color = Color.White) }
                }
                TextButton(onClick = { vm.logout() }) { Text("Log out", color = Color(0xFFB9BEC6)) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White)
        )
        TodayStats(vm)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(checked = vm.autoDial, onCheckedChange = { vm.autoDial = it })
            Spacer(Modifier.width(8.dp))
            Text("Auto-dial", fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Button(onClick = {
                val n = vm.nextInQueue(null)
                if (n == null) vm.message = "No leads left to call" else vm.call(ctx, n)
            }) { Text("Next call ▶") }
        }
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Alu, edgePadding = 8.dp) {
            lists.forEachIndexed { i, (label, l) ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text("$label ${l.size}") })
            }
        }
        val list = lists[tab].second
        if (!vm.leadsLoaded) Loading("Loading leads…")
        else if (list.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No leads in this list", color = Muted)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(list, key = { it.id }) { l -> LeadCard(l, vm.isAdmin) { vm.openLeadId = l.id; vm.outcome = null } }
            }
        }
    }
}

// ---------------- admin: website inside the app ----------------
@android.annotation.SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminWebScreen(vm: AppViewModel) {
    var web by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var fileCb by remember { mutableStateOf<android.webkit.ValueCallback<Array<Uri>>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCb?.onReceiveValue(android.webkit.WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCb = null
    }
    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else vm.showAdminWeb = false
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Admin", fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.showAdminWeb = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            actions = { TextButton(onClick = { web?.reload() }) { Text("Reload", color = Color.White) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White)
        )
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                android.webkit.WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.databaseEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: android.webkit.WebView, request: android.webkit.WebResourceRequest
                        ): Boolean {
                            val u = request.url
                            val h = u.host.orEmpty()
                            val inApp = (u.scheme == "https" || u.scheme == "http") &&
                                (h.endsWith("github.io") || h.contains("firebase") || h.contains("googleapis") || h.contains("gstatic"))
                            if (inApp) return false
                            try { c.startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) { }
                            return true
                        }
                    }
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onShowFileChooser(
                            view: android.webkit.WebView?, cb: android.webkit.ValueCallback<Array<Uri>>?,
                            params: FileChooserParams?
                        ): Boolean {
                            fileCb?.onReceiveValue(null)
                            fileCb = cb
                            return try {
                                picker.launch(params!!.createIntent()); true
                            } catch (_: Exception) {
                                fileCb = null; false
                            }
                        }
                    }
                    loadUrl(BuildConfig.WEB_URL)
                    web = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

// ---------------- admin: team ----------------
@Composable
private fun TeamScreen(vm: AppViewModel) {
    BackHandler { vm.showTeam = false }
    val all = vm.teamCalls.values.flatten()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Team today", fontWeight = FontWeight.Bold)
                    Text(C.shortDate(C.today()), fontSize = 12.sp, color = Color(0xFFB9BEC6))
                }
            },
            navigationIcon = { TextButton(onClick = { vm.showTeam = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            actions = {
                TextButton(onClick = { vm.refreshCounts() }) {
                    Text(if (vm.countsLoading) "Loading…" else "Refresh", color = Color.White)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White)
        )
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("Calls", all.size.toString(), Modifier.weight(1f))
            Stat("Connected", all.count { it["conn"] == true }.toString(), Modifier.weight(1f))
            Stat("Interested", all.count { it["disp"] == "Interested" || it["int"] == "yes" }.toString(), Modifier.weight(1f))
            Stat("Unallotted", (vm.leadCounts[""] ?: 0L).toString(), Modifier.weight(1f), hot = true)
        }
        if (vm.team.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Loading team…", color = Muted) }
        } else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(vm.team, key = { it.id }) { m -> MemberCard(vm, m) }
        }
    }
}

@Composable
private fun MemberCard(vm: AppViewModel, m: AppViewModel.Member) {
    val c = vm.teamCalls[m.id].orEmpty()
    val conn = c.count { it["conn"] == true }
    val intr = c.count { it["disp"] == "Interested" || it["int"] == "yes" }
    val talk = c.sumOf { (it["durSec"] as? Number)?.toLong() ?: 0L }
    val last = c.maxOfOrNull { (it["at"] as? Number)?.toLong() ?: 0L } ?: 0L
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(
                    if (!m.active) "Inactive" else m.role.ifEmpty { "—" },
                    fontSize = 12.sp, color = if (!m.active || m.role == "pending") Bad else Muted
                )
            }
            if (m.mobile.isNotEmpty()) Text(m.mobile, fontSize = 13.sp, color = Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mini("Leads", (vm.leadCounts[m.id] ?: 0L).toString(), Modifier.weight(1f))
                Mini("Calls", c.size.toString(), Modifier.weight(1f))
                Mini("Connected", conn.toString(), Modifier.weight(1f))
                Mini("Interested", intr.toString(), Modifier.weight(1f))
            }
            Text(
                if (c.isEmpty()) "No calls today"
                else "Talk time ${AppViewModel.fmtDur(talk)} · last call ${C.timeOf(last)}",
                fontSize = 12.sp, color = Muted
            )
        }
    }
}

@Composable
private fun Mini(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Alu, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(label, fontSize = 10.sp, color = Muted)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
    }
}

@Composable
private fun TodayStats(vm: AppViewModel) {
    val c = vm.todayCalls
    val conn = c.count { it["conn"] == true }
    val intr = c.count { it["disp"] == "Interested" || it["int"] == "yes" }
    Row(
        Modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Stat("Calls today", c.size.toString(), Modifier.weight(1f))
        Stat("Connected", conn.toString(), Modifier.weight(1f))
        Stat("Interested", intr.toString(), Modifier.weight(1f))
        Stat("Follow-up", vm.dueFollowUps().size.toString(), Modifier.weight(1f), hot = true)
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, hot: Boolean = false) {
    Card(
        modifier, shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(label, fontSize = 11.sp, color = Muted)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = if (hot) Accent else Ink)
        }
    }
}

@Composable
private fun LeadCard(l: Lead, showNumber: Boolean, onClick: () -> Unit) {
    val overdue = l.nextFU.isNotEmpty() && l.nextFU < C.today() && !l.isClosed
    Card(
        Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.name.ifEmpty { "No name" }, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(C.stageLabel(l.stage), fontSize = 12.sp, color = if (l.isClosed) Bad else Ink, fontWeight = FontWeight.Medium)
            }
            Text("${if (showNumber) l.mobile else l.maskedMobile} · ${l.city}${if (l.product.isNotEmpty()) " · " + l.product.substringBefore(" - ") else ""}", color = Muted, fontSize = 13.sp)
            if (l.lastDisp.isNotEmpty() || l.nextFU.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row {
                    if (l.lastDisp.isNotEmpty()) Text((C.disp(l.lastDisp)?.label ?: l.lastDisp) + "  ", fontSize = 13.sp)
                    if (l.nextFU.isNotEmpty()) Text(
                        "Follow-up: ${C.shortDate(l.nextFU)} ${l.fuTime}", fontSize = 13.sp,
                        color = if (overdue) Bad else Ink, fontWeight = if (overdue) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

// ---------------- lead + outcome ----------------
@Composable
private fun LeadScreen(vm: AppViewModel, l: Lead) {
    val ctx = LocalContext.current
    BackHandler { vm.openLeadId = null; vm.outcome = null }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(l.name.ifEmpty { "Lead" }, fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.openLeadId = null; vm.outcome = null }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink, titleContentColor = Color.White)
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            Text(if (vm.isAdmin) l.mobile else l.maskedMobile, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(l.city, l.product, l.source, C.stageLabel(l.stage)).filter { it.isNotEmpty() }.joinToString(" · "),
                color = Muted
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.call(ctx, l) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("📞 Call", fontSize = 16.sp) }
                if (vm.isAdmin) OutlinedButton(
                    onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91${l.mobile}"))) },
                    modifier = Modifier.height(52.dp)
                ) { Text("WhatsApp") }
            }
            Spacer(Modifier.height(14.dp))
            OutcomeForm(vm, l)
            Spacer(Modifier.height(14.dp))
            Text("Call history", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(6.dp))
            if (l.hist.isEmpty()) Text("No calls recorded yet", color = Muted)
            l.hist.forEach { h -> HistItem(h) }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun HistItem(h: Map<String, Any?>) {
    val ctx = LocalContext.current
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row {
                Text(C.disp(h["disp"] as? String)?.label ?: (h["disp"]?.toString() ?: "—"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(C.timeOf((h["at"] as? Number)?.toLong() ?: 0L), fontSize = 12.sp, color = Muted)
            }
            val dur = (h["durSec"] as? Number)?.toLong() ?: 0L
            val parts = listOfNotNull(
                if (h["conn"] == true) "Connected" else "Not connected",
                if (dur > 0) AppViewModel.fmtDur(dur) else null,
                (h["fu"] as? String)?.takeIf { it.isNotEmpty() }?.let { "Follow-up ${C.shortDate(it)}" }
            )
            Text(parts.joinToString(" · "), fontSize = 12.sp, color = Muted)
            (h["remark"] as? String)?.takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 14.sp) }
            val rec = h["rec"] as? Map<*, *>
            val url = rec?.get("url") as? String
            if (url != null && url.startsWith("https://")) {
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text("▶ Play recording") }
            }
        }
    }
}

@Composable
private fun OutcomeForm(vm: AppViewModel, l: Lead) {
    val ctx = LocalContext.current
    val o = vm.outcome?.takeIf { it.leadId == l.id }
    var conn by remember(o) { mutableStateOf(o?.connected) }
    var disp by remember(o) { mutableStateOf("") }
    var interest by remember(o) { mutableStateOf("") }
    var fu by remember(o) { mutableStateOf("") }
    var ft by remember(o) { mutableStateOf("") }
    var remark by remember(o) { mutableStateOf("") }
    var link by remember(o) { mutableStateOf("") }
    var stage by remember(o) { mutableStateOf("") }
    var product by remember(o, l.id) { mutableStateOf(l.product) }
    var stageMenu by remember { mutableStateOf(false) }

    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Call outcome", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (o != null) Text(o.note, color = if (o.connected == true) Ok else Accent, fontWeight = FontWeight.Medium)

            Text("Customer profile", color = Muted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                C.PROFILES.forEach { (k, lab) ->
                    FilterChip(selected = product == k, onClick = { product = if (product == k) "" else k }, label = { Text(lab) })
                }
            }

            Text("Call connected?", color = Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = conn == true, onClick = { conn = true; if (C.disp(disp)?.connected == false) disp = "" }, label = { Text("Yes") })
                FilterChip(selected = conn == false, onClick = { conn = false; if (C.disp(disp)?.connected == true) disp = ""; interest = "" }, label = { Text("No") })
            }

            Text("Outcome", color = Muted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                C.DISPS.filter { conn == null || it.connected == conn }.forEach { d ->
                    FilterChip(selected = disp == d.key, onClick = {
                        disp = d.key
                        if (conn == null) conn = d.connected
                        if (d.needsFollowUp && fu.isEmpty()) fu = if (d.connected) C.addDays(1) else C.today()
                        if (!d.needsFollowUp) { fu = ""; ft = "" }
                        if (d.key == "Interested" && interest.isEmpty()) interest = "yes"
                    }, label = { Text(d.label) })
                }
            }

            if (conn != false) {
                Text("Customer interested?", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("yes" to "Yes", "maybe" to "Maybe", "no" to "No").forEach { (k, lab) ->
                        FilterChip(selected = interest == k, onClick = { interest = k }, label = { Text(lab) })
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    val c = Calendar.getInstance()
                    DatePickerDialog(ctx, { _, y, m, d -> fu = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d) },
                        c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
                }) { Text(if (fu.isEmpty()) "Follow-up date" else C.shortDate(fu)) }
                OutlinedButton(onClick = {
                    val c = Calendar.getInstance()
                    TimePickerDialog(ctx, { _, h, m -> ft = String.format(Locale.US, "%02d:%02d", h, m) },
                        c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
                }) { Text(ft.ifEmpty { "Time" }) }
                if (fu.isNotEmpty()) TextButton(onClick = { fu = ""; ft = "" }) { Text("Clear") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Today" to 0, "Tomorrow" to 1, "2 days" to 2, "1 week" to 7).forEach { (lab, n) ->
                    TextButton(onClick = { fu = C.addDays(n) }) { Text(lab, fontSize = 13.sp) }
                }
            }

            OutlinedTextField(
                remark, { remark = it }, label = { Text("What was discussed (remark)") },
                modifier = Modifier.fillMaxWidth(), minLines = 2
            )

            if (o?.recordingUri == null) {
                OutlinedTextField(
                    link, { link = it }, label = { Text("Recording link (if the file wasn't found automatically)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
                )
            } else {
                Text("🎙 ${o?.recordingName ?: "recording"} — will upload when you save", fontSize = 13.sp, color = Ok)
            }

            Box {
                OutlinedButton(onClick = { stageMenu = !stageMenu }) {
                    Text("Stage: " + if (stage.isEmpty()) "automatic from outcome" else C.stageLabel(stage))
                }
            }
            if (stageMenu) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = stage.isEmpty(), onClick = { stage = ""; stageMenu = false }, label = { Text("Automatic") })
                    C.STAGES.forEach { (k, lab) ->
                        FilterChip(selected = stage == k, onClick = { stage = k; stageMenu = false }, label = { Text(lab) })
                    }
                }
            }

            HorizontalDivider()
            Button(
                onClick = {
                    val c = conn
                    if (c == null) { vm.message = "Choose whether the call connected"; return@Button }
                    if (disp.isEmpty()) { vm.message = "Choose the call outcome"; return@Button }
                    if (link.isNotEmpty() && !link.startsWith("https://")) { vm.message = "Link must start with https://"; return@Button }
                    vm.saveCall(
                        l, CallForm(c, disp, interest, fu, ft, remark.trim(), o?.durationSec ?: 0L, link.trim(), stage, product)
                    ) { vm.openLeadId = null }
                },
                enabled = !vm.busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink)
            ) { Text(if (vm.busy) "Saving…" else "Save call") }
        }
    }
}

@Composable
private fun AutoDialDialog(vm: AppViewModel, next: Lead) {
    val ctx = LocalContext.current
    var left by remember(next.id) { mutableIntStateOf(5) }
    LaunchedEffect(next.id) {
        while (left > 0) { delay(1000); left-- }
        if (vm.nextCall?.id == next.id) vm.call(ctx, next)
    }
    AlertDialog(
        onDismissRequest = { vm.nextCall = null },
        title = { Text("Next call in $left seconds") },
        text = { Text("${next.name.ifEmpty { "No name" }}\n${if (vm.isAdmin) next.mobile else next.maskedMobile} · ${next.city}") },
        confirmButton = { Button(onClick = { vm.call(ctx, next) }) { Text("Call now") } },
        dismissButton = { TextButton(onClick = { vm.nextCall = null; vm.autoDial = false }) { Text("Stop") } }
    )
}
