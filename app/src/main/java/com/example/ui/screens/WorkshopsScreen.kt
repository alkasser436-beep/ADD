package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.MergeType
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerPageEntity
import com.example.data.local.WorkshopEntity
import com.example.ui.components.AiFirebaseNoticeBanner
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyArchiveCard
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.formatCurrency
import com.example.ui.viewmodel.DashboardMetrics
import com.example.ui.viewmodel.WorkshopSummary
import java.io.File

@Composable
fun WorkshopsScreen(
    metrics: DashboardMetrics,
    summaries: List<WorkshopSummary>,
    allPages: List<LedgerPageEntity>,
    allEntries: List<LedgerEntryEntity>,
    isPlaceholderAi: Boolean,
    selectedWorkshopId: Long?,
    onSelectWorkshop: (Long?) -> Unit,
    onCaptureForWorkshop: (Long, String) -> Unit,
    onGalleryForWorkshop: (Long, String) -> Unit,
    onSampleForWorkshop: (Long, String) -> Unit,
    onOpenPageReview: (Long) -> Unit,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onSaveEntry: (LedgerEntryEntity) -> Unit,
    onDeleteEntry: (LedgerEntryEntity) -> Unit,
    onCreateWorkshop: (String, String) -> Unit,
    onDeleteWorkshop: (WorkshopEntity) -> Unit,
    onMergeWorkshops: (Long, Long) -> Unit,
    onExportClick: () -> Unit,
    onOpenReviewFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedWorkshopId != null) {
        val summary = summaries.firstOrNull { it.workshop.id == selectedWorkshopId }
        if (summary != null) {
            WorkshopFolderDetailView(
                summary = summary,
                pages = allPages.filter { it.workshopId == selectedWorkshopId },
                entries = allEntries.filter { it.workshopId == selectedWorkshopId },
                otherWorkshops = summaries.map { it.workshop }.filter { it.id != selectedWorkshopId },
                isPlaceholderAi = isPlaceholderAi,
                onBack = { onSelectWorkshop(null) },
                onCaptureClick = { onCaptureForWorkshop(summary.workshop.id, summary.workshop.canonicalName) },
                onGalleryClick = { onGalleryForWorkshop(summary.workshop.id, summary.workshop.canonicalName) },
                onSampleClick = { onSampleForWorkshop(summary.workshop.id, summary.workshop.canonicalName) },
                onOpenPageReview = onOpenPageReview,
                onVerifyOneTap = onVerifyOneTap,
                onSaveEntry = onSaveEntry,
                onDeleteEntry = onDeleteEntry,
                onExportClick = onExportClick,
                onDeleteWorkshop = {
                    onDeleteWorkshop(summary.workshop)
                    onSelectWorkshop(null)
                },
                onMergeInto = { targetId ->
                    onMergeWorkshops(selectedWorkshopId, targetId)
                    onSelectWorkshop(targetId)
                },
                modifier = modifier
            )
            return
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Bold Vibrant Top Header Banner with Quick "Add Workshop" button
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ورشات العمل",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Text(
                                    text = "أضف اسم الورشة، افتحها، ثم التقط صورة الدفتر لتحويلها فوراً إلى جدول",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.94f)
                                )
                            }
                        }

                        // Compact bold KPI chips inside header
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HeaderStatPill(
                                label = "الورشات",
                                value = "${metrics.totalWorkshops}",
                                modifier = Modifier.weight(1f)
                            )
                            HeaderStatPill(
                                label = "الصور",
                                value = "${metrics.totalPages}",
                                modifier = Modifier.weight(1f)
                            )
                            HeaderStatPill(
                                label = "مراجعة",
                                value = "${metrics.pendingReviewEntries}",
                                highlight = metrics.pendingReviewEntries > 0,
                                onClick = onOpenReviewFilter,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    contentColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("create_workshop_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إضافة ورشة جديدة", fontWeight = FontWeight.Bold)
                            }
                            Surface(
                                onClick = onExportClick,
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("home_export_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.FileDownload,
                                        contentDescription = "تصدير",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        "Excel",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isPlaceholderAi) {
            item {
                AiFirebaseNoticeBanner(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
                )
            }
        }

        // Section Label
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 840.dp)
                    .padding(top = 4.dp)
            ) {
                Text(
                    text = "اختر ورشة لفتحها وإضافة صور الدفتر",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatCurrency(metrics.totalValue),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }

        if (summaries.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
                ) {
                    EmptyArchiveCard(
                        title = "لا توجد ورشات بعد",
                        subtitle = "أضف أسماء ورشاتك بنفسك لتبدأ تصوير صفحات الدفتر وتحويلها إلى جداول."
                    )
                    Button(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("empty_add_first_workshop_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة أول ورشة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            items(summaries, key = { it.workshop.id }) { item ->
                val hasReview = item.pendingReviewCount > 0
                Surface(
                    onClick = { onSelectWorkshop(item.workshop.id) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp,
                    border = BorderStroke(
                        width = if (hasReview) 2.dp else 1.dp,
                        color = if (hasReview) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .testTag("folder_card_${item.workshop.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        // Bold colored avatar circle / icon
                        Surface(
                            color = if (hasReview) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = if (hasReview) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.workshop.canonicalName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${item.pageCount} صور • ${item.entryCount} بند في الجدول",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReviewStatusBadge(
                                    needsReview = hasReview,
                                    isVerified = !hasReview && item.entryCount > 0
                                )
                                Text(
                                    text = formatCurrency(item.totalValue),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "فتح الورشة",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(36.dp)) }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("إضافة ورشة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم الورشة أو صاحبها") },
                        placeholder = { Text("مثال: ورشة أبو محمد للحدادة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_workshop_name_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("ملاحظات (اختياري)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateWorkshop(name, notes)
                            showCreateDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_workshop")
                ) {
                    Text("حفظ الورشة")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun HeaderStatPill(
    label: String,
    value: String,
    highlight: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bg = if (highlight) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
    val fg = if (highlight) MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.onPrimary

    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun WorkshopFolderDetailView(
    summary: WorkshopSummary,
    pages: List<LedgerPageEntity>,
    entries: List<LedgerEntryEntity>,
    otherWorkshops: List<WorkshopEntity>,
    isPlaceholderAi: Boolean,
    onBack: () -> Unit,
    onCaptureClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onSampleClick: () -> Unit,
    onOpenPageReview: (Long) -> Unit,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onSaveEntry: (LedgerEntryEntity) -> Unit,
    onDeleteEntry: (LedgerEntryEntity) -> Unit,
    onExportClick: () -> Unit,
    onDeleteWorkshop: () -> Unit,
    onMergeInto: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = الجدول, 1 = الصور
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteWorkshopDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LedgerEntryEntity?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // Bold Workshop Header Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("folder_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.workshop.canonicalName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "/Workshops/${summary.workshop.folderName}/images/",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onExportClick) {
                            Icon(
                                Icons.Outlined.FileDownload,
                                contentDescription = "تصدير",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        if (otherWorkshops.isNotEmpty()) {
                            IconButton(
                                onClick = { showMergeDialog = true },
                                modifier = Modifier.testTag("merge_workshop_button")
                            ) {
                                Icon(
                                    Icons.Outlined.MergeType,
                                    contentDescription = "دمج مع ورشة أخرى",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                        IconButton(
                            onClick = { showDeleteWorkshopDialog = true },
                            modifier = Modifier.testTag("delete_workshop_button")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "حذف الورشة",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HeaderStatPill("الصور", "${summary.pageCount}", modifier = Modifier.weight(1f))
                        HeaderStatPill("البنود", "${summary.entryCount}", modifier = Modifier.weight(1f))
                        HeaderStatPill(
                            "الإجمالي",
                            formatCurrency(summary.totalValue),
                            modifier = Modifier.weight(1.4f)
                        )
                    }
                }
            }
        }

        // TWO BIG DIRECT ACTION BUTTONS: Capture Photo / Pick Photo inside this workshop!
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onCaptureClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("workshop_capture_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("التقاط من الدفتر", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onGalleryClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .testTag("workshop_gallery_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("رفع صورة", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onSampleClick,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("workshop_sample_ain_button")
                ) {
                    Icon(
                        Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "تجربة صفحة تحتوي رمز (عـــ) للعدد",
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (isPlaceholderAi) {
            item {
                AiFirebaseNoticeBanner(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
                )
            }
        }

        // Toggle between structured Table and Archived Photos
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
            ) {
                SegmentedButton(
                    selected = selectedSection == 0,
                    onClick = { selectedSection = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("workshop_tab_table")
                ) {
                    Text("الجدول (${entries.size})")
                }
                SegmentedButton(
                    selected = selectedSection == 1,
                    onClick = { selectedSection = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("workshop_tab_photos")
                ) {
                    Text("الصور (${pages.size})")
                }
            }
        }

        if (selectedSection == 0) {
            if (entries.isEmpty()) {
                item {
                    EmptyArchiveCard(
                        title = "لا توجد بنود في جدول هذه الورشة بعد",
                        subtitle = "اضغط على (التقاط من الدفتر) أو (رفع صورة) لتحويل صفحاتها إلى جدول منظم."
                    )
                }
            } else {
                // Crisp table column header banner
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                "المادة / البند",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.weight(1.6f)
                            )
                            Text(
                                "العدد (عـــ)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.weight(0.75f)
                            )
                            Text(
                                "المبلغ",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.weight(0.85f)
                            )
                        }
                    }
                }

                items(entries, key = { it.id }) { entry ->
                    val isPending = entry.needsReview && !entry.isManuallyVerified
                    LedgerEntryRowCard(
                        entry = entry,
                        workshopName = null,
                        isPendingReview = isPending,
                        onVerifyOneTap = { onVerifyOneTap(entry) },
                        onEditClick = { editingEntry = entry },
                        onViewImageClick = { onOpenPageReview(entry.pageId) },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
                    )
                }
            }
        } else {
            if (pages.isEmpty()) {
                item {
                    EmptyArchiveCard(
                        title = "لا توجد صور محفوظة لهذه الورشة",
                        subtitle = "التقط صورة أول صفحة لحفظها تلقائياً داخل مجلد الورشة."
                    )
                }
            } else {
                items(pages, key = { it.id }) { page ->
                    Surface(
                        onClick = { onOpenPageReview(page.id) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 2.dp,
                        border = BorderStroke(
                            if (page.needsReview) 2.dp else 1.dp,
                            if (page.needsReview) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 840.dp)
                            .testTag("archived_page_card_${page.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            if (File(page.enhancedImagePath).exists()) {
                                AsyncImage(
                                    model = File(page.enhancedImagePath),
                                    contentDescription = stringResource(R.string.cd_ledger_page),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(74.dp)
                                        .height(92.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.width(74.dp).height(92.dp)
                                ) {
                                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.padding(22.dp))
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = page.archivedFileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "التاريخ: ${page.pageDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ConfidenceBadge(score = page.workshopConfidence, label = "الاسم")
                                    ReviewStatusBadge(needsReview = page.needsReview, isVerified = !page.needsReview)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(36.dp)) }
    }

    editingEntry?.let { entry ->
        EditEntryDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = {
                onSaveEntry(it)
                editingEntry = null
            },
            onDelete = {
                onDeleteEntry(entry)
                editingEntry = null
            }
        )
    }

    if (showMergeDialog) {
        var chosenId by remember { mutableStateOf(otherWorkshops.first().id) }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text("دمج مجلد الورشة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "سيتم نقل جميع الصور والبنود إلى المجلد المختار وحفظ \"${summary.workshop.canonicalName}\" كمرادف.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    otherWorkshops.forEach { w ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = chosenId == w.id, onClick = { chosenId = w.id })
                            Text(w.canonicalName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showMergeDialog = false
                    onMergeInto(chosenId)
                }) { Text("دمج ونقل") }
            },
            dismissButton = {
                TextButton(onClick = { showMergeDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showDeleteWorkshopDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteWorkshopDialog = false },
            title = { Text("حذف الورشة؟") },
            text = {
                Text("سيتم حذف \"${summary.workshop.canonicalName}\" مع جميع صورها وجداولها نهائياً.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteWorkshopDialog = false
                        onDeleteWorkshop()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_workshop")
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteWorkshopDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
