package com.example.printer.data

import com.example.core.database.PrintHistoryEntity
import com.example.core.database.PrinterProfileEntity
import com.example.core.database.WardDatabase
import com.example.printer.domain.BengaliRenderingMode
import com.example.printer.domain.CompatibilityLevel
import com.example.printer.domain.PrintJob
import com.example.printer.domain.PrinterProtocol
import com.example.printer.domain.PrinterTransportType
import com.example.printer.domain.VerifiedPrinterProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray

class PrinterProfileRepository(private val db: WardDatabase) {

    val profiles: Flow<List<VerifiedPrinterProfile>> =
        db.printerProfileDao().observeProfiles().map { list -> list.map { it.toDomain() } }

    val history: Flow<List<PrintHistoryEntity>> =
        db.printHistoryDao().observeHistory()

    suspend fun getProfilesOnce(): List<VerifiedPrinterProfile> = withContext(Dispatchers.IO) {
        db.printerProfileDao().getProfilesOnce().map { it.toDomain() }
    }

    suspend fun findByIdentifier(identifier: String): VerifiedPrinterProfile? = withContext(Dispatchers.IO) {
        db.printerProfileDao().findByIdentifier(identifier)?.toDomain()
    }

    suspend fun saveProfile(profile: VerifiedPrinterProfile, setAsDefault: Boolean = false): Long =
        withContext(Dispatchers.IO) {
            val existing = db.printerProfileDao().findByIdentifier(profile.deviceIdentifier)
            val entity = profile.copy(id = existing?.id ?: profile.id).toEntity()
            val savedId = db.printerProfileDao().upsert(entity)
            if (setAsDefault) {
                db.printerProfileDao().clearDefault()
                db.printerProfileDao().markDefault(savedId)
            }
            savedId
        }

    suspend fun setDefaultProfile(id: Long) = withContext(Dispatchers.IO) {
        db.printerProfileDao().clearDefault()
        db.printerProfileDao().markDefault(id)
    }

    suspend fun renameProfile(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim().take(48)
        if (clean.isEmpty()) return@withContext
        val existing = db.printerProfileDao().getProfilesOnce().firstOrNull { it.id == id } ?: return@withContext
        db.printerProfileDao().upsert(existing.copy(displayName = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteProfile(id: Long) = withContext(Dispatchers.IO) {
        db.printerProfileDao().deleteById(id)
    }

    /**
     * Persists sanitized print history (strictly zero voter/personal content or full MACs/IPs).
     */
    suspend fun recordHistory(job: PrintJob, actorUid: String) = withContext(Dispatchers.IO) {
        val sanitizedLabel = redactNetworkIdentifiers(job.documentTitle).take(64)
        val sanitizedMessage = redactNetworkIdentifiers(job.messageBn).take(160)
        db.printHistoryDao().insert(
            PrintHistoryEntity(
                jobId = job.jobId,
                documentLabel = sanitizedLabel,
                documentType = job.documentType.name,
                pageCount = job.pageCount,
                printerDisplayName = redactNetworkIdentifiers(job.printerName).take(48),
                transport = job.transport?.name ?: PrinterTransportType.ANDROID_SYSTEM_PRINT.name,
                protocol = job.protocol.name,
                driverId = job.driverId,
                routeUsed = job.routeUsed.name,
                status = job.state.name,
                diagnosticCode = job.diagnostic?.code?.name,
                messageBn = sanitizedMessage,
                actorUid = actorUid,
                createdAt = job.createdAt
            )
        )
    }

    private fun redactNetworkIdentifiers(raw: String): String {
        val macRegex = Regex("""([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}""")
        val ipRegex = Regex("""\b\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}\b""")
        return raw
            .replace(macRegex, "XX:XX:**:**:XX:XX")
            .replace(ipRegex, "LAN-***")
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        db.printHistoryDao().clearAll()
    }

    private fun PrinterProfileEntity.toDomain(): VerifiedPrinterProfile {
        val cmds = runCatching {
            val arr = JSONArray(supportedCommandsJson)
            List(arr.length()) { idx -> arr.getString(idx) }
        }.getOrDefault(emptyList())
        return VerifiedPrinterProfile(
            id = id,
            displayName = displayName,
            brand = brand,
            model = model,
            deviceIdentifier = deviceIdentifier,
            maskedIdentifier = maskedIdentifier,
            transport = runCatching { PrinterTransportType.valueOf(transport) }
                .getOrDefault(PrinterTransportType.ANDROID_SYSTEM_PRINT),
            protocol = runCatching { PrinterProtocol.valueOf(protocol) }
                .getOrDefault(PrinterProtocol.UNKNOWN),
            driverId = driverId,
            driverVersion = driverVersion,
            paperWidthMm = paperWidthMm,
            printableWidthPx = printableWidthPx,
            dpi = dpi,
            supportedCommands = cmds,
            supportsImageRaster = supportsImageRaster,
            bengaliRenderingMode = runCatching { BengaliRenderingMode.valueOf(bengaliRenderingMode) }
                .getOrDefault(BengaliRenderingMode.ANDROID_PDF_VECTOR),
            verificationStatus = runCatching { CompatibilityLevel.valueOf(verificationStatus) }
                .getOrDefault(CompatibilityLevel.UNKNOWN),
            isDefault = isDefault,
            lastSuccessfulTestAt = lastSuccessfulTestAt
        )
    }

    private fun VerifiedPrinterProfile.toEntity(): PrinterProfileEntity {
        val arr = JSONArray()
        supportedCommands.forEach { arr.put(it) }
        return PrinterProfileEntity(
            id = id,
            displayName = displayName,
            brand = brand,
            model = model,
            deviceIdentifier = deviceIdentifier,
            maskedIdentifier = maskedIdentifier,
            transport = transport.name,
            protocol = protocol.name,
            driverId = driverId,
            driverVersion = driverVersion,
            paperWidthMm = paperWidthMm,
            printableWidthPx = printableWidthPx,
            dpi = dpi,
            supportedCommandsJson = arr.toString(),
            supportsImageRaster = supportsImageRaster,
            bengaliRenderingMode = bengaliRenderingMode.name,
            verificationStatus = verificationStatus.name,
            isDefault = isDefault,
            lastSuccessfulTestAt = lastSuccessfulTestAt,
            updatedAt = System.currentTimeMillis()
        )
    }
}
