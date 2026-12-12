package dev.codeorbit.commander

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier

private val TABS = listOf("Projects", "Services", "Env", "Assistant", "Settings")

@Composable
private fun TabIcon(i: Int) {
    when (i) {
        0 -> Icon(Icons.Default.Home, null)
        1 -> Icon(Icons.Default.Menu, null)
        2 -> Icon(Icons.Default.Refresh, null)
        3 -> Icon(Icons.Default.Star, null)
        else -> Icon(Icons.Default.Settings, null)
    }
}

@Composable
fun CommanderRoot(vm: AppVM, pvm: ProjectsVM, ops: OpsVM, env: EnvVM, ai: AiVM) {
    var wizard by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = wizard,
            transitionSpec = { (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
            label = "wizard"
        ) { w ->
            if (w) {
                WizardScreen(pvm, vm) { wizard = false }
            } else {
                MainShell(vm, pvm, ops, env, ai) { pvm.resetWizard(); wizard = true }
            }
        }
    }
}

@Composable
private fun MainShell(vm: AppVM, pvm: ProjectsVM, ops: OpsVM, env: EnvVM, ai: AiVM, openWizard: () -> Unit) {
    // Without a backend nothing works, so start on Settings until one is saved.
    var tab by remember { mutableIntStateOf(if (vm.hasBackend) 0 else 4) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(vm.msg) { vm.msg?.let { snack.showSnackbar(it); vm.msg = null } }
    LaunchedEffect(ops.note) { ops.note?.let { snack.showSnackbar(it); ops.note = null } }
    Scaffold(
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar {
                TABS.forEachIndexed { i, n ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { TabIcon(i) }, label = { Text(n, maxLines = 1) })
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
                    0 -> ProjectsHome(pvm, ops, openWizard)
                    1 -> ServicesScreen(vm) { tab = 4 }
                    2 -> EnvManagerScreen(vm, env)
                    3 -> AssistantScreen(vm, pvm, ai)
                    else -> SettingsScreen(vm)
                }
            }
        }
    }
}
