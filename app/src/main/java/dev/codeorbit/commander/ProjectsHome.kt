package dev.codeorbit.commander

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.*

private fun homeColor(s: String?): Color {
    val t = s?.lowercase() ?: return Color.Gray
    return when {
        t.contains("ready") || t.contains("success") || t.contains("healthy") -> Green
        t.contains("error") || t.contains("fail") || t.contains("unavailable") -> Red
        else -> Amber
    }
}

private fun ago(t: Long?): String =
    if (t == null) "" else DateUtils.getRelativeTimeSpanString(t, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

@Composable
private fun HomeRow(s: Service, name: String, st: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Logo(s, 18)
        Spacer(Modifier.width(10.dp))
        Text(name, Modifier.weight(1f), maxLines = 1)
        Dot(homeColor(st), pulse = st == null)
        Spacer(Modifier.width(8.dp))
        Text(st?.lowercase() ?: "checking", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ProjectsHome(pvm: ProjectsVM, ops: OpsVM, onNew: () -> Unit) {
    LaunchedEffect(pvm.projects.size) { pvm.projects.forEach { pvm.refresh(it) } }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) ops.note = "Notifications are blocked. Allow them in system settings."
    }
    var confirm by remember { mutableStateOf<VDepX?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Projects", "One app, three services, one dashboard") }
        item { Button(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("Go live with a new project") } }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Background alerts", fontWeight = FontWeight.Bold)
                        Text("Checks every 15 minutes and tells you when a deploy or CI run finishes.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = ops.alerts, onCheckedChange = { on ->
                        if (on && Build.VERSION.SDK_INT >= 33) perm.launch(Manifest.permission.POST_NOTIFICATIONS)
                        ops.enableAlerts(on)
                    })
                }
            }
        }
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
                HomeRow(Service.GITHUB, p.repo, pvm.status["${p.id}:g"])
                HomeRow(Service.VERCEL, p.vercelName, pvm.status["${p.id}:v"])
                if (p.supabaseRef != null) HomeRow(Service.SUPABASE, p.supabaseRef, pvm.status["${p.id}:s"])
                Row {
                    TextButton(onClick = { pvm.refresh(p) }) { Text("Refresh") }
                    TextButton(onClick = { ops.openRollback(p) }) { Text("Rollback") }
                    TextButton(onClick = { pvm.remove(p) }) { Text("Remove") }
                }
            }
        }
    }

    val t = ops.target
    if (t != null) {
        val list = ops.candidates.orEmpty()
        AlertDialog(
            onDismissRequest = { ops.closeRollback() },
            title = { Text("Roll back ${t.name}") },
            text = {
                if (ops.loading && list.isEmpty()) {
                    CircularProgressIndicator()
                } else if (list.isEmpty()) {
                    Text("No earlier production deployments found.")
                } else {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        list.forEachIndexed { i, d ->
                            TextButton(onClick = { confirm = d }, enabled = i > 0 && !ops.loading) {
                                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                                    Text(d.url ?: d.uid, maxLines = 1)
                                    Text((if (i == 0) "Current - " else "") + ago(d.created), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { ops.closeRollback() }) { Text("Cancel") } }
        )
    }
    val c = confirm
    if (c != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Promote this deployment?") },
            text = { Text("${c.url ?: c.uid} will become the live production version.") },
            confirmButton = { TextButton(onClick = { ops.rollback(c); confirm = null }) { Text("Roll back") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Keep current") } }
        )
    }
}
