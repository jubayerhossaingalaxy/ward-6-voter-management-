package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.security.configureAppCheck
import com.example.ui.AppRoot
import com.example.ui.AppViewModel
import com.example.ui.demo.DemoViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute FIRST after super.onCreate before any Firebase AI / Auth / Firestore access.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val appContainer = (application as WardVoterApp).container
        setContent {
            val viewModel: AppViewModel = viewModel(factory = AppViewModel.Factory(appContainer))
            val demoViewModel: DemoViewModel = viewModel(
                factory = DemoViewModel.Factory(appContainer.localWardRepository, appContainer.database)
            )
            AppRoot(viewModel = viewModel, demoViewModel = demoViewModel)
        }
    }
}
