package dev.codeorbit.commander

import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.Guard

private val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

@Composable
fun ServicesScreen(vm: AppVM, open: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Tabs(listOf("Vercel", "Supabase", "GitHub"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> VercelScreen(vm, open)
                1 -> SupabaseScreen(vm, open)
                else -> GitHubScreen(vm, open)
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: AppVM, ai: AiVM) {
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Tabs(listOf("Accounts", "Security", "Activity"), tab) { tab = it }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> ConnectScreen(vm)
                1 -> SecurityPanel(ai)
                else -> ActivityLog()
            }
        }
    }
}

@Composable
private fun SecurityPanel(ai: AiVM) {
    val ctx = LocalContext.current
    var note by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Security", "Protect the tokens and production services in this app") }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("App lock", fontWeight = FontWeight.Bold)
                        Text("Ask for fingerprint, face or screen lock every time the app opens.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = Guard.lockEnabled, onCheckedChange = { on ->
                        if (on && BiometricManager.from(ctx).canAuthenticate(AUTH) != BiometricManager.BIOMETRIC_SUCCESS) {
                            note = "Set up a screen lock or fingerprint in system settings first."
                        } else {
                            note = null
                            Guard.enableLock(on)
                        }
                    })
                }
                note?.let { Text(it, color = Red, style = MaterialTheme.typography.bodySmall) }
            }
        }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Read-only mode", fontWeight = FontWeight.Bold)
                        Text("Blocks every change: deploys, env vars, rollback and secrets. SQL that only reads still works.", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = Guard.readOnly, onCheckedChange = { Guard.enableReadOnly(it) })
                }
            }
        }
        if (ai.hasKey) {
            item {
                Panel {
                    Text("Anthropic API key", fontWeight = FontWeight.Bold)
                    OutlinedButton(onClick = { ai.removeKey() }) { Text("Remove key") }
                }
            }
        }
    }
}

@Composable
private fun ActivityLog() {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Head("Activity", "Every change this app sends to Vercel, Supabase or GitHub") }
        item { OutlinedButton(onClick = { Guard.clearLog() }, enabled = Guard.audit.isNotEmpty()) { Text("Clear log") } }
        if (Guard.audit.isEmpty()) item { Text("Nothing yet.", style = MaterialTheme.typography.bodySmall) }
        items(Guard.audit) { line -> Text(line, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
    }
}
