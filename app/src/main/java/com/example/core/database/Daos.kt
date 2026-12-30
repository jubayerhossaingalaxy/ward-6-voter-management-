package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalProfileDao {
    @Query("SELECT * FROM local_profiles WHERE uid = :uid LIMIT 1")
    fun observeProfile(uid: String): Flow<LocalProfileEntity?>

    @Query("SELECT * FROM local_profiles WHERE uid = :uid LIMIT 1")
    suspend fun getProfileOnce(uid: String): LocalProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: LocalProfileEntity)

    @Query("DELETE FROM local_profiles WHERE uid = :uid")
    suspend fun deleteByUid(uid: String)
}

@Dao
interface AreaDao {
    @Query("SELECT * FROM area_configurations ORDER BY isMainArea DESC, areaCode ASC")
    fun observeAreas(): Flow<List<AreaConfigurationEntity>>

    @Query("SELECT * FROM area_configurations ORDER BY isMainArea DESC, areaCode ASC")
    suspend fun getAreasOnce(): List<AreaConfigurationEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(areas: List<AreaConfigurationEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(area: AreaConfigurationEntity): Long

    @Query("SELECT COUNT(*) FROM area_configurations")
    suspend fun countAreas(): Int

    @Query("SELECT * FROM area_configurations WHERE areaCode = :areaCode LIMIT 1")
    suspend fun findByCode(areaCode: String): AreaConfigurationEntity?

    @Query("UPDATE area_configurations SET recordCountCached = (SELECT COUNT(*) FROM authorized_records WHERE areaId = area_configurations.id), updatedAt = :now")
    suspend fun refreshAreaCounts(now: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE area_configurations
        SET recordCountCached = (SELECT COUNT(*) FROM authorized_records), updatedAt = :now
        WHERE isMainArea = 1
        """
    )
    suspend fun refreshMainAreaTotal(now: Long = System.currentTimeMillis())
}

@Dao
interface AuthorizedRecordDao {
    @Query("SELECT * FROM authorized_records ORDER BY serialCode ASC")
    fun observeAll(): Flow<List<AuthorizedRecordEntity>>

    @Query(
        """
        SELECT * FROM authorized_records
        WHERE (:areaId IS NULL OR areaId = :areaId)
          AND (:query = '' OR fullNameBn LIKE '%' || :query || '%'
               OR serialCode LIKE '%' || :query || '%'
               OR guardianNameBn LIKE '%' || :query || '%'
               OR fatherNameBn LIKE '%' || :query || '%'
               OR motherNameBn LIKE '%' || :query || '%'
               OR addressBn LIKE '%' || :query || '%'
               OR householdNo LIKE '%' || :query || '%'
               OR areaNameBn LIKE '%' || :query || '%'
               OR referenceMasked LIKE '%' || :query || '%')
        ORDER BY serialCode ASC
        """
    )
    fun searchRecords(query: String, areaId: Long?): Flow<List<AuthorizedRecordEntity>>

    @Query(
        """
        SELECT * FROM authorized_records
        WHERE (:areaId IS NULL OR areaId = :areaId)
          AND (:gender = 'ALL' OR gender = :gender)
          AND (
              :query = ''
              OR (:field = 'ALL' AND (
                  fullNameBn LIKE '%' || :query || '%'
                  OR fatherNameBn LIKE '%' || :query || '%'
                  OR motherNameBn LIKE '%' || :query || '%'
                  OR guardianNameBn LIKE '%' || :query || '%'
                  OR addressBn LIKE '%' || :query || '%'
                  OR householdNo LIKE '%' || :query || '%'
                  OR areaNameBn LIKE '%' || :query || '%'
                  OR serialCode LIKE '%' || :query || '%'
                  OR referenceMasked LIKE '%' || :query || '%'
              ))
              OR (:field = 'NAME' AND fullNameBn LIKE '%' || :query || '%')
              OR (:field = 'FATHER' AND (fatherNameBn LIKE '%' || :query || '%' OR guardianNameBn LIKE '%' || :query || '%'))
              OR (:field = 'MOTHER' AND motherNameBn LIKE '%' || :query || '%')
              OR (:field = 'ADDRESS' AND (addressBn LIKE '%' || :query || '%' OR householdNo LIKE '%' || :query || '%'))
              OR (:field = 'AREA' AND areaNameBn LIKE '%' || :query || '%')
              OR (:field = 'REFERENCE' AND (serialCode LIKE '%' || :query || '%' OR referenceMasked LIKE '%' || :query || '%'))
          )
        ORDER BY
          CASE WHEN :sortOrder = 'NAME_ASC' THEN fullNameBn END ASC,
          CASE WHEN :sortOrder = 'NEWEST' THEN updatedAt END DESC,
          CASE WHEN :sortOrder = 'AREA_ASC' THEN areaNameBn END ASC,
          CASE WHEN :sortOrder = 'SERIAL_DESC' THEN serialCode END DESC,
          serialCode ASC
        LIMIT :limit OFFSET :offset
        """
    )
    fun searchRecordsAdvanced(
        query: String,
        field: String,
        areaId: Long?,
        gender: String,
        sortOrder: String,
        limit: Int,
        offset: Int = 0
    ): Flow<List<AuthorizedRecordEntity>>

    @Query(
        """
        SELECT COUNT(*) FROM authorized_records
        WHERE (:areaId IS NULL OR areaId = :areaId)
          AND (:gender = 'ALL' OR gender = :gender)
          AND (
              :query = ''
              OR (:field = 'ALL' AND (
                  fullNameBn LIKE '%' || :query || '%'
                  OR fatherNameBn LIKE '%' || :query || '%'
                  OR motherNameBn LIKE '%' || :query || '%'
                  OR guardianNameBn LIKE '%' || :query || '%'
                  OR addressBn LIKE '%' || :query || '%'
                  OR householdNo LIKE '%' || :query || '%'
                  OR areaNameBn LIKE '%' || :query || '%'
                  OR serialCode LIKE '%' || :query || '%'
                  OR referenceMasked LIKE '%' || :query || '%'
              ))
              OR (:field = 'NAME' AND fullNameBn LIKE '%' || :query || '%')
              OR (:field = 'FATHER' AND (fatherNameBn LIKE '%' || :query || '%' OR guardianNameBn LIKE '%' || :query || '%'))
              OR (:field = 'MOTHER' AND motherNameBn LIKE '%' || :query || '%')
              OR (:field = 'ADDRESS' AND (addressBn LIKE '%' || :query || '%' OR householdNo LIKE '%' || :query || '%'))
              OR (:field = 'AREA' AND areaNameBn LIKE '%' || :query || '%')
              OR (:field = 'REFERENCE' AND (serialCode LIKE '%' || :query || '%' OR referenceMasked LIKE '%' || :query || '%'))
          )
        """
    )
    fun countRecordsAdvanced(
        query: String,
        field: String,
        areaId: Long?,
        gender: String
    ): Flow<Int>

    @Query("SELECT COUNT(*) FROM authorized_records WHERE serialCode = :serialCode")
    suspend fun countBySerialCode(serialCode: String): Int

    @Query("SELECT COUNT(*) FROM authorized_records WHERE (:areaId IS NULL OR areaId = :areaId) AND gender = :gender")
    suspend fun countByAreaAndGender(areaId: Long?, gender: String): Int

    @Query("SELECT * FROM authorized_records WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<AuthorizedRecordEntity?>

    @Query("SELECT * FROM authorized_records ORDER BY serialCode ASC")
    suspend fun getAllOnce(): List<AuthorizedRecordEntity>

    @Query("SELECT COUNT(*) FROM authorized_records")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: AuthorizedRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<AuthorizedRecordEntity>)

    @Update
    suspend fun update(record: AuthorizedRecordEntity)

    @Query("DELETE FROM authorized_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM authorized_records")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 20")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity): Long

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface DocumentTemplateDao {
    @Query("SELECT * FROM document_templates ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DocumentTemplateEntity>>

    @Query("SELECT * FROM document_templates ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<DocumentTemplateEntity>

    @Query("SELECT * FROM document_templates WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DocumentTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(template: DocumentTemplateEntity): Long

    @Query("DELETE FROM document_templates WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CandidateProfileDao {
    @Query("SELECT * FROM candidate_profiles ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CandidateProfileEntity>>

    @Query("SELECT * FROM candidate_profiles ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<CandidateProfileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: CandidateProfileEntity): Long

    @Query("DELETE FROM candidate_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM document_metadata ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DocumentMetadataEntity>>

    @Query("SELECT * FROM document_metadata ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<DocumentMetadataEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: DocumentMetadataEntity): Long

    @Query("DELETE FROM document_metadata WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ImportDao {
    @Query("SELECT * FROM import_jobs ORDER BY startedAt DESC")
    fun observeJobs(): Flow<List<ImportJobEntity>>

    @Query("SELECT * FROM import_jobs WHERE id = :jobId LIMIT 1")
    fun observeJob(jobId: Long): Flow<ImportJobEntity?>

    @Query("SELECT * FROM import_page_results WHERE jobId = :jobId ORDER BY pageNumber ASC")
    fun observePages(jobId: Long): Flow<List<ImportPageResultEntity>>

    @Query("SELECT * FROM import_issues WHERE jobId = :jobId ORDER BY pageNumber ASC")
    fun observeIssues(jobId: Long): Flow<List<ImportIssueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJob(job: ImportJobEntity): Long

    @Update
    suspend fun updateJob(job: ImportJobEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<ImportPageResultEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIssues(issues: List<ImportIssueEntity>)

    @Query("UPDATE import_issues SET resolved = 1 WHERE id = :issueId")
    suspend fun resolveIssue(issueId: Long)

    @Query("DELETE FROM import_jobs WHERE id = :jobId")
    suspend fun deleteJob(jobId: Long)
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM local_activity_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeRecent(): Flow<List<LocalActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: LocalActivityLogEntity)

    @Query("DELETE FROM local_activity_logs")
    suspend fun clearAll()
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM backup_metadata ORDER BY createdAt DESC")
    fun observeBackups(): Flow<List<BackupMetadataEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(backup: BackupMetadataEntity): Long

    @Query("DELETE FROM backup_metadata WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_preferences")
    fun observeAll(): Flow<List<AppPreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPref(pref: AppPreferenceEntity)
}

@Dao
interface PrinterProfileDao {
    @Query("SELECT * FROM printer_profiles ORDER BY isDefault DESC, updatedAt DESC")
    fun observeProfiles(): Flow<List<PrinterProfileEntity>>

    @Query("SELECT * FROM printer_profiles ORDER BY isDefault DESC, updatedAt DESC")
    suspend fun getProfilesOnce(): List<PrinterProfileEntity>

    @Query("SELECT * FROM printer_profiles WHERE deviceIdentifier = :identifier LIMIT 1")
    suspend fun findByIdentifier(identifier: String): PrinterProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: PrinterProfileEntity): Long

    @Query("UPDATE printer_profiles SET isDefault = 0")
    suspend fun clearDefault()

    @Query("UPDATE printer_profiles SET isDefault = 1 WHERE id = :id")
    suspend fun markDefault(id: Long)

    @Query("DELETE FROM printer_profiles WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PrintHistoryDao {
    @Query("SELECT * FROM print_history ORDER BY createdAt DESC LIMIT 100")
    fun observeHistory(): Flow<List<PrintHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PrintHistoryEntity): Long

    @Query("DELETE FROM print_history")
    suspend fun clearAll()
}
