package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FirebaseAiRepository
import com.example.data.local.AppDatabase
import com.google.firebase.FirebaseApp
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerPageEntity
import com.example.data.local.SampleSeedHelper
import com.example.data.local.WorkshopAliasEntity
import com.example.data.local.WorkshopEntity
import com.example.data.repository.LedgerRepository
import com.example.data.repository.WorkshopMatch
import com.example.data.util.ExportFormat
import com.example.data.util.ImageEnhancementParams
import com.example.data.util.ImageProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WorkshopSummary(
    val workshop: WorkshopEntity,
    val pageCount: Int,
    val entryCount: Int,
    val pendingReviewCount: Int,
    val lastDate: String,
    val totalValue: Double,
    val aliasCount: Int
)

data class DashboardMetrics(
    val totalWorkshops: Int = 0,
    val totalPages: Int = 0,
    val totalEntries: Int = 0,
    val pendingReviewEntries: Int = 0,
    val totalValue: Double = 0.0
)

enum class EntryFilterMode { ALL, NEEDS_REVIEW, VERIFIED }

sealed interface ScanProcessingState {
    data object Idle : ScanProcessingState
    data object Enhancing : ScanProcessingState
    data object Extracting : ScanProcessingState
    data class Error(val message: String) : ScanProcessingState
}

data class ScanSession(
    val originalBitmap: Bitmap,
    val enhancedBitmap: Bitmap,
    val params: ImageEnhancementParams = ImageEnhancementParams(contrast = 1.32f, brightness = 10f),
    val showOriginal: Boolean = false,
    val targetWorkshopId: Long? = null,
    val targetWorkshopName: String? = null
)

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val repository = LedgerRepository(
        context = application,
        database = database,
        aiRepository = FirebaseAiRepository()
    )

    val isPlaceholderAi: Boolean = repository.isPlaceholderAi

    val workshops: StateFlow<List<WorkshopEntity>> = repository.workshops
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aliases: StateFlow<List<WorkshopAliasEntity>> = repository.aliases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pages: StateFlow<List<LedgerPageEntity>> = repository.pages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val entries: StateFlow<List<LedgerEntryEntity>> = repository.entries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val workshopSummaries: StateFlow<List<WorkshopSummary>> = combine(
        workshops, pages, entries, aliases
    ) { ws, ps, es, als ->
        ws.map { w ->
            val wPages = ps.filter { it.workshopId == w.id }
            val wEntries = es.filter { it.workshopId == w.id }
            val wAliases = als.count { it.workshopId == w.id }
            val pending = wEntries.count { it.needsReview && !it.isManuallyVerified }
            val lastDate = wPages.maxOfOrNull { it.pageDate } ?: "-"
            val totalVal = wEntries.sumOf { it.totalAmount }
            WorkshopSummary(
                workshop = w,
                pageCount = wPages.size,
                entryCount = wEntries.size,
                pendingReviewCount = pending,
                lastDate = lastDate,
                totalValue = totalVal,
                aliasCount = wAliases
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val metrics: StateFlow<DashboardMetrics> = combine(
        workshops, pages, entries
    ) { ws, ps, es ->
        DashboardMetrics(
            totalWorkshops = ws.size,
            totalPages = ps.size,
            totalEntries = es.size,
            pendingReviewEntries = es.count { it.needsReview && !it.isManuallyVerified },
            totalValue = es.sumOf { it.totalAmount }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterMode = MutableStateFlow(EntryFilterMode.ALL)
    val filterMode: StateFlow<EntryFilterMode> = _filterMode.asStateFlow()

    private val _selectedWorkshopFilterId = MutableStateFlow<Long?>(null)
    val selectedWorkshopFilterId: StateFlow<Long?> = _selectedWorkshopFilterId.asStateFlow()

    val filteredEntries: StateFlow<List<LedgerEntryEntity>> = combine(
        entries, workshops, _searchQuery, _filterMode, _selectedWorkshopFilterId
    ) { allEntries, allWorkshops, query, mode, wsFilter ->
        val wsMap = allWorkshops.associateBy { it.id }
        val q = query.trim().lowercase()
        allEntries.filter { e ->
            val matchesWs = wsFilter == null || e.workshopId == wsFilter
            val matchesMode = when (mode) {
                EntryFilterMode.ALL -> true
                EntryFilterMode.NEEDS_REVIEW -> e.needsReview && !e.isManuallyVerified
                EntryFilterMode.VERIFIED -> e.isManuallyVerified || !e.needsReview
            }
            val matchesQuery = q.isEmpty() ||
                e.itemDescription.lowercase().contains(q) ||
                e.quantity.lowercase().contains(q) ||
                e.entryDate.lowercase().contains(q) ||
                e.totalAmount.toString().contains(q) ||
                (wsMap[e.workshopId]?.canonicalName?.lowercase()?.contains(q) == true)
            matchesWs && matchesMode && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active Scan & Enhance Session
    private val _scanSession = MutableStateFlow<ScanSession?>(null)
    val scanSession: StateFlow<ScanSession?> = _scanSession.asStateFlow()

    private val _scanState = MutableStateFlow<ScanProcessingState>(ScanProcessingState.Idle)
    val scanState: StateFlow<ScanProcessingState> = _scanState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setFilterMode(mode: EntryFilterMode) {
        _filterMode.value = mode
    }

    fun setWorkshopFilter(workshopId: Long?) {
        _selectedWorkshopFilterId.value = workshopId
    }

    fun loadImageFromUri(
        uri: Uri,
        targetWorkshopId: Long? = null,
        targetWorkshopName: String? = null,
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            _scanState.value = ScanProcessingState.Enhancing
            val bitmap = ImageProcessor.loadBitmapFromUri(getApplication(), uri)
            if (bitmap == null) {
                _scanState.value = ScanProcessingState.Error("تعذر قراءة الصورة المختارة.")
                return@launch
            }
            val defaultParams = ImageEnhancementParams(contrast = 1.32f, brightness = 10f)
            val preview = withContext(Dispatchers.Default) {
                ImageProcessor.applyEnhancements(bitmap, defaultParams, forPreview = true)
            }
            _scanSession.value = ScanSession(
                originalBitmap = bitmap,
                enhancedBitmap = preview,
                params = defaultParams,
                showOriginal = false,
                targetWorkshopId = targetWorkshopId,
                targetWorkshopName = targetWorkshopName
            )
            _scanState.value = ScanProcessingState.Idle
            onReady()
        }
    }

    fun loadSampleScanPage(
        targetWorkshopId: Long? = null,
        targetWorkshopName: String? = null,
        onReady: () -> Unit
    ) {
        viewModelScope.launch {
            _scanState.value = ScanProcessingState.Enhancing
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val title = targetWorkshopName ?: workshops.value.firstOrNull()?.canonicalName ?: "ورشة نموذجية"
            val bitmap = SampleSeedHelper.createSampleLedgerBitmap(
                workshopTitle = title,
                dateText = today,
                rows = listOf(
                    Triple("سيخ حديد 12 ملم", "عـــ 10", "180.00"),
                    Triple("أكياس إسمنت أبيض", "عـــ ٥", "130.00"),
                    Triple("مفصلات باب ثقيل ؟", "عـــ 4", "140?"),
                    Triple("بوية أساس رمادي", "عـــ ٢", "190.00")
                ),
                noteText = "لاحظ رمز (عـــ) بجانب العدد — يحوّل تلقائياً إلى خانة الكمية"
            )
            val params = ImageEnhancementParams(contrast = 1.32f, brightness = 8f, rotationDegrees = -1.5f)
            val preview = withContext(Dispatchers.Default) {
                ImageProcessor.applyEnhancements(bitmap, params, forPreview = true)
            }
            _scanSession.value = ScanSession(
                originalBitmap = bitmap,
                enhancedBitmap = preview,
                params = params,
                showOriginal = false,
                targetWorkshopId = targetWorkshopId,
                targetWorkshopName = title
            )
            _scanState.value = ScanProcessingState.Idle
            onReady()
        }
    }

    fun updateEnhancementParams(newParams: ImageEnhancementParams) {
        val current = _scanSession.value ?: return
        _scanSession.value = current.copy(params = newParams)
        viewModelScope.launch {
            val preview = withContext(Dispatchers.Default) {
                ImageProcessor.applyEnhancements(current.originalBitmap, newParams, forPreview = true)
            }
            val latest = _scanSession.value
            if (latest != null && latest.params == newParams) {
                _scanSession.value = latest.copy(enhancedBitmap = preview)
            }
        }
    }

    fun toggleShowOriginal() {
        val current = _scanSession.value ?: return
        _scanSession.value = current.copy(showOriginal = !current.showOriginal)
    }

    fun processAndArchiveCurrentScan(onArchived: (Long) -> Unit) {
        val session = _scanSession.value ?: return
        if (FirebaseApp.getApps(getApplication()).isEmpty()) {
            _scanState.value = ScanProcessingState.Error(
                "لم يتم تهيئة Firebase في هذه النسخة من التطبيق (ملف app/google-services.json غير مدمج في الـ APK). ادفع الملفات المحدّثة إلى GitHub وأعد بناء APK من تبويب Actions."
            )
            return
        }
        viewModelScope.launch {
            try {
                _scanState.value = ScanProcessingState.Extracting
                val fullEnhanced = withContext(Dispatchers.Default) {
                    ImageProcessor.applyEnhancements(
                        session.originalBitmap,
                        session.params,
                        forPreview = false
                    )
                }
                val (extraction, match) = repository.analyzeBitmap(
                    bitmap = fullEnhanced,
                    preferredWorkshopId = session.targetWorkshopId
                )
                val finalWorkshopId = session.targetWorkshopId ?: match.workshop?.id
                val pageId = repository.archiveExtractedPage(
                    originalBitmap = session.originalBitmap,
                    enhancedBitmap = fullEnhanced,
                    extraction = extraction,
                    targetWorkshopId = finalWorkshopId
                )
                val folderLabel = session.targetWorkshopName
                    ?: match.workshop?.canonicalName
                    ?: extraction.workshopName
                _statusMessage.value = "تم تحويل الصفحة إلى جدول وحفظها داخل: $folderLabel"
                _scanSession.value = null
                _scanState.value = ScanProcessingState.Idle
                onArchived(pageId)
            } catch (e: TimeoutCancellationException) {
                Log.e("LedgerViewModel", "Gemini Vision OCR timed out", e)
                _scanState.value = ScanProcessingState.Error(
                    "انتهت مهلة قراءة الصفحة. يرجى المحاولة مجدداً أو تقليص دقة القص."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LedgerViewModel", "Gemini Vision OCR failed", e)
                _scanState.value = ScanProcessingState.Error(
                    e.localizedMessage ?: "حدث خطأ أثناء قراءة الصفحة بالذكاء الاصطناعي."
                )
            }
        }
    }

    fun clearScanSession() {
        _scanSession.value = null
        _scanState.value = ScanProcessingState.Idle
    }

    fun verifyEntryOneTap(entry: LedgerEntryEntity) {
        viewModelScope.launch {
            repository.verifyEntryOneTap(entry)
            _statusMessage.value = "تم اعتماد البند بنجاح"
        }
    }

    fun updateEntry(entry: LedgerEntryEntity) {
        viewModelScope.launch {
            repository.updateEntry(entry)
            _statusMessage.value = "تم حفظ تعديلات البند"
        }
    }

    fun deleteEntry(entry: LedgerEntryEntity) {
        viewModelScope.launch {
            repository.deleteEntry(entry)
            _statusMessage.value = "تم حذف البند"
        }
    }

    fun addManualEntryToPage(page: LedgerPageEntity, description: String, quantity: String, amount: Double) {
        viewModelScope.launch {
            repository.addManualEntryToPage(page, description, quantity, amount)
            _statusMessage.value = "تمت إضافة البند الجديد"
        }
    }

    fun reassignPageToWorkshop(page: LedgerPageEntity, targetWorkshopId: Long) {
        viewModelScope.launch {
            repository.reassignPageToWorkshop(page, targetWorkshopId, saveRawAsAlias = true)
            _statusMessage.value = "تم نقل الصورة إلى مجلد الورشة الجديدة وتحديث القاموس"
        }
    }

    fun deletePage(page: LedgerPageEntity, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deletePage(page)
            _statusMessage.value = "تم حذف الصفحة من الأرشيف"
            onDeleted()
        }
    }

    fun addWorkshop(name: String, notes: String = "") {
        viewModelScope.launch {
            val ok = repository.createWorkshop(name, notes)
            _statusMessage.value = if (ok) "تم إنشاء مجلد الورشة" else "اسم الورشة موجود مسبقاً أو غير صالح"
        }
    }

    fun deleteWorkshop(workshop: WorkshopEntity, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteWorkshop(workshop)
            _statusMessage.value = "تم حذف الورشة: ${workshop.canonicalName}"
            onDeleted()
        }
    }

    fun addAlias(workshopId: Long, aliasText: String) {
        viewModelScope.launch {
            val ok = repository.addAlias(workshopId, aliasText)
            _statusMessage.value = if (ok) "تمت إضافة المرادف للقاموس" else "المرادف مكرر أو غير صالح"
        }
    }

    fun deleteAlias(alias: WorkshopAliasEntity) {
        viewModelScope.launch {
            repository.deleteAlias(alias)
        }
    }

    fun mergeWorkshops(sourceId: Long, targetId: Long) {
        viewModelScope.launch {
            repository.mergeWorkshops(sourceId, targetId)
            _statusMessage.value = "تم دمج الورشتين ونقل جميع الصور والمرادفات لمجلد واحد"
        }
    }

    suspend fun testFuzzyMatch(input: String): WorkshopMatch =
        repository.matchWorkshop(input, threshold = 50)

    fun exportAndShare(format: ExportFormat) {
        viewModelScope.launch {
            try {
                val result = repository.exportData(format)
                repository.shareExport(result)
                val label = when (format) {
                    ExportFormat.XLSX -> "Excel (.xlsx)"
                    ExportFormat.CSV -> "CSV"
                    ExportFormat.SQLITE -> "SQLite (.db)"
                }
                _statusMessage.value = "تم تجهيز ملف $label: ${result.file.name}"
            } catch (e: Exception) {
                _statusMessage.value = "تعذر التصدير: ${e.localizedMessage ?: "خطأ غير متوقع"}"
            }
        }
    }

    fun observePage(pageId: Long) = repository.observePage(pageId)
    fun observeEntriesForPage(pageId: Long) = repository.observeEntriesForPage(pageId)
}
