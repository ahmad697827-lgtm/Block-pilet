package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BlockPilotApp
import com.example.ui.theme.BlockPilotTheme
import com.example.ui.viewmodel.BlockPilotViewModel

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: BlockPilotViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as BlockPilotApplication
        viewModel = ViewModelProvider(
            this,
            BlockPilotViewModel.Factory(app, app.container),
        )[BlockPilotViewModel::class.java]

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            BlockPilotTheme(themeMode = settings.themeMode) {
                BlockPilotApp(viewModel = viewModel)
            }
        }
    }
}
