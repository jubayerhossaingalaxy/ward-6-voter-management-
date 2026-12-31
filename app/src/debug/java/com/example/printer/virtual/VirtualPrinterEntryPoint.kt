package com.example.printer.virtual

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.core.database.WardDatabase

/**
 * Debug implementation exposing the isolated Developer Virtual Printer Lab.
 * In release builds, app/src/release/.../VirtualPrinterEntryPoint.kt replaces this with a no-op.
 */
object VirtualPrinterEntryPoint {
    const val isAvailable: Boolean = true

    @Composable
    fun VirtualPrinterDebugHost(
        database: WardDatabase,
        onDismiss: () -> Unit
    ) {
        val context = LocalContext.current
        val controller = remember(database) {
            VirtualPrinterTestController(context, database)
        }
        DisposableEffect(controller) {
            onDispose { controller.dispose() }
        }
        VirtualPrinterDebugScreen(controller = controller, onDismiss = onDismiss)
    }
}
