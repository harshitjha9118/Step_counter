package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.HarshStepTrackerApp
import com.example.ui.theme.HarshStepTrackerTheme
import com.example.viewmodel.StepTrackerViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: StepTrackerViewModel by viewModels { StepTrackerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            HarshStepTrackerTheme(themeMode = uiState.userSettings.themeMode) {
                HarshStepTrackerApp(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
    }
}
