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
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

private val Ink = Color(0xFF1C1B2E)
private val Purple = Color(0xFF5B2EE0)
private val PurpleDark = Color(0xFF3A1A9E)
private val Pink = Color(0xFFE4277A)
private val Accent = Purple
private val Alu = Color(0xFFF3F1FA)
private val Ok = Color(0xFF138A4A)
private val Bad = Color(0xFFD12B3A)
private val Muted = Color(0xFF6B6880)
private val Amber = Color(0xFFF08A00)
private val HeaderBrush = Brush.horizontalGradient(listOf(PurpleDark, Purple, Color(0xFF8A3FE0)))
private val FabBrush = Brush.linearGradient(listOf(Pink, Purple))

@Composable
fun CrmTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Purple, onPrimary = Color.White, secondary = Pink,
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
                vm.showAdminWeb && (vm.isAdmin || vm.isManager) -> AdminWebScreen(vm)
                vm.showTeam && vm.isAdmin -> TeamScreen(vm)
                vm.showAttendance -> AttendanceScreen(vm)
                vm.showSlips -> SlipsScreen(vm)
                vm.showProfile -> ProfileScreen(vm)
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
        "Today/overdue" to vm.dueFollowUps(), "WhatsApp ✅" to vm.waInterested(), "Interested" to vm.interested(), "New" to vm.fresh(),
        "Upcoming" to vm.upcoming(), "All" to vm.all()
    )
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Atharva CRM", fontWeight = FontWeight.Bold)
                    Text(
                        "${vm.name} · ${vm.role.ifEmpty { "Admin" }} · My profile ›", fontSize = 12.sp, color = Color(0xFFD9CCFF),
                        modifier = Modifier.clickable { vm.showProfile = true }
                    )
                }
            },
            actions = {
                if ((vm.isAdmin || vm.isManager) && BuildConfig.WEB_URL.isNotEmpty()) {
                    TextButton(onClick = {
                        vm.showAdminWeb = true
                    }) { Text(if (vm.isAdmin) "Admin" else "👥 Meri Team", color = Color.White) }
                }
                TextButton(onClick = { vm.logout() }) { Text("Log out", color = Color(0xFFD9CCFF)) }
            },
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        TodayStats(vm)
        AttendanceBar(vm)
        if (!vm.canDeleteRecs) {
            Card(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E0))
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🎙 Recording Drive mein save hone ke baad phone se apne aap delete ho, iske liye \"Media management\" Allow karein",
                        Modifier.weight(1f), fontSize = 13.sp)
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { CallHelper.openMediaManagementSetting(ctx) }) { Text("Allow") }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Switch(checked = vm.autoDial, onCheckedChange = { vm.autoDial = it })
            Spacer(Modifier.width(8.dp))
            Text("Auto-dial", fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("Next call: button below ↓", fontSize = 12.sp, color = Muted)
        }
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Color.White, contentColor = Purple, edgePadding = 8.dp) {
            lists.forEachIndexed { i, (label, l) ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text("$label ${l.size}") })
            }
        }
        val list = lists[tab].second
        Box(Modifier.weight(1f)) {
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
                items(list, key = { it.id }) { l -> LeadCard(l, vm.canSeeNumber(l)) { vm.openLeadId = l.id; vm.outcome = null } }
            }
        }
        }
        BottomNav(vm, onFollowUps = { tab = 0 }, onNext = {
            val n = vm.nextInQueue(null)
            if (n == null) vm.message = "No leads left to call" else vm.call(ctx, n)
        })
    }
}

@Composable
private fun BottomNav(vm: AppViewModel, onFollowUps: () -> Unit, onNext: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(84.dp)) {
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(64.dp)
                .background(HeaderBrush, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem("🏠", "Home", Modifier.weight(1f), selected = true) { }
            NavItem("🗓", "Attendance", Modifier.weight(1f)) { vm.showAttendance = true }
            Spacer(Modifier.weight(1f))
            NavItem("👤", "Profile", Modifier.weight(1f)) { vm.showProfile = true }
            if (vm.isAdmin) NavItem("👥", "Team", Modifier.weight(1f)) { vm.openTeam() }
            else NavItem("⏰", "Follow-up", Modifier.weight(1f)) { onFollowUps() }
        }
        Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(62.dp).background(Color.White, CircleShape).padding(4.dp)
                    .background(FabBrush, CircleShape).clip(CircleShape).clickable { onNext() },
                contentAlignment = Alignment.Center
            ) { Text("📞", fontSize = 24.sp) }
            Text("Next call", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NavItem(icon: String, label: String, modifier: Modifier, selected: Boolean = false, onClick: () -> Unit) {
    Column(
        modifier.fillMaxSize().clickable { onClick() }.padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(icon, fontSize = 18.sp)
        Text(label, fontSize = 11.sp, color = if (selected) Color.White else Color(0xFFD9CCFF),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

// ---------------- attendance ----------------
private fun attEntry(m: Map<String, Any?>?, k: String): Map<String, Any?>? {
    @Suppress("UNCHECKED_CAST")
    return m?.get(k) as? Map<String, Any?>
}

@Composable
private fun AttendanceBar(vm: AppViewModel) {
    val inE = attEntry(vm.myAtt, "in")
    val outE = attEntry(vm.myAtt, "out")
    val label = when {
        inE == null -> "Attendance: not checked in today"
        outE == null -> "Checked in ${C.timeOf((inE["at"] as? Number)?.toLong() ?: 0L)} · tap to check out"
        else -> "Attendance done: ${C.timeOf((inE["at"] as? Number)?.toLong() ?: 0L)} – ${C.timeOf((outE["at"] as? Number)?.toLong() ?: 0L)}"
    }
    OutlinedButton(
        onClick = { vm.showAttendance = true },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White)
    ) { Text("🗓  " + label, color = if (inE == null) Bad else Ink) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AttendanceScreen(vm: AppViewModel) {
    BackHandler { vm.showAttendance = false }
    val ctx = LocalContext.current
    val inE = attEntry(vm.myAtt, "in")
    val outE = attEntry(vm.myAtt, "out")
    val kind = if (inE == null) "in" else if (outE == null) "out" else ""
    var pendingKind by remember { mutableStateOf("") }
    val camera = rememberLauncherForActivityResult(FrontSelfie()) { bmp ->
        if (bmp != null && pendingKind.isNotEmpty()) vm.markAttendance(ctx, pendingKind, bmp)
        else if (bmp == null) vm.message = "Selfie not taken. Attendance not marked."
        pendingKind = ""
    }
    var afterPerm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Attend.hasLocation(ctx)) afterPerm?.invoke()
        else vm.message = "Allow Location for Atharva CRM to mark attendance"
        afterPerm = null
    }
    fun withLocation(block: () -> Unit) {
        if (Attend.hasLocation(ctx)) block() else { afterPerm = block; permLauncher.launch(Attend.LOCATION_PERMS) }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Attendance", fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.showAttendance = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Today · ${C.shortDate(C.today())}", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AttCell("Check in", inE, Modifier.weight(1f))
                            AttCell("Check out", outE, Modifier.weight(1f))
                        }
                        if (kind.isNotEmpty()) Button(
                            onClick = { withLocation { pendingKind = kind; camera.launch(null) } },
                            enabled = !vm.attBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                if (vm.attBusy) "Getting location…" else if (kind == "in") "Check in with selfie" else "Check out with selfie",
                                fontWeight = FontWeight.SemiBold
                            )
                        } else Text("Attendance complete for today", color = Ok, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Your selfie and location are saved. Mark it at the office, within " +
                                "${vm.offices.minOfOrNull { it.radius }?.toInt() ?: 300} m.",
                            fontSize = 12.sp, color = Muted
                        )
                    }
                }
            }
            if (vm.isAdmin) item {
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Office locations (admin)", fontWeight = FontWeight.SemiBold)
                        vm.offices.forEach {
                            Text("${it.name}: ${"%.5f".format(it.lat)}, ${"%.5f".format(it.lng)} · ${it.radius.toInt()} m", fontSize = 13.sp, color = Muted)
                        }
                        Text("Stand inside the office and tap to save its exact location:", fontSize = 12.sp, color = Muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Indore office", "Shahdol office", "Jhabua office", "Rewa office", "Satna office", "Katni office", "Jodhpur office", "Pathsala office", "Sehore office", "Bhopal office", "Jabalpur office", "Sendhawa office", "Raipur office").forEach { n ->
                                OutlinedButton(onClick = { withLocation { vm.setOfficeHere(ctx, n) } }, enabled = !vm.attBusy) {
                                    Text("Set $n here")
                                }
                            }
                        }
                    }
                }
            }
            item { Text("My attendance", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
            if (vm.myAttHistory.isEmpty()) item { Text("No attendance marked yet", color = Muted) }
            items(vm.myAttHistory, key = { (it["date"] as? String).orEmpty() }) { d ->
                val i = attEntry(d, "in"); val o = attEntry(d, "out")
                val ti = (i?.get("at") as? Number)?.toLong() ?: 0L
                val to = (o?.get("at") as? Number)?.toLong() ?: 0L
                val hrs = if (ti > 0 && to > ti) AppViewModel.fmtDur((to - ti) / 1000) else "—"
                val flag = listOfNotNull(i, o).any { it["inOffice"] == false || it["mock"] == true }
                Row(
                    Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(10.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(C.shortDate(d["date"] as? String ?: ""), fontWeight = FontWeight.SemiBold, modifier = Modifier.width(90.dp))
                    Text("${if (ti > 0) C.timeOf(ti) else "—"} – ${if (to > 0) C.timeOf(to) else "—"}", modifier = Modifier.weight(1f))
                    Text(hrs, color = Muted, fontSize = 13.sp)
                    if (flag) Text("  Outside", color = Bad, fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileScreen(vm: AppViewModel) {
    BackHandler { vm.showProfile = false }
    var mobile by remember { mutableStateOf(vm.prof("mobile")) }
    var address by remember { mutableStateOf(vm.prof("address")) }
    var newPhoto by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val saved = vm.prof("photo").let { p -> remember(p) { if (p.isEmpty()) null else Attend.fromBase64(p) } }
    val camera = rememberLauncherForActivityResult(FrontSelfie()) { b -> if (b != null) newPhoto = b }
    val office = vm.prof("office").ifEmpty { "Indore office" }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("My profile", fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.showProfile = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val shown = newPhoto ?: saved
            Box(
                Modifier.width(120.dp).height(120.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Alu)
                    .clickable { camera.launch(null) },
                contentAlignment = Alignment.Center
            ) {
                if (shown != null) androidx.compose.foundation.Image(
                    bitmap = shown.asImageBitmap(), contentDescription = "Photo", modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                ) else Text("Add photo", color = Muted)
            }
            TextButton(onClick = { camera.launch(null) }) { Text(if (shown == null) "Take photo" else "Change photo", color = Ink) }
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfRow("Employee code", vm.prof("empCode").ifEmpty { "Assigned by admin" })
                    ProfRow("Name", vm.name)
                    ProfRow("Role", vm.role.ifEmpty { "Admin" })
                    ProfRow("Email", vm.email)
                    ProfRow("Office", office)
                    ProfRow("Office address", Attend.OFFICE_ADDRESS[office] ?: "")
                }
            }
            if (vm.isAdmin) OutlinedTextField(
                mobile, { mobile = it.filter { c -> c.isDigit() }.take(10) }, label = { Text("Mobile no") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
            ) else Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    ProfRow("Mobile no", vm.prof("mobile").ifEmpty { "—" })
                    Text("Only the admin can change the mobile number", fontSize = 12.sp, color = Muted)
                }
            }
            OutlinedTextField(
                address, { address = it }, label = { Text("Home address") },
                modifier = Modifier.fillMaxWidth(), minLines = 3
            )
            OutlinedButton(
                onClick = { vm.showSlips = true; vm.loadSlips() },
                modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)
            ) { Text("My salary slips", color = Ink, fontWeight = FontWeight.SemiBold) }
            CallingSettings()
            Button(
                onClick = { vm.saveProfile(mobile, address, newPhoto) }, enabled = !vm.attBusy,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent), shape = RoundedCornerShape(12.dp)
            ) { Text(if (vm.attBusy) "Saving…" else "Save profile", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CallingSettings() {
    val ctx = LocalContext.current
    var sim by remember { mutableIntStateOf(CallHelper.simChoice(ctx)) }
    var wa by remember { mutableStateOf(CallHelper.waChoice(ctx)) }
    var labels by remember { mutableStateOf(CallHelper.simLabels(ctx)) }
    var wantSim by remember { mutableIntStateOf(-1) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        labels = CallHelper.simLabels(ctx)
        if (ok && wantSim >= 0) { sim = wantSim; CallHelper.setSimChoice(ctx, wantSim) }
    }
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Calling settings (this phone)", fontWeight = FontWeight.SemiBold)
            Text("Call customers from", fontSize = 12.sp, color = Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = sim == -1, onClick = { sim = -1; CallHelper.setSimChoice(ctx, -1) }, label = { Text("Phone default") })
                (0..1).forEach { i ->
                    val name = "SIM ${i + 1}" + (labels.getOrNull(i)?.takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: "")
                    FilterChip(selected = sim == i, onClick = {
                        if (CallHelper.has(ctx, android.Manifest.permission.READ_PHONE_STATE)) { sim = i; CallHelper.setSimChoice(ctx, i) }
                        else { wantSim = i; perm.launch(android.Manifest.permission.READ_PHONE_STATE) }
                    }, label = { Text(name) })
                }
            }
            Text("WhatsApp messages open in", fontSize = 12.sp, color = Muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = wa == CallHelper.WA_BUSINESS, onClick = { wa = CallHelper.WA_BUSINESS; CallHelper.setWaChoice(ctx, wa) },
                    label = { Text("WhatsApp Business" + if (CallHelper.installed(ctx, CallHelper.WA_BUSINESS)) "" else " (not installed)") })
                FilterChip(selected = wa == CallHelper.WA_NORMAL, onClick = { wa = CallHelper.WA_NORMAL; CallHelper.setWaChoice(ctx, wa) },
                    label = { Text("WhatsApp" + if (CallHelper.installed(ctx, CallHelper.WA_NORMAL)) "" else " (not installed)") })
            }
            Text(
                "Pick the SIM with the office number, and the WhatsApp that is registered on that same number.",
                fontSize = 12.sp, color = Muted
            )
        }
    }
}

private fun slipInr(v: Any?): String {
    val n = when (v) { is Number -> v.toLong(); is String -> v.toDoubleOrNull()?.toLong() ?: 0L; else -> 0L }
    val neg = n < 0; val s = kotlin.math.abs(n).toString()
    val out = if (s.length <= 3) s else {
        var h = s.dropLast(3); val g = mutableListOf<String>()
        while (h.length > 2) { g.add(0, h.takeLast(2)); h = h.dropLast(2) }
        if (h.isNotEmpty()) g.add(0, h); g.joinToString(",") + "," + s.takeLast(3)
    }
    return (if (neg) "-" else "") + "Rs " + out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlipsScreen(vm: AppViewModel) {
    BackHandler { vm.showSlips = false }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("My salary slips", fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.showSlips = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        val slips = vm.mySlips
        when {
            slips == null -> Loading("Loading salary slips…")
            slips.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("No salary slip yet", color = Muted)
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Spacer(Modifier.height(4.dp)) }
                items(slips) { SlipCard(it) }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SlipCard(m: Map<String, Any?>) {
    fun t(k: String) = (m[k] ?: "").toString().let { if (it.endsWith(".0")) it.dropLast(2) else it }
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ATHARVA FINVISOR", fontWeight = FontWeight.Bold, color = Purple, fontSize = 15.sp)
            Text("Salary slip – " + t("monthLabel"), fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink)
            HorizontalDivider()
            SlipRow("Employee", t("name")); SlipRow("Employee code", t("empCode"))
            SlipRow("Designation", t("designation")); SlipRow("Location", t("location"))
            if (t("doj").isNotEmpty()) SlipRow("Date of joining", t("doj"))
            SlipRow("Fixed monthly commission", slipInr(m["salary"]))
            SlipRow("Days in month", t("daysInMonth")); SlipRow("Present days", t("present"))
            SlipRow("Leaves taken", t("leaves")); SlipRow("Leave without pay (LWP)", t("lwp"))
            HorizontalDivider()
            SlipRow("Gross earnings", slipInr(m["gross"]), true)
            SlipRow("LWP deduction", slipInr(m["lwpDed"]))
            if ((m["advRecovered"] as? Number)?.toLong() ?: 0L > 0L) SlipRow("Advance recovered", slipInr(m["advRecovered"]))
            SlipRow("Total deductions", slipInr(m["totalDed"]), true)
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().background(Color(0xFFE8F3EC), RoundedCornerShape(8.dp)).padding(10.dp)) {
                Text("NET PAYABLE", fontWeight = FontWeight.Bold, color = Color(0xFF1B5E34), modifier = Modifier.weight(1f))
                Text(slipInr(m["net"]), fontWeight = FontWeight.Bold, color = Color(0xFF1B5E34))
            }
            if (t("words").isNotEmpty()) Text("In words: " + t("words"), fontSize = 12.sp, color = Muted)
            if (t("note").isNotEmpty()) Text(t("note"), fontSize = 12.sp, color = Ink)
            Text("Computer-generated salary slip. For any query, contact the admin.", fontSize = 11.sp, color = Muted)
        }
    }
}

@Composable
private fun SlipRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f))
        Text(value.ifEmpty { "—" }, fontSize = 13.sp, color = Ink, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun ProfRow(label: String, value: String) {
    Column {
        Text(label, fontSize = 12.sp, color = Muted)
        Text(value.ifEmpty { "—" }, fontSize = 15.sp, color = Ink)
    }
}

@Composable
private fun AttCell(title: String, e: Map<String, Any?>?, modifier: Modifier) {
    Column(modifier.background(Alu, RoundedCornerShape(10.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, fontSize = 12.sp, color = Muted)
        if (e == null) Text("—", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        else {
            Text(C.timeOf((e["at"] as? Number)?.toLong() ?: 0L), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            val photo = (e["photo"] as? String)?.let { remember(it) { Attend.fromBase64(it) } }
            if (photo != null) androidx.compose.foundation.Image(
                bitmap = photo.asImageBitmap(), contentDescription = "Selfie",
                modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
            val ok = e["inOffice"] == true && e["mock"] != true
            Text(
                if (e["mock"] == true) "Fake location detected"
                else if (ok) "At ${e["office"]}" else "${(e["dist"] as? Number)?.toLong() ?: 0} m from ${e["office"]}",
                fontSize = 12.sp, color = if (ok) Ok else Bad
            )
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
            title = { Text(if (vm.isAdmin) "Admin" else "Meri Team", fontWeight = FontWeight.Bold) },
            navigationIcon = { TextButton(onClick = { vm.showAdminWeb = false }) { Text("←", color = Color.White, fontSize = 20.sp) } },
            actions = { TextButton(onClick = { web?.reload() }) { Text("Reload", color = Color.White) } },
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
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
                    loadUrl(if (vm.isAdmin) BuildConfig.WEB_URL else BuildConfig.WEB_URL.trimEnd('/') + "/#team")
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
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp)
            .background(Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hide customer numbers from telecallers", modifier = Modifier.weight(1f), fontSize = 14.sp)
                Switch(checked = vm.maskNumbers, onCheckedChange = { vm.setAppFlag("maskNumbers", it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Remove numbers from phone call log 5 min after each call", modifier = Modifier.weight(1f), fontSize = 14.sp)
                Switch(checked = vm.clearCallLog, onCheckedChange = { vm.setAppFlag("clearCallLog", it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Delete Not-interested call recordings", modifier = Modifier.weight(1f), fontSize = 14.sp)
                Switch(checked = vm.recDropNotInt, onCheckedChange = { vm.setAppFlag("recDropNotInt", it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("When Drive is 85% full, keep only Interested / Follow-up recordings", modifier = Modifier.weight(1f), fontSize = 14.sp)
                Switch(checked = vm.recAutoClean, onCheckedChange = { vm.setAppFlag("recAutoClean", it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(vm.driveInfo ?: "Recordings storage", modifier = Modifier.weight(1f), fontSize = 12.sp, color = Muted)
                TextButton(onClick = { vm.loadDriveStatus() }, enabled = !vm.driveBusy) { Text("Check") }
                TextButton(onClick = { vm.cleanDriveNow() }, enabled = !vm.driveBusy) { Text("Clean now") }
            }
        }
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
            var editName by remember(m.id) { mutableStateOf(false) }
            var nm by remember(m.id, m.name) { mutableStateOf(m.name) }
            if (editName) {
                OutlinedTextField(nm, { nm = it.take(60) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setMemberName(m.id, nm) { editName = false } }) { Text("Save") }
                    TextButton(onClick = { nm = m.name; editName = false }) { Text("Cancel") }
                }
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { editName = true }) { Text("✎ Name", fontSize = 13.sp) }
                Text(
                    if (!m.active) "Inactive" else m.role.ifEmpty { "—" },
                    fontSize = 12.sp, color = if (!m.active || m.role == "pending") Bad else Muted
                )
            }
            var editMob by remember(m.id) { mutableStateOf(false) }
            var mob by remember(m.id, m.mobile) { mutableStateOf(m.mobile) }
            if (editMob) {
                OutlinedTextField(
                    mob, { mob = it.filter { ch -> ch.isDigit() }.take(10) }, label = { Text("Mobile no") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.setMemberMobile(m.id, mob) { editMob = false } }) { Text("Save") }
                    TextButton(onClick = { mob = m.mobile; editMob = false }) { Text("Cancel") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.mobile.ifEmpty { "No mobile number" }, fontSize = 13.sp, color = Muted, modifier = Modifier.weight(1f))
                    TextButton(onClick = { editMob = true }) { Text("✎ Edit mobile", fontSize = 13.sp) }
                }
            }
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
    val fu = vm.dueFollowUps().size
    fun pct(a: Int, b: Int) = if (b == 0) 0f else (a.toFloat() / b).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Today's Calls", c.size.toString(), "$conn connected", pct(conn, c.size), Ok, "📞", Modifier.weight(1f))
            Stat("Follow-ups", fu.toString(), if (fu == 0) "All done ✓" else "$fu pending", if (fu == 0) 1f else 0f, Pink, "⏰", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Connected", conn.toString(), "${(pct(conn, c.size) * 100).toInt()}% connect rate", pct(conn, c.size), Purple, "✅", Modifier.weight(1f))
            Stat("Interested", intr.toString(), "${(pct(intr, conn) * 100).toInt()}% of connected", pct(intr, conn), Amber, "⭐", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, sub: String, progress: Float, color: Color, icon: String, modifier: Modifier) {
    Card(
        modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(32.dp).background(color.copy(alpha = 0.13f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) { Text(icon, fontSize = 15.sp) }
            }
            Text(label, fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(6.dp))
            Text(sub, fontSize = 11.sp, color = color, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = color, trackColor = color.copy(alpha = 0.15f)
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier, hot: Boolean = false) {
    Card(
        modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(10.dp)) {
            Text(label, fontSize = 11.sp, color = Muted)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (hot) Pink else Ink)
        }
    }
}

@Composable
private fun Chip(text: String, fg: Color, bg: Color) {
    Text(
        text, fontSize = 11.sp, color = fg, fontWeight = FontWeight.Medium,
        modifier = Modifier.background(bg, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun LeadCard(l: Lead, showNumber: Boolean, onClick: () -> Unit) {
    val overdue = l.nextFU.isNotEmpty() && l.nextFU < C.today() && !l.isClosed
    val initials = l.name.split(" ").filter { it.isNotBlank() }.take(2)
        .map { it.first().uppercaseChar() }.joinToString("").ifEmpty { "?" }
    Card(
        Modifier.fillMaxWidth().clickable { onClick() }, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(42.dp).background(FabBrush, CircleShape), contentAlignment = Alignment.Center) {
                Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(l.name.ifEmpty { "No name" }, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Ink)
                Text(
                    "📞 ${if (showNumber) l.mobile else l.maskedMobile}${if (l.city.isNotEmpty()) " · " + l.city else ""}",
                    color = Muted, fontSize = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (l.product.isNotEmpty()) Chip(l.product.substringBefore(" - "), Purple, Purple.copy(alpha = 0.10f))
                    Chip(C.stageLabel(l.stage), if (l.isClosed) Bad else Ok, (if (l.isClosed) Bad else Ok).copy(alpha = 0.10f))
                    if (l.lastDisp.isNotEmpty()) Chip(C.disp(l.lastDisp)?.label ?: l.lastDisp, Ink, Color(0xFFEDEBF3))
                    if (l.waAns.isNotEmpty()) Chip(
                        (if (l.waAns == "yes") "✅ WhatsApp: Interested" else "❌ WhatsApp: Not interested") + " · " + C.timeOf(l.waAt),
                        if (l.waAns == "yes") Ok else Bad, (if (l.waAns == "yes") Ok else Bad).copy(alpha = 0.10f)
                    )
                    if (l.nextFU.isNotEmpty()) Chip(
                        "⏰ ${C.shortDate(l.nextFU)} ${l.fuTime}".trim(),
                        if (overdue) Bad else Amber, (if (overdue) Bad else Amber).copy(alpha = 0.12f)
                    )
                }
            }
            Text("›", fontSize = 22.sp, color = Muted)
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
            modifier = Modifier.background(HeaderBrush),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = Color.White)
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
            val see = vm.canSeeNumber(l)
            Text(if (see) l.mobile else l.maskedMobile, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            if (see && !vm.isAdmin) Text(
                "Number visible until ${C.timeOf(vm.revealUntil)}", fontSize = 12.sp, color = Accent
            )
            Text(
                listOf(l.city, l.product, l.source, C.stageLabel(l.stage)).filter { it.isNotEmpty() }.joinToString(" · "),
                color = Muted
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.call(ctx, l) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("📞 Call", fontSize = 16.sp) }
                if (see) OutlinedButton(
                    onClick = { CallHelper.openWhatsApp(ctx, l.mobile) },
                    modifier = Modifier.height(52.dp)
                ) { Text("WhatsApp") }
            }
            vm.exotelState?.let { Text(it, color = Accent, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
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
    var sendWa by remember(o) { mutableStateOf(true) }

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

            if (disp in C.WA_DISPS) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = sendWa, onCheckedChange = { sendWa = it })
                    Spacer(Modifier.width(8.dp))
                    Text("📲 Save ke baad customer ko WhatsApp bhejein (Interested / Not Interested link ke saath)", fontSize = 13.sp)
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
                    ) {
                        vm.openLeadId = null
                        if (sendWa && disp in C.WA_DISPS) vm.sendWhatsApp(ctx, l)
                    }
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
