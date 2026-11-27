package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.WorksheetScannerScreen
import com.example.ui.WorksheetScannerViewModel
import com.example.ui.theme.WorksheetScannerTheme
import com.example.util.configureAppCheck

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or AI calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            WorksheetScannerTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val scannerViewModel: WorksheetScannerViewModel = viewModel(
                        factory = WorksheetScannerViewModel.Factory,
                    )
                    WorksheetScannerScreen(viewModel = scannerViewModel)
                }
            }
        }
    }
}
