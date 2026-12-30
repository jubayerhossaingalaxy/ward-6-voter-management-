package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.database.AreaConfigurationEntity
import com.example.core.database.AuthorizedRecordEntity
import com.example.core.database.BackupMetadataEntity
import com.example.core.database.CandidateProfileEntity
import com.example.core.database.DocumentMetadataEntity
import com.example.core.database.DocumentTemplateEntity
import com.example.core.database.ImportIssueEntity
import com.example.core.database.ImportJobEntity
import com.example.core.database.ImportPageResultEntity
import com.example.core.database.LocalActivityLogEntity
import com.example.core.database.LocalProfileEntity
import com.example.core.database.SearchHistoryEntity
import com.example.core.database.SyntheticSeedData
import com.example.core.database.WardDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Local-only Room repository for all Ward 6 production records, areas,
 * search history, documents, custom templates, separate candidate profiles,
 * PDF import jobs, backups, and local activity history.
 */
class LocalWardRepository(private val db: WardDatabase) {

    val areas: Flow<List<AreaConfigurationEntity>> = db.areaDao().observeAreas()
    val allRecords: Flow<List<AuthorizedRecordEntity>> = db.recordDao().observeAll()
    val recordCount: Flow<Int> = db.recordDao().observeCount()
    val documents: Flow<List<DocumentMetadataEntity>> = db.documentDao().observeAll()
    val importJobs: Flow<List<ImportJobEntity>> = db.importDao().observeJobs()
    val recentActivities: Flow<List<LocalActivityLogEntity>> = db.activityLogDao().observeRecent()
    val backups: Flow<List<BackupMetadataEntity>> = db.backupDao().observeBackups()
    val searchHistory: Flow<List<SearchHistoryEntity>> = db.searchHistoryDao().observeRecent()
    val documentTemplates: Flow<List<DocumentTemplateEntity>> = db.documentTemplateDao().observeAll()
    val candidateProfiles: Flow<List<CandidateProfileEntity>> = db.candidateProfileDao().observeAll()

    fun searchRecords(query: String, areaId: Long?): Flow<List<AuthorizedRecordEntity>> =
        db.recordDao().searchRecords(query.trim(), areaId)

    fun searchRecordsAdvanced(
        query: String,
        field: String,
        areaId: Long?,
        gender: String,
        sortOrder: String,
        limit: Int,
        offset: Int = 0
    ): Flow<List<AuthorizedRecordEntity>> = db.recordDao().searchRecordsAdvanced(
        query = query.trim(),
        field = field,
        areaId = areaId,
        gender = gender,
        sortOrder = sortOrder,
        limit = limit.coerceAtLeast(1),
        offset = offset.coerceAtLeast(0)
    )

    fun countRecordsAdvanced(
        query: String,
        field: String,
        areaId: Long?,
        gender: String
    ): Flow<Int> = db.recordDao().countRecordsAdvanced(
        query = query.trim(),
        field = field,
        areaId = areaId,
        gender = gender
    )

    suspend fun countBySerialCode(serialCode: String): Int = withContext(Dispatchers.IO) {
        db.recordDao().countBySerialCode(serialCode.trim())
    }

    suspend fun countByAreaAndGender(areaId: Long?, gender: String): Int = withContext(Dispatchers.IO) {
        db.recordDao().countByAreaAndGender(areaId, gender)
    }

    fun observeRecord(id: Long): Flow<AuthorizedRecordEntity?> = db.recordDao().observeById(id)
    fun observeJob(jobId: Long): Flow<ImportJobEntity?> = db.importDao().observeJob(jobId)
    fun observeJobPages(jobId: Long): Flow<List<ImportPageResultEntity>> = db.importDao().observePages(jobId)
    fun observeJobIssues(jobId: Long): Flow<List<ImportIssueEntity>> = db.importDao().observeIssues(jobId)
    fun observeCachedProfile(uid: String): Flow<LocalProfileEntity?> = db.localProfileDao().observeProfile(uid)

    /**
     * Ensures the real Ward 6 area hierarchy (৬ নং ওয়ার্ড, পদুঘর, উলাক, বাড়ীখালী) exists
     * WITHOUT inserting any synthetic/demo voter records into Production Mode.
     */
    suspend fun ensureProductionAreasInitialized() = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.areaDao().insertAll(SyntheticSeedData.productionAreas)
            db.areaDao().refreshAreaCounts()
            db.areaDao().refreshMainAreaTotal()
        }
    }

    /** Backwards-compatible alias kept for callers/tests; inserts ZERO fake voter records. */
    suspend fun ensureSyntheticSeeded() = ensureProductionAreasInitialized()

    suspend fun cacheUserProfile(profile: LocalProfileEntity) = withContext(Dispatchers.IO) {
        db.localProfileDao().upsert(profile)
    }

    suspend fun getCachedProfile(uid: String): LocalProfileEntity? = withContext(Dispatchers.IO) {
        db.localProfileDao().getProfileOnce(uid)
    }

    suspend fun upsertRecord(record: AuthorizedRecordEntity, actorUid: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = db.recordDao().upsert(
                    record.copy(
                        serialCode = record.serialCode.trim(),
                        fullNameBn = record.fullNameBn.trim(),
                        fatherNameBn = record.fatherNameBn.trim(),
                        motherNameBn = record.motherNameBn.trim(),
                        guardianNameBn = record.guardianNameBn.ifBlank { record.fatherNameBn }.trim(),
                        addressBn = record.addressBn.trim(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
                db.areaDao().refreshAreaCounts()
                db.areaDao().refreshMainAreaTotal()
                logActivity(actorUid, "RECORD_SAVED", "রেকর্ড সংরক্ষিত: ${record.serialCode}", "SUCCESS")
                id
            }
        }

    suspend fun deleteRecord(id: Long, serialCode: String, actorUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                db.recordDao().deleteById(id)
                db.areaDao().refreshAreaCounts()
                db.areaDao().refreshMainAreaTotal()
                logActivity(actorUid, "RECORD_DELETED", "রেকর্ড মুছে ফেলা হয়েছে: $serialCode", "WARNING")
            }
        }

    suspend fun addArea(code: String, nameBn: String, descriptionBn: String, actorUid: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = db.areaDao().insert(
                    AreaConfigurationEntity(
                        areaCode = code.trim().uppercase(),
                        nameBn = nameBn.trim(),
                        descriptionBn = descriptionBn.trim(),
                        parentAreaCode = "W6",
                        isMainArea = false
                    )
                )
                logActivity(actorUid, "AREA_ADDED", "নতুন এলাকা যোগ: $nameBn", "SUCCESS")
                id
            }
        }

    suspend fun saveSearchHistory(
        queryText: String,
        searchField: String,
        areaNameFilter: String,
        genderFilter: String,
        resultCount: Int
    ) = withContext(Dispatchers.IO) {
        val trimmed = queryText.trim()
        if (trimmed.isBlank()) return@withContext
        db.searchHistoryDao().insert(
            SearchHistoryEntity(
                queryText = trimmed,
                searchField = searchField,
                areaNameFilter = areaNameFilter,
                genderFilter = genderFilter,
                resultCount = resultCount
            )
        )
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        db.searchHistoryDao().clearAll()
    }

    suspend fun saveDocumentTemplate(template: DocumentTemplateEntity, actorUid: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = db.documentTemplateDao().upsert(
                    template.copy(
                        createdByUid = template.createdByUid.ifBlank { actorUid },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                logActivity(actorUid, "TEMPLATE_SAVED", "ডকুমেন্ট টেমপ্লেট সংরক্ষিত: ${template.titleBn}", "SUCCESS")
                id
            }
        }

    suspend fun duplicateDocumentTemplate(template: DocumentTemplateEntity, actorUid: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val copy = template.copy(
                    id = 0L,
                    titleBn = "${template.titleBn} (কপি)",
                    createdByUid = actorUid,
                    updatedAt = System.currentTimeMillis()
                )
                val id = db.documentTemplateDao().upsert(copy)
                logActivity(actorUid, "TEMPLATE_DUPLICATED", "টেমপ্লেট অনুলিপি: ${copy.titleBn}", "SUCCESS")
                id
            }
        }

    suspend fun deleteDocumentTemplate(template: DocumentTemplateEntity, actorUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                db.documentTemplateDao().deleteById(template.id)
                logActivity(actorUid, "TEMPLATE_DELETED", "টেমপ্লেট মুছে ফেলা: ${template.titleBn}", "WARNING")
            }
        }

    suspend fun saveCandidateProfile(profile: CandidateProfileEntity, actorUid: String): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                val id = db.candidateProfileDao().upsert(
                    profile.copy(
                        candidateNameBn = profile.candidateNameBn.trim(),
                        createdByUid = profile.createdByUid.ifBlank { actorUid },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                logActivity(actorUid, "CANDIDATE_SAVED", "প্রার্থী প্রোফাইল সংরক্ষিত: ${profile.candidateNameBn}", "SUCCESS")
                id
            }
        }

    suspend fun deleteCandidateProfile(profile: CandidateProfileEntity, actorUid: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                db.candidateProfileDao().deleteById(profile.id)
                logActivity(actorUid, "CANDIDATE_DELETED", "প্রার্থী প্রোফাইল মুছে ফেলা: ${profile.candidateNameBn}", "WARNING")
            }
        }

    suspend fun insertImportJob(job: ImportJobEntity): Long = withContext(Dispatchers.IO) {
        db.importDao().insertJob(job)
    }

    suspend fun updateImportJob(job: ImportJobEntity) = withContext(Dispatchers.IO) {
        db.importDao().updateJob(job)
    }

    suspend fun saveImportDetails(
        pages: List<ImportPageResultEntity>,
        issues: List<ImportIssueEntity>
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.importDao().insertPages(pages)
            if (issues.isNotEmpty()) db.importDao().insertIssues(issues)
        }
    }

    suspend fun commitDraftRecords(
        drafts: List<AuthorizedRecordEntity>,
        job: ImportJobEntity,
        actorUid: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val areas = db.areaDao().getAreasOnce()
            val fallbackArea = areas.firstOrNull() ?: error("কোনো এলাকা কনফিগার করা হয়নি।")
            db.withTransaction {
                val resolved = drafts.map { draft ->
                    val matchedArea = areas.firstOrNull { it.nameBn == draft.areaNameBn } ?: fallbackArea
                    draft.copy(
                        areaId = matchedArea.id,
                        areaNameBn = matchedArea.nameBn,
                        isSynthetic = false,
                        dataSource = "PDF_IMPORT",
                        importDate = System.currentTimeMillis(),
                        createdByUid = actorUid
                    )
                }
                db.recordDao().insertAll(resolved)
                db.areaDao().refreshAreaCounts()
                db.areaDao().refreshMainAreaTotal()
                db.importDao().updateJob(
                    job.copy(
                        status = "COMPLETED",
                        progressPercent = 100,
                        extractedRecordsCount = resolved.size,
                        completedAt = System.currentTimeMillis()
                    )
                )
                logActivity(
                    actorUid,
                    "PDF_IMPORT_COMMITTED",
                    "${job.sourceFileName} থেকে ${resolved.size}টি রেকর্ড স্থানীয় ডাটাবেসে সংরক্ষিত",
                    "SUCCESS"
                )
            }
            drafts.size
        }
    }

    suspend fun resolveIssue(issueId: Long) = withContext(Dispatchers.IO) {
        db.importDao().resolveIssue(issueId)
    }

    suspend fun saveGeneratedDocument(doc: DocumentMetadataEntity, actorUid: String): Long =
        withContext(Dispatchers.IO) {
            val id = db.documentDao().insert(doc)
            logActivity(actorUid, "DOC_GENERATED", "PDF তৈরি হয়েছে: ${doc.titleBn}", "SUCCESS")
            id
        }

    suspend fun getAreasOnce(): List<AreaConfigurationEntity> = withContext(Dispatchers.IO) {
        db.areaDao().getAreasOnce()
    }

    suspend fun getRecordsOnce(): List<AuthorizedRecordEntity> = withContext(Dispatchers.IO) {
        db.recordDao().getAllOnce()
    }

    suspend fun logActivity(
        actorUid: String,
        actionType: String,
        descriptionBn: String,
        status: String = "SUCCESS"
    ) = withContext(Dispatchers.IO) {
        db.activityLogDao().insert(
            LocalActivityLogEntity(
                actorUid = actorUid,
                actionType = actionType,
                descriptionBn = descriptionBn,
                status = status
            )
        )
    }
}
