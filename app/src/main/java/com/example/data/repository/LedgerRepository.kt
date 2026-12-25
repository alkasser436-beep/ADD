package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import com.example.data.ai.AiRepository
import com.example.data.ai.ExtractedLedgerResult
import com.example.data.local.AppDatabase
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerPageEntity
import com.example.data.local.WorkshopAliasEntity
import com.example.data.local.WorkshopEntity
import com.example.data.util.ArabicTextNormalizer
import com.example.data.util.ExportFormat
import com.example.data.util.ExportManager
import com.example.data.util.ExportResult
import com.example.data.util.ImageProcessor
import kotlinx.coroutines.flow.Flow
import java.io.File

data class WorkshopMatch(
    val workshop: WorkshopEntity?,
    val score: Int,
    val matchedBy: String // "alias", "exact", "fuzzy", "new"
)

class LedgerRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val aiRepository: AiRepository
) {
    private val dao = database.ledgerDao()

    val isPlaceholderAi: Boolean get() = aiRepository.isPlaceholderMode

    val workshops: Flow<List<WorkshopEntity>> = dao.observeWorkshops()
    val aliases: Flow<List<WorkshopAliasEntity>> = dao.observeAliases()
    val pages: Flow<List<LedgerPageEntity>> = dao.observeAllPages()
    val entries: Flow<List<LedgerEntryEntity>> = dao.observeAllEntries()

    fun observePage(pageId: Long): Flow<LedgerPageEntity?> = dao.observePageById(pageId)
    fun observeEntriesForPage(pageId: Long): Flow<List<LedgerEntryEntity>> = dao.observeEntriesByPage(pageId)
    fun observePagesForWorkshop(workshopId: Long): Flow<List<LedgerPageEntity>> = dao.observePagesByWorkshop(workshopId)
    fun observeEntriesForWorkshop(workshopId: Long): Flow<List<LedgerEntryEntity>> = dao.observeEntriesByWorkshop(workshopId)

    /**
     * Resolves an extracted workshop name against the Alias Dictionary and
     * fuzzy Levenshtein matching across canonical workshop names.
     */
    suspend fun matchWorkshop(rawName: String, threshold: Int = 72): WorkshopMatch {
        val cleaned = rawName.trim()
        if (cleaned.isEmpty()) return WorkshopMatch(null, 0, "new")

        val normalized = ArabicTextNormalizer.normalize(cleaned)
        val allWorkshops = dao.getAllWorkshopsOnce()
        val workshopMap = allWorkshops.associateBy { it.id }

        // 1. Exact alias match
        val exactAlias = dao.findAliasByNormalized(normalized)
        if (exactAlias != null) {
            workshopMap[exactAlias.workshopId]?.let {
                return WorkshopMatch(it, 100, "alias")
            }
        }

        // 2. Exact canonical match (normalized)
        allWorkshops.firstOrNull { ArabicTextNormalizer.normalize(it.canonicalName) == normalized }?.let {
            return WorkshopMatch(it, 100, "exact")
        }

        // 3. Fuzzy match across canonical names AND aliases
        var bestWorkshop: WorkshopEntity? = null
        var bestScore = 0
        var bestType = "fuzzy"

        for (w in allWorkshops) {
            val score = ArabicTextNormalizer.similarityScore(cleaned, w.canonicalName)
            if (score > bestScore) {
                bestScore = score
                bestWorkshop = w
                bestType = "fuzzy"
            }
        }
        val allAliases = dao.getAllAliasesOnce()
        for (alias in allAliases) {
            val score = ArabicTextNormalizer.similarityScore(cleaned, alias.aliasText)
            if (score > bestScore) {
                val target = workshopMap[alias.workshopId]
                if (target != null) {
                    bestScore = score
                    bestWorkshop = target
                    bestType = "alias"
                }
            }
        }

        return if (bestWorkshop != null && bestScore >= threshold) {
            WorkshopMatch(bestWorkshop, bestScore, bestType)
        } else {
            WorkshopMatch(null, bestScore, "new")
        }
    }

    suspend fun getOrCreateWorkshop(rawName: String, overrideWorkshopId: Long? = null): WorkshopEntity {
        if (overrideWorkshopId != null) {
            dao.getWorkshopById(overrideWorkshopId)?.let { return it }
        }
        val match = matchWorkshop(rawName)
        if (match.workshop != null) {
            val normalizedRaw = ArabicTextNormalizer.normalize(rawName)
            if (normalizedRaw.isNotEmpty() &&
                normalizedRaw != ArabicTextNormalizer.normalize(match.workshop.canonicalName)
            ) {
                dao.insertAlias(
                    WorkshopAliasEntity(
                        workshopId = match.workshop.id,
                        aliasText = rawName.trim(),
                        normalizedAlias = normalizedRaw
                    )
                )
            }
            return match.workshop
        }

        val canonical = rawName.trim().ifBlank { "ورشة غير مسماة" }
        val folderName = ArabicTextNormalizer.sanitizeFolderName(canonical)
        val id = dao.insertWorkshop(
            WorkshopEntity(
                canonicalName = canonical,
                folderName = folderName,
                notes = "أُنشئت تلقائياً عند أرشفة صفحة"
            )
        )
        ImageProcessor.getWorkshopImagesDir(context, folderName)
        return dao.getWorkshopById(id) ?: WorkshopEntity(id = id, canonicalName = canonical, folderName = folderName)
    }

    suspend fun analyzeBitmap(
        bitmap: Bitmap,
        preferredWorkshopId: Long? = null
    ): Pair<ExtractedLedgerResult, WorkshopMatch> {
        val allWorkshops = dao.getAllWorkshopsOnce()
        val preferred = preferredWorkshopId?.let { id -> allWorkshops.firstOrNull { it.id == id } }
        val known = allWorkshops.map { it.canonicalName }
        val result = aiRepository.extractLedgerPage(
            bitmap = bitmap,
            knownWorkshops = known,
            preferredWorkshopName = preferred?.canonicalName
        )
        val match = if (preferred != null) {
            WorkshopMatch(preferred, 100, "direct")
        } else {
            matchWorkshop(result.workshopName)
        }
        return result to match
    }

    /**
     * Archives both the enhanced JPEG (and raw original copy if different) into:
     * /Workshops/{Workshop_Name}/images/YYYY-MM-DD_HH-MM_page01.jpg
     * and inserts the page + line items into SQLite.
     */
    suspend fun archiveExtractedPage(
        originalBitmap: Bitmap,
        enhancedBitmap: Bitmap,
        extraction: ExtractedLedgerResult,
        targetWorkshopId: Long? = null
    ): Long {
        val workshop = getOrCreateWorkshop(extraction.workshopName, targetWorkshopId)
        val imagesDir = ImageProcessor.getWorkshopImagesDir(context, workshop.folderName)
        val fileName = ImageProcessor.generateArchivedFileName(imagesDir)
        val enhancedFile = File(imagesDir, fileName)
        ImageProcessor.saveJpeg(enhancedBitmap, enhancedFile, quality = 90)

        // Keep original copy in a hidden sibling subdir so user can toggle original vs enhanced in review
        val originalsDir = File(imagesDir, "originals")
        if (!originalsDir.exists()) originalsDir.mkdirs()
        val originalFile = File(originalsDir, fileName)
        ImageProcessor.saveJpeg(originalBitmap, originalFile, quality = 85)

        val anyNeedsReview = extraction.workshopConfidence < 80 ||
            extraction.dateConfidence < 80 ||
            extraction.items.any { it.needsReview || it.itemConfidence < 75 || it.amountConfidence < 75 }

        val pageId = dao.insertPage(
            LedgerPageEntity(
                workshopId = workshop.id,
                extractedWorkshopRaw = extraction.workshopName,
                workshopConfidence = extraction.workshopConfidence,
                pageDate = extraction.pageDate,
                dateConfidence = extraction.dateConfidence,
                originalImagePath = originalFile.absolutePath,
                enhancedImagePath = enhancedFile.absolutePath,
                archivedFileName = fileName,
                needsReview = anyNeedsReview,
                isPlaceholderAi = extraction.isPlaceholder,
                notes = extraction.overallNotes
            )
        )

        val entries = extraction.items.mapIndexed { idx, item ->
            val flagged = item.needsReview || item.itemConfidence < 75 || item.amountConfidence < 75
            LedgerEntryEntity(
                pageId = pageId,
                workshopId = workshop.id,
                rowIndex = idx + 1,
                itemDescription = item.itemDescription,
                itemConfidence = item.itemConfidence,
                quantity = item.quantity,
                quantityConfidence = item.quantityConfidence,
                unitPrice = item.unitPrice,
                totalAmount = item.totalAmount,
                amountConfidence = item.amountConfidence,
                currency = item.currency,
                entryDate = item.entryDate,
                dateConfidence = item.dateConfidence,
                needsReview = flagged,
                reviewNote = item.reviewNote
            )
        }
        dao.insertEntries(entries)
        dao.updateWorkshop(workshop.copy(updatedAt = System.currentTimeMillis()))
        return pageId
    }

    suspend fun updateEntry(entry: LedgerEntryEntity) {
        dao.updateEntry(entry)
        refreshPageReviewStatus(entry.pageId)
    }

    suspend fun verifyEntryOneTap(entry: LedgerEntryEntity) {
        val cleanedDesc = entry.itemDescription
            .replace("[مراجعة]", "")
            .replace("  ", " ")
            .trim()
        dao.updateEntry(
            entry.copy(
                itemDescription = cleanedDesc.ifBlank { entry.itemDescription },
                needsReview = false,
                isManuallyVerified = true,
                reviewNote = "تمت المراجعة والاعتماد يدوياً"
            )
        )
        refreshPageReviewStatus(entry.pageId)
    }

    suspend fun addManualEntryToPage(page: LedgerPageEntity, description: String, quantity: String, amount: Double) {
        val parsed = ArabicTextNormalizer.parseAinQuantityNotation(description)
        val finalDesc = parsed?.first ?: description.trim()
        val finalQty = if (quantity.isBlank() || quantity == "1") {
            parsed?.second ?: quantity.trim().ifBlank { "1" }
        } else {
            ArabicTextNormalizer.normalizeDigits(quantity.trim())
        }
        val existing = dao.getEntriesByPageOnce(page.id)
        dao.insertEntry(
            LedgerEntryEntity(
                pageId = page.id,
                workshopId = page.workshopId,
                rowIndex = (existing.maxOfOrNull { it.rowIndex } ?: 0) + 1,
                itemDescription = finalDesc,
                itemConfidence = 100,
                quantity = finalQty,
                quantityConfidence = 100,
                unitPrice = amount,
                totalAmount = amount,
                amountConfidence = 100,
                entryDate = page.pageDate,
                dateConfidence = 100,
                needsReview = false,
                isManuallyVerified = true
            )
        )
    }

    suspend fun deleteEntry(entry: LedgerEntryEntity) {
        dao.deleteEntry(entry)
        refreshPageReviewStatus(entry.pageId)
    }

    suspend fun reassignPageToWorkshop(
        page: LedgerPageEntity,
        targetWorkshopId: Long,
        saveRawAsAlias: Boolean = true
    ) {
        val targetWorkshop = dao.getWorkshopById(targetWorkshopId) ?: return
        if (page.workshopId == targetWorkshopId) return

        val (newEnhancedPath, newFileName) = ImageProcessor.moveFileToWorkshopFolder(
            context = context,
            sourcePath = page.enhancedImagePath,
            targetFolderName = targetWorkshop.folderName,
            preferredFileName = page.archivedFileName
        )
        val newOrigDir = File(ImageProcessor.getWorkshopImagesDir(context, targetWorkshop.folderName), "originals")
        if (!newOrigDir.exists()) newOrigDir.mkdirs()
        val oldOrigFile = File(page.originalImagePath)
        val newOrigPath = if (oldOrigFile.exists() && oldOrigFile.absolutePath != page.enhancedImagePath) {
            val dst = File(newOrigDir, newFileName)
            oldOrigFile.copyTo(dst, overwrite = true)
            oldOrigFile.delete()
            dst.absolutePath
        } else {
            newEnhancedPath
        }

        dao.updatePage(
            page.copy(
                workshopId = targetWorkshopId,
                enhancedImagePath = newEnhancedPath,
                originalImagePath = newOrigPath,
                archivedFileName = newFileName
            )
        )
        dao.reassignEntriesForPage(page.id, targetWorkshopId)

        if (saveRawAsAlias && page.extractedWorkshopRaw.isNotBlank()) {
            val norm = ArabicTextNormalizer.normalize(page.extractedWorkshopRaw)
            if (norm.isNotEmpty()) {
                dao.insertAlias(
                    WorkshopAliasEntity(
                        workshopId = targetWorkshopId,
                        aliasText = page.extractedWorkshopRaw.trim(),
                        normalizedAlias = norm
                    )
                )
            }
        }
        dao.updateWorkshop(targetWorkshop.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun addAlias(workshopId: Long, aliasText: String): Boolean {
        val norm = ArabicTextNormalizer.normalize(aliasText)
        if (norm.isEmpty()) return false
        val id = dao.insertAlias(
            WorkshopAliasEntity(
                workshopId = workshopId,
                aliasText = aliasText.trim(),
                normalizedAlias = norm
            )
        )
        return id > 0
    }

    suspend fun deleteAlias(alias: WorkshopAliasEntity) {
        dao.deleteAlias(alias)
    }

    suspend fun createWorkshop(name: String, notes: String = ""): Boolean {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return false
        return try {
            val folder = ArabicTextNormalizer.sanitizeFolderName(cleaned)
            dao.insertWorkshop(
                WorkshopEntity(canonicalName = cleaned, folderName = folder, notes = notes.trim())
            )
            ImageProcessor.getWorkshopImagesDir(context, folder)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Merges a duplicate workshop into a canonical workshop, moving all physical
     * images into /Workshops/{Target}/images/ and adding the old name as an alias.
     */
    suspend fun mergeWorkshops(sourceId: Long, targetId: Long) {
        if (sourceId == targetId) return
        val source = dao.getWorkshopById(sourceId) ?: return
        val target = dao.getWorkshopById(targetId) ?: return

        val sourcePages = dao.getPagesByWorkshopOnce(sourceId)
        for (page in sourcePages) {
            reassignPageToWorkshop(page, targetId, saveRawAsAlias = false)
        }
        dao.reassignAliases(sourceId, targetId)
        val normSource = ArabicTextNormalizer.normalize(source.canonicalName)
        if (normSource.isNotEmpty()) {
            dao.insertAlias(
                WorkshopAliasEntity(
                    workshopId = targetId,
                    aliasText = source.canonicalName,
                    normalizedAlias = normSource
                )
            )
        }
        dao.deleteWorkshop(source)
        dao.updateWorkshop(target.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun exportData(format: ExportFormat): ExportResult {
        val allWorkshops = dao.getAllWorkshopsOnce()
        val allPages = dao.getAllPagesOnce()
        val allEntries = dao.getAllEntriesOnce()
        return when (format) {
            ExportFormat.XLSX -> ExportManager.exportExcelXlsx(context, allWorkshops, allPages, allEntries)
            ExportFormat.CSV -> ExportManager.exportCsv(context, allWorkshops, allPages, allEntries)
            ExportFormat.SQLITE -> ExportManager.exportSqliteDatabase(context, database)
        }
    }

    fun shareExport(result: ExportResult) {
        ExportManager.shareExportedFile(context, result)
    }

    suspend fun deleteWorkshop(workshop: WorkshopEntity) {
        val workshopPages = dao.getPagesByWorkshopOnce(workshop.id)
        for (page in workshopPages) {
            runCatching { File(page.enhancedImagePath).delete() }
            runCatching { File(page.originalImagePath).delete() }
        }
        runCatching {
            val folder = File(ImageProcessor.getWorkshopsRoot(context), workshop.folderName)
            if (folder.exists()) folder.deleteRecursively()
        }
        dao.deleteWorkshop(workshop)
    }

    suspend fun deletePage(page: LedgerPageEntity) {
        dao.deletePage(page)
        runCatching { File(page.enhancedImagePath).delete() }
        runCatching { File(page.originalImagePath).delete() }
    }

    private suspend fun refreshPageReviewStatus(pageId: Long) {
        val page = dao.getPageById(pageId) ?: return
        val unreviewed = dao.countUnreviewedEntriesForPage(pageId)
        dao.updatePage(page.copy(needsReview = unreviewed > 0))
    }
}
