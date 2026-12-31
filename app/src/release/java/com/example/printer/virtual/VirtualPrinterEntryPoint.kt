package com.example.printer.virtual

import androidx.compose.runtime.Composable
import com.example.core.database.WardDatabase

/**
 * Release no-op stub. Guarantees zero virtual printer UI, fake transports,
 * failure injection controls, or local TCP servers are compiled into Release APKs.
 */
object VirtualPrinterEntryPoint {
    const val isAvailable: Boolean = false

    @Composable
    fun VirtualPrinterDebugHost(
        database: WardDatabase,
        onDismiss: () -> Unit
    ) {
        // Intentionally empty in release builds.
    }
}
