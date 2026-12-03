package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.navigation.AssistantNavHost
import com.example.ui.theme.OptimusElitaTheme
import com.example.ui.viewmodel.AssistantViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge and render adaptive Compose UI.
        enableEdgeToEdge()
        setContent {
            val viewModel: AssistantViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()

            OptimusElitaTheme(activePersona = preferences.activePersona) {
                AssistantNavHost(viewModel = viewModel)
            }
        }
    }
}
