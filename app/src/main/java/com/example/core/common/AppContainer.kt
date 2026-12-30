package com.example.core.common

import android.content.Context
import com.example.core.database.WardDatabase
import com.example.core.datastore.ThemePreferences
import com.example.core.security.BackupManager
import com.example.core.security.CryptoManager
import com.example.data.ai.GeminiAiService
import com.example.data.pdf.DocumentGenerator
import com.example.data.pdf.PdfProcessor
import com.example.data.remote.UserManagementRepository
import com.example.data.repository.LocalWardRepository
import com.example.printer.engine.UniversalPrinterManager

/**
 * Lightweight manual dependency injection container (zero reflection/annotation overhead).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: WardDatabase by lazy { WardDatabase.getInstance(appContext) }
    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }
    val cryptoManager: CryptoManager by lazy { CryptoManager() }
    val backupManager: BackupManager by lazy { BackupManager(appContext, database, cryptoManager) }
    val localWardRepository: LocalWardRepository by lazy { LocalWardRepository(database) }
    val userManagementRepository: UserManagementRepository by lazy { UserManagementRepository(appContext) }
    val pdfProcessor: PdfProcessor by lazy { PdfProcessor(appContext) }
    val documentGenerator: DocumentGenerator by lazy { DocumentGenerator(appContext) }
    val geminiAiService: GeminiAiService by lazy { GeminiAiService() }
    val universalPrinterManager: UniversalPrinterManager by lazy { UniversalPrinterManager(appContext, database) }
}
