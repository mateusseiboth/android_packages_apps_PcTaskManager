package org.lineageos.pctaskmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import org.lineageos.pctaskmanager.ui.TaskManagerApp
import org.lineageos.pctaskmanager.ui.TaskManagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = ViewModelProvider(this)[TaskManagerViewModel::class.java]
        setContent {
            TaskManagerTheme {
                TaskManagerApp(viewModel)
            }
        }
    }
}
