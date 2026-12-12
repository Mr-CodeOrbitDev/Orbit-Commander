package dev.codeorbit.commander

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CommanderTheme {
                val vm: AppVM = viewModel()
                val pvm: ProjectsVM = viewModel()
                val ops: OpsVM = viewModel()
                CommanderRoot(vm, pvm, ops)
            }
        }
    }
}
