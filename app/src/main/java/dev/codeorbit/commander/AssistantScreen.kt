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

private val QUICK = listOf(
    "Explain this build error: ",
    "Write a SQL query to ",
    "Create a .env.example for a Next.js and Supabase app",
    "How do I roll back a bad deploy safely?"
)

@Composable
fun AssistantScreen(pvm: ProjectsVM, ai: AiVM) {
    var key by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    val state = rememberLazyListState()
    LaunchedEffect(ai.chat.size) {
        if (ai.chat.isNotEmpty()) state.animateScrollToItem(ai.chat.size - 1)
    }

    if (!ai.hasKey) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Head("Assistant", "Explains build errors and writes SQL or .env templates. Uses your own Anthropic API key.")
            Panel {
                OutlinedTextField(
                    key, { key = it }, Modifier.fillMaxWidth(),
                    label = { Text("Anthropic API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                Button(onClick = { ai.saveKey(key); key = "" }, enabled = key.length >= 20) { Text("Save key") }
                Text(
                    "The key is stored encrypted on this device. Your messages and your project names are sent to Anthropic's API; tokens and env values are not.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        return
    }

    val context = pvm.projects.joinToString("\n") {
        "- ${it.name}: repo ${it.repo}, Vercel ${it.vercelName}" + (it.supabaseRef?.let { r -> ", Supabase $r" } ?: "")
    }.ifBlank { "(none yet)" }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Head("Assistant", "Ask about builds, SQL and env setup") }
            TextButton(onClick = { ai.clearChat() }, enabled = ai.chat.isNotEmpty()) { Text("Clear") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ai.chat) { m ->
                Panel {
                    Text(if (m.role == "user") "You" else "Assistant", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Text(m.content)
                }
            }
            if (ai.thinking) item { Text("Thinking...", style = MaterialTheme.typography.bodySmall) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(QUICK) { q -> AssistChip(onClick = { input = q }, label = { Text(q.trim(), maxLines = 1) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Message") }, maxLines = 4)
            Button(onClick = { ai.send(input, context); input = "" }, enabled = !ai.thinking && input.isNotBlank()) { Text("Send") }
        }
    }
}
