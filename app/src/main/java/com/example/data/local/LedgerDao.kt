package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    // Workshops
    @Query("SELECT * FROM workshops ORDER BY updatedAt DESC")
    fun observeWorkshops(): Flow<List<WorkshopEntity>>

    @Query("SELECT * FROM workshops ORDER BY canonicalName ASC")
    suspend fun getAllWorkshopsOnce(): List<WorkshopEntity>

    @Query("SELECT * FROM workshops WHERE id = :id LIMIT 1")
    suspend fun getWorkshopById(id: Long): WorkshopEntity?

    @Query("SELECT * FROM workshops WHERE id = :id LIMIT 1")
    fun observeWorkshopById(id: Long): Flow<WorkshopEntity?>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWorkshop(workshop: WorkshopEntity): Long

    @Update
    suspend fun updateWorkshop(workshop: WorkshopEntity)

    @Delete
    suspend fun deleteWorkshop(workshop: WorkshopEntity)

    // Aliases
    @Query("SELECT * FROM workshop_aliases ORDER BY aliasText ASC")
    fun observeAliases(): Flow<List<WorkshopAliasEntity>>

    @Query("SELECT * FROM workshop_aliases")
    suspend fun getAllAliasesOnce(): List<WorkshopAliasEntity>

    @Query("SELECT * FROM workshop_aliases WHERE normalizedAlias = :normalized LIMIT 1")
    suspend fun findAliasByNormalized(normalized: String): WorkshopAliasEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlias(alias: WorkshopAliasEntity): Long

    @Delete
    suspend fun deleteAlias(alias: WorkshopAliasEntity)

    @Query("UPDATE workshop_aliases SET workshopId = :targetWorkshopId WHERE workshopId = :sourceWorkshopId")
    suspend fun reassignAliases(sourceWorkshopId: Long, targetWorkshopId: Long)

    // Pages
    @Query("SELECT * FROM ledger_pages ORDER BY createdAt DESC")
    fun observeAllPages(): Flow<List<LedgerPageEntity>>

    @Query("SELECT * FROM ledger_pages WHERE workshopId = :workshopId ORDER BY createdAt DESC")
    fun observePagesByWorkshop(workshopId: Long): Flow<List<LedgerPageEntity>>

    @Query("SELECT * FROM ledger_pages WHERE id = :pageId LIMIT 1")
    fun observePageById(pageId: Long): Flow<LedgerPageEntity?>

    @Query("SELECT * FROM ledger_pages WHERE id = :pageId LIMIT 1")
    suspend fun getPageById(pageId: Long): LedgerPageEntity?

    @Query("SELECT * FROM ledger_pages WHERE workshopId = :workshopId")
    suspend fun getPagesByWorkshopOnce(workshopId: Long): List<LedgerPageEntity>

    @Query("SELECT * FROM ledger_pages ORDER BY createdAt DESC")
    suspend fun getAllPagesOnce(): List<LedgerPageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPage(page: LedgerPageEntity): Long

    @Update
    suspend fun updatePage(page: LedgerPageEntity)

    @Delete
    suspend fun deletePage(page: LedgerPageEntity)

    @Query("UPDATE ledger_pages SET workshopId = :targetWorkshopId WHERE workshopId = :sourceWorkshopId")
    suspend fun reassignPages(sourceWorkshopId: Long, targetWorkshopId: Long)

    // Entries
    @Query("SELECT * FROM ledger_entries ORDER BY entryDate DESC, pageId DESC, rowIndex ASC")
    fun observeAllEntries(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries WHERE pageId = :pageId ORDER BY rowIndex ASC")
    fun observeEntriesByPage(pageId: Long): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries WHERE pageId = :pageId ORDER BY rowIndex ASC")
    suspend fun getEntriesByPageOnce(pageId: Long): List<LedgerEntryEntity>

    @Query("SELECT * FROM ledger_entries WHERE workshopId = :workshopId ORDER BY entryDate DESC, rowIndex ASC")
    fun observeEntriesByWorkshop(workshopId: Long): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries ORDER BY workshopId ASC, entryDate DESC, rowIndex ASC")
    suspend fun getAllEntriesOnce(): List<LedgerEntryEntity>

    @Query("SELECT COUNT(*) FROM ledger_entries WHERE pageId = :pageId AND needsReview = 1 AND isManuallyVerified = 0")
    suspend fun countUnreviewedEntriesForPage(pageId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<LedgerEntryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: LedgerEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: LedgerEntryEntity)

    @Delete
    suspend fun deleteEntry(entry: LedgerEntryEntity)

    @Query("UPDATE ledger_entries SET workshopId = :targetWorkshopId WHERE pageId = :pageId")
    suspend fun reassignEntriesForPage(pageId: Long, targetWorkshopId: Long)

    @Query("UPDATE ledger_entries SET workshopId = :targetWorkshopId WHERE workshopId = :sourceWorkshopId")
    suspend fun reassignEntriesForWorkshop(sourceWorkshopId: Long, targetWorkshopId: Long)

    @Query("SELECT COUNT(*) FROM workshops")
    suspend fun countWorkshops(): Int
}
