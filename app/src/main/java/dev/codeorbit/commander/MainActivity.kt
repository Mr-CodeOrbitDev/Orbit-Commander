package dev.codeorbit.commander

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.codeorbit.commander.core.Guard

class MainActivity : FragmentActivity() {
    private var lockNote by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Guard.setup(this)
        setContent {
            CommanderTheme {
                if (Guard.lockEnabled && !Guard.unlocked) {
                    LockScreen(lockNote) {
                        authenticate(this@MainActivity, { Guard.unlocked = true; lockNote = null }, { lockNote = it })
                    }
                } else {
                    val vm: AppVM = viewModel()
                    val pvm: ProjectsVM = viewModel()
                    val ops: OpsVM = viewModel()
                    val env: EnvVM = viewModel()
                    val ai: AiVM = viewModel()
                    CommanderRoot(vm, pvm, ops, env, ai)
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (Guard.lockEnabled) Guard.unlocked = false
    }
}
