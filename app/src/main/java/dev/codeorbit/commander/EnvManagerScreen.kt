package dev.codeorbit.commander

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.*

private val ENVS = listOf("production", "preview", "development")

private fun keysFor(vm: AppVM, env: String): Set<String> =
    vm.vEnvs.filter { env in it.target.orEmpty() }.map { it.key }.toSet()

@Composable
private fun TargetRow(
    s: Service,
    title: String,
    sub: String,
    enabled: Boolean,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    extra: @Composable () -> Unit = {}
) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(s, 24)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(sub, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = enabled && checked, onCheckedChange = onChange, enabled = enabled)
        }
        extra()
    }
}

@Composable
private fun DiffLine(label: String, keys: Set<String>) {
    Text(
        if (keys.isEmpty()) "$label: none" else "$label: ${keys.sorted().joinToString()}",
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
fun EnvManagerScreen(vm: AppVM, env: EnvVM) {
    var text by remember { mutableStateOf("") }
    val vars = remember(text) { parseEnvText(text) }
    var useVercel by remember { mutableStateOf(true) }
    var useSupabase by remember { mutableStateOf(false) }
    var useGithub by remember { mutableStateOf(false) }
    val envSel = remember { mutableStateMapOf("production" to true, "preview" to true, "development" to false) }
    val clip = LocalClipboardManager.current

    val vp = vm.vProjects.getOrNull(vm.vSel)
    val sp = vm.sProjects.getOrNull(vm.sSel)
    val gr = vm.gRepos.getOrNull(vm.gSel)
    val vOk = Service.VERCEL in vm.connected && vp != null
    val sOk = Service.SUPABASE in vm.connected && sp != null
    val gOk = Service.GITHUB in vm.connected && gr != null
    val chosenEnvs = ENVS.filter { envSel[it] == true }
    val vId: String? = if (useVercel && vOk) vp?.id else null
    val sRef: String? = if (useSupabase && sOk) sp?.id else null
    val repo: String? = if (useGithub && gOk) gr?.fullName else null
    val canRun = vars.isNotEmpty() && !env.running && (vId != null || sRef != null || repo != null) &&
        (vId == null || chosenEnvs.isNotEmpty())

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Env manager", "Paste a .env file once and push it to every service you pick") }
        if (Guard.readOnly) {
            item { Text("Read-only mode is on, so syncing is blocked. Turn it off in Settings, Security.", color = Amber) }
        }
        item {
            Panel {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    label = { Text("KEY=value, one per line") },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace)
                )
                Text("${vars.size} variables found", style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            TargetRow(
                Service.VERCEL, "Vercel environment variables",
                if (vOk) "Project: ${vp?.name}" else "Connect Vercel and open the Services tab first",
                vOk, useVercel, { useVercel = it }
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ENVS.forEach { e ->
                        FilterChip(
                            selected = envSel[e] == true,
                            onClick = { envSel[e] = envSel[e] != true },
                            label = { Text(e) },
                            enabled = vOk && useVercel
                        )
                    }
                }
            }
        }
        item {
            TargetRow(
                Service.SUPABASE, "Supabase secrets",
                if (sOk) "Project: ${sp?.name}" else "Connect Supabase and open the Services tab first",
                sOk, useSupabase, { useSupabase = it }
            )
        }
        item {
            TargetRow(
                Service.GITHUB, "GitHub Actions secrets",
                if (gOk) "Repo: ${gr?.fullName} (pick another in Services, GitHub)" else "Connect GitHub and open the Services tab first",
                gOk, useGithub, { useGithub = it }
            )
        }
        item {
            Button(
                onClick = { env.sync(vars, vId, chosenEnvs, sRef, repo) },
                enabled = canRun,
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (env.running) "Syncing..." else "Sync ${vars.size} variables") }
        }
        items(env.results) { r ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (r.ok) "\u2713" else "\u2715", color = if (r.ok) Green else Red)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("${r.key} to ${r.target}", fontFamily = FontFamily.Monospace)
                        if (r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall, color = Red)
                    }
                }
            }
        }
        item {
            val prod = keysFor(vm, "production")
            val prev = keysFor(vm, "preview")
            val dev = keysFor(vm, "development")
            Panel {
                Text("Compare environments", fontWeight = FontWeight.Bold)
                Text("Project: ${vp?.name ?: "none"}. Names only; values are never read.", style = MaterialTheme.typography.bodySmall)
                DiffLine("In production, missing in preview", prod - prev)
                DiffLine("In preview, missing in production", prev - prod)
                DiffLine("In production, missing in development", prod - dev)
                TextButton(onClick = {
                    val names = vm.vEnvs.map { it.key }.distinct().sorted()
                    clip.setText(AnnotatedString("# .env.example\n" + names.joinToString("\n") { "$it=" }))
                }) { Text("Copy .env.example") }
            }
        }
    }
}
