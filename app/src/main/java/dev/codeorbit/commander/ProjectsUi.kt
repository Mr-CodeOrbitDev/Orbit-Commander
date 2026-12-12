package dev.codeorbit.commander

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.*

private fun statusColor(s: String?): Color {
    val t = s?.lowercase() ?: return Color.Gray
    return when {
        t.contains("ready") || t.contains("success") || t.contains("healthy") -> Green
        t.contains("error") || t.contains("fail") || t.contains("unavailable") -> Red
        else -> Amber
    }
}

private fun slug(s: String): String =
    s.lowercase().map { if (it in 'a'..'z' || it in '0'..'9' || it == '-') it else '-' }.joinToString("")

@Composable
private fun StatusRow(s: Service, name: String, st: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(s, 18)
        Spacer(Modifier.width(10.dp))
        Text(name, Modifier.weight(1f), maxLines = 1)
        Dot(statusColor(st), pulse = st == null)
        Spacer(Modifier.width(8.dp))
        Text(st?.lowercase() ?: "checking", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ProjectsScreen(pvm: ProjectsVM, onNew: () -> Unit) {
    LaunchedEffect(pvm.projects.size) { pvm.projects.forEach { pvm.refresh(it) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Projects", "One app, three services, one dashboard") }
        item { Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("Go live with a new project") } }
        if (pvm.projects.isEmpty()) {
            item {
                Panel {
                    Text("No linked projects yet. Go live creates a Vercel project from a GitHub repo, wires Supabase and deploys it.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(pvm.projects) { p ->
            Panel {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusRow(Service.GITHUB, p.repo, pvm.status["${p.id}:g"])
                StatusRow(Service.VERCEL, p.vercelName, pvm.status["${p.id}:v"])
                if (p.supabaseRef != null) StatusRow(Service.SUPABASE, p.supabaseRef, pvm.status["${p.id}:s"])
                Row {
                    TextButton(onClick = { pvm.refresh(p) }) { Text("Refresh") }
                    TextButton(onClick = { pvm.remove(p) }) { Text("Remove link") }
                }
            }
        }
    }
}

@Composable
private fun LogRow(s: Step) {
    Appear {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                when (s.state) {
                    0 -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    1 -> Text("\u2713", color = Green)
                    else -> Text("\u2715", color = Red)
                }
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(s.text)
                if (s.note.isNotEmpty()) Text(s.note, style = MaterialTheme.typography.bodySmall, color = Red)
            }
        }
    }
}

@Composable
fun WizardScreen(pvm: ProjectsVM, vm: AppVM, close: () -> Unit) {
    BackHandler { if (!pvm.running) close() }
    var step by remember { mutableIntStateOf(0) }
    var repo by remember { mutableIntStateOf(-1) }
    var name by remember { mutableStateOf("") }
    var supa by remember { mutableIntStateOf(-1) }
    var env by remember { mutableStateOf("") }
    val ready = Service.VERCEL in vm.connected && Service.GITHUB in vm.connected
    val prog by animateFloatAsState((step + 1) / 4f, label = "progress")

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close, enabled = !pvm.running) { Text("Close") }
            Spacer(Modifier.weight(1f))
            Text("Step ${step + 1} of 4", style = MaterialTheme.typography.bodySmall)
        }
        LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
        if (!ready) {
            Head("Connect first", "Go live needs both Vercel and GitHub connected. Open the Connect tab and add your tokens.")
            return@Column
        }
        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
            label = "step"
        ) { s ->
            when (s) {
                0 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Head("Pick a repository", "Vercel will build and deploy from this GitHub repo.")
                    Chips(vm.gRepos.map { it.fullName }, repo) {
                        repo = it
                        name = slug(vm.gRepos[it].fullName.substringAfter("/"))
                    }
                    OutlinedTextField(name, { name = slug(it) }, Modifier.fillMaxWidth(), label = { Text("Project name") }, singleLine = true)
                }
                1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Head("Database", "Link a Supabase project, or continue without one.")
                    Chips(listOf("None") + vm.sProjects.map { it.name }, supa + 1) { supa = it - 1 }
                    if (Service.SUPABASE !in vm.connected) {
                        Text("Supabase is not connected. You can skip this step.", style = MaterialTheme.typography.bodySmall)
                    }
                }
                2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Head("Environment variables", "Paste a .env file. The Supabase URL and anon key are added for you.")
                    OutlinedTextField(
                        env, { env = it }, Modifier.fillMaxWidth().heightIn(min = 180.dp),
                        label = { Text("KEY=value, one per line") },
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace)
                    )
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Head("Review and go live", "This creates the project, sets variables and starts a production deploy.")
                    Panel {
                        Text("Repo: ${vm.gRepos.getOrNull(repo)?.fullName ?: "-"}")
                        Text("Project: $name")
                        Text("Database: ${vm.sProjects.getOrNull(supa)?.name ?: "none"}")
                    }
                    pvm.log.forEach { LogRow(it) }
                    if (pvm.done) Text("Your project is live. Open the dashboard to follow its status.", color = Green)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { step -= 1 }, enabled = step > 0 && !pvm.running) { Text("Back") }
            Spacer(Modifier.weight(1f))
            if (step < 3) {
                Button(onClick = { step += 1 }, enabled = step != 0 || (repo >= 0 && name.isNotBlank())) { Text("Next") }
            } else if (pvm.done) {
                Button(onClick = close) { Text("Open dashboard") }
            } else {
                Button(
                    onClick = { pvm.goLive(name, vm.gRepos[repo].fullName, vm.sProjects.getOrNull(supa), env) },
                    enabled = !pvm.running && repo >= 0 && name.isNotBlank()
                ) { Text(if (pvm.running) "Deploying..." else "Go live") }
            }
        }
    }
}
