package dev.codeorbit.commander

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.*

val Amber = Color(0xFFFFB02E)
val Green = Color(0xFF3DDC97)
val Red = Color(0xFFFF7B72)

@Composable
fun CommanderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Amber, onPrimary = Color(0xFF1A1200),
            background = Color(0xFF0D121D), onBackground = Color(0xFFE8ECF5),
            surface = Color(0xFF0D121D), onSurface = Color(0xFFE8ECF5),
            surfaceContainer = Color(0xFF111827), surfaceContainerHighest = Color(0xFF1B2438),
            secondaryContainer = Color(0xFF2A3550)
        ),
        content = content
    )
}

fun stateColor(s: String?): Color = when (s?.lowercase()) {
    "ready", "success", "completed" -> Green
    "error", "failure", "canceled", "cancelled" -> Red
    else -> Amber
}

// ---------- building blocks ----------

@Composable
fun Logo(s: Service, size: Int = 24) {
    val res = when (s) {
        Service.VERCEL -> R.drawable.ic_vercel
        Service.SUPABASE -> R.drawable.ic_supabase
        Service.GITHUB -> R.drawable.ic_github
    }
    Image(painterResource(res), s.label, Modifier.size(size.dp))
}

@Composable
fun Dot(color: Color, pulse: Boolean = false) {
    val t = rememberInfiniteTransition(label = "pulse")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Box(Modifier.size(10.dp).alpha(if (pulse) a else 1f).background(color, CircleShape))
}

@Composable
fun Appear(content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    AnimatedVisibility(shown, enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 4 }) { content() }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Appear {
        Card(modifier.fillMaxWidth().animateContentSize()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

@Composable
fun Head(title: String, sub: String) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
    }
}

@Composable
fun Tabs(items: List<String>, sel: Int, on: (Int) -> Unit) {
    TabRow(selectedTabIndex = sel) {
        items.forEachIndexed { i, t -> Tab(selected = sel == i, onClick = { on(i) }, text = { Text(t) }) }
    }
}

@Composable
fun Chips(items: List<String>, sel: Int, on: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(items) { i, t -> FilterChip(selected = i == sel, onClick = { on(i) }, label = { Text(t) }) }
    }
}

@Composable
fun Gate(s: Service, open: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(s, 48)
        Spacer(Modifier.height(12.dp))
        Text("Connect ${s.label} first", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Button(onClick = open) { Text("Open Connect") }
    }
}

// ---------- root ----------

private val NAV = listOf("Connect", "Vercel", "Supabase", "GitHub", "Env sync")

@Composable
private fun NavIcon(i: Int) {
    when (i) {
        0 -> Icon(Icons.Default.Lock, null)
        1 -> Logo(Service.VERCEL, 22)
        2 -> Logo(Service.SUPABASE, 22)
        3 -> Logo(Service.GITHUB, 22)
        else -> Icon(Icons.Default.Refresh, null)
    }
}

@Composable
fun Root(vm: AppVM) {
    var tab by remember { mutableIntStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.msg) { vm.msg?.let { snack.showSnackbar(it); vm.msg = null } }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                NAV.forEachIndexed { i, n ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { NavIcon(i) }, label = { Text(n, maxLines = 1) })
                }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            AnimatedVisibility(vm.busy != null) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 14 }) togetherWith fadeOut(tween(120)) },
                label = "tab"
            ) { t ->
                when (t) {
                    0 -> ConnectScreen(vm)
                    1 -> VercelScreen(vm) { tab = 0 }
                    2 -> SupabaseScreen(vm) { tab = 0 }
                    3 -> GitHubScreen(vm) { tab = 0 }
                    else -> EnvScreen(vm)
                }
            }
        }
    }
}

// ---------- screens ----------

@Composable
fun ConnectScreen(vm: AppVM) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Connections", "Tokens are validated, then stored with AES-256 encryption on this device.") }
        items(Service.values().toList()) { s ->
            var tok by remember { mutableStateOf("") }
            val on = s in vm.connected
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(s, 28)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.label, fontWeight = FontWeight.Bold)
                        Text(if (on) "Connected" else s.hint, style = MaterialTheme.typography.bodySmall)
                    }
                    if (on) Dot(Green, pulse = true)
                }
                if (on) {
                    OutlinedButton(onClick = { vm.disconnect(s) }) { Text("Disconnect") }
                } else {
                    OutlinedTextField(
                        tok, { tok = it }, Modifier.fillMaxWidth(),
                        label = { Text("Access token") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    Button(onClick = { vm.connect(s, tok) }, enabled = tok.length >= 8 && vm.busy == null) {
                        Text(if (vm.busy == s.label) "Validating..." else "Validate and connect")
                    }
                }
            }
        }
    }
}

@Composable
fun VercelScreen(vm: AppVM, open: () -> Unit) {
    if (Service.VERCEL !in vm.connected) { Gate(Service.VERCEL, open); return }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Head("Vercel", "Projects, deployments and environment variables")
        Chips(vm.vProjects.map { it.name }, vm.vSel) { vm.vSelect(it) }
        Button(onClick = { vm.redeploy() }, enabled = vm.vProjects.isNotEmpty() && vm.busy == null) { Text("Redeploy latest") }
        Tabs(listOf("Deployments", "Env vars"), tab) { tab = it }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (tab == 0) {
                items(vm.vDeps) { d ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(stateColor(d.state), pulse = d.state == "BUILDING")
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(d.url ?: d.uid, maxLines = 1)
                                Text(d.state ?: "", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } else {
                items(vm.vEnvs) { e ->
                    Panel {
                        Text(e.key, fontFamily = FontFamily.Monospace)
                        Text(e.target.orEmpty().joinToString(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun SupabaseScreen(vm: AppVM, open: () -> Unit) {
    if (Service.SUPABASE !in vm.connected) { Gate(Service.SUPABASE, open); return }
    var tab by remember { mutableIntStateOf(0) }
    var sql by remember { mutableStateOf("select now();") }
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Head("Supabase", "Tables, SQL runner and API keys")
        Chips(vm.sProjects.map { it.name }, vm.sSel) { vm.sSelect(it) }
        Tabs(listOf("Tables", "SQL", "API keys"), tab) { tab = it }
        when (tab) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.sTables) { t -> Panel { Text("public.$t", fontFamily = FontFamily.Monospace) } }
            }
            1 -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    sql, { sql = it }, Modifier.fillMaxWidth().heightIn(min = 110.dp),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace)
                )
                Button(onClick = { vm.runSql(sql) }, enabled = vm.busy == null) { Text("Run query") }
                Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text(vm.sqlOut, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(vm.sKeys) { k ->
                    var show by remember { mutableStateOf(false) }
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(k.name, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Reveal") }
                            TextButton(onClick = { clip.setText(AnnotatedString(k.apiKey.orEmpty())) }) { Text("Copy") }
                        }
                        Text(if (show) k.apiKey.orEmpty() else "••••••••••••", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun GitHubScreen(vm: AppVM, open: () -> Unit) {
    if (Service.GITHUB !in vm.connected) { Gate(Service.GITHUB, open); return }
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Head("GitHub", "Tap a repo to load its Actions and secrets")
        Tabs(listOf("Repos", "Actions", "Secrets"), tab) { tab = it }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (tab) {
                0 -> itemsIndexed(vm.gRepos) { i, r ->
                    Panel(Modifier.clickable { vm.gSelect(i) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.fullName, fontWeight = FontWeight.Bold)
                                Text("${r.language ?: "Unknown"} - ${if (r.isPrivate) "Private" else "Public"}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (i == vm.gSel) Dot(Amber)
                        }
                    }
                }
                1 -> items(vm.gRuns) { r ->
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Dot(stateColor(r.conclusion ?: r.status), pulse = r.status != "completed")
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(r.name ?: "Run")
                                Text("${r.branch ?: ""} - ${r.conclusion ?: r.status ?: ""}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                else -> items(vm.gSecrets) { s -> Panel { Text(s.name, fontFamily = FontFamily.Monospace) } }
            }
        }
    }
}

@Composable
fun EnvScreen(vm: AppVM) {
    var k by remember { mutableStateOf("") }
    var v by remember { mutableStateOf("") }
    val sel = remember { mutableStateMapOf(Service.VERCEL to true, Service.SUPABASE to true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Env sync", "Enter a value once and push it to the selected services") }
        item {
            Panel {
                OutlinedTextField(k, { k = it.uppercase() }, Modifier.fillMaxWidth(), label = { Text("Variable name") }, singleLine = true)
                OutlinedTextField(
                    v, { v = it }, Modifier.fillMaxWidth(), label = { Text("Value") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
            }
        }
        items(Service.values().toList()) { s ->
            val ready = s in vm.connected && s != Service.GITHUB
            val note = when (s) {
                Service.VERCEL -> "Project: ${vm.vProjects.getOrNull(vm.vSel)?.name ?: "none"} (all environments)"
                Service.SUPABASE -> "Project: ${vm.sProjects.getOrNull(vm.sSel)?.name ?: "none"} (secrets)"
                Service.GITHUB -> "Coming next (needs libsodium)"
            }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(s, 24)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.label, fontWeight = FontWeight.Bold)
                        Text(if (s in vm.connected || s == Service.GITHUB) note else "Not connected", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = ready && sel[s] == true, onCheckedChange = { sel[s] = it }, enabled = ready)
                }
            }
        }
        item {
            Button(
                onClick = { vm.sync(k, v, sel.filter { it.value }.keys.filter { it in vm.connected && it != Service.GITHUB }.toSet()) },
                enabled = k.isNotBlank() && v.isNotBlank() && vm.busy == null,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (vm.busy == "sync") "Syncing..." else "Sync to selected") }
        }
        items(vm.syncOut) { (s, r) ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(s, 20)
                    Spacer(Modifier.width(10.dp))
                    Text(r, color = if (r == "Synced") Green else Red)
                }
            }
        }
    }
}
