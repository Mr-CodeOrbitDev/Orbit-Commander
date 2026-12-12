package dev.codeorbit.commander

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.codeorbit.commander.core.Service

@Composable
fun BackendScreen(vm: AppVM) {
    var url by remember { mutableStateOf(vm.backendUrl) }
    var key by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Head("Backend", "Your Vercel, Supabase and GitHub tokens live on your backend server. This phone keeps only the backend address and your Commander key.") }
        item {
            Panel {
                OutlinedTextField(
                    url, { url = it }, Modifier.fillMaxWidth(),
                    label = { Text("Backend URL") }, placeholder = { Text("https://your-backend.vercel.app") },
                    singleLine = true
                )
                OutlinedTextField(
                    key, { key = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (vm.hasBackend) "Commander key (saved, type to replace)" else "Commander key") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation()
                )
                Button(
                    onClick = { vm.saveBackend(url, key); key = "" },
                    enabled = url.startsWith("https://") && key.length >= 24 && vm.busy == null
                ) { Text("Save and check") }
                vm.backendNote?.let { Text(it, color = Red, style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (vm.hasBackend) {
            item {
                Panel {
                    Text("On the server", fontWeight = FontWeight.Bold)
                    Service.values().forEach { s ->
                        val ok = s in vm.connected
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Logo(s, 20)
                            Spacer(Modifier.width(10.dp))
                            Text(s.label, Modifier.weight(1f))
                            Dot(if (ok) Green else Red)
                            Spacer(Modifier.width(8.dp))
                            Text(if (ok) "Token set" else "Missing", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Assistant key: ${if (vm.aiConfigured) "set" else "not set"}", style = MaterialTheme.typography.bodySmall)
                    Text("Server read-only mode: ${if (vm.serverReadOnly) "on" else "off"}", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { vm.refreshBackend() }) { Text("Check again") }
                        TextButton(onClick = { vm.clearBackend() }) { Text("Remove from this phone") }
                    }
                }
            }
        }
    }
}
