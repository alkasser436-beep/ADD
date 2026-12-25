package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerPageEntity
import com.example.data.local.WorkshopEntity
import com.example.ui.components.AiFirebaseNoticeBanner
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.LedgerDataTable
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.formatCurrency
import java.io.File

@Composable
fun PageReviewScreen(
    page: LedgerPageEntity?,
    entries: List<LedgerEntryEntity>,
    workshops: List<WorkshopEntity>,
    onBack: () -> Unit,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onSaveEntry: (LedgerEntryEntity) -> Unit,
    onDeleteEntry: (LedgerEntryEntity) -> Unit,
    onAddManualEntry: (LedgerPageEntity, String, String, Double) -> Unit,
    onReassignWorkshop: (LedgerPageEntity, Long) -> Unit,
    onDeletePage: (LedgerPageEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    if (page == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val currentWorkshop = workshops.firstOrNull { it.id == page.workshopId }
    var showOriginal by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<LedgerEntryEntity?>(null) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showAddRowDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.fillMaxSize()
    ) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("review_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentWorkshop?.canonicalName ?: page.extractedWorkshopRaw,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = page.archivedFileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { showOriginal = !showOriginal },
                modifier = Modifier.testTag("review_toggle_original")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Compare,
                    contentDescription = "تبديل الأصلية والمحسنة",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = { showMoveDialog = true },
                modifier = Modifier.testTag("review_move_folder")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DriveFileMove,
                    contentDescription = "نقل لمجلد ورشة أخرى",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.testTag("review_delete_page")
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "حذف الصفحة", tint = MaterialTheme.colorScheme.error)
            }
        }

        // Responsive Side-by-Side (tablets/landscape) or Split Top-Bottom (phones)
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 680.dp
            val imagePath = if (showOriginal && File(page.originalImagePath).exists()) {
                page.originalImagePath
            } else {
                page.enhancedImagePath
            }

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ZoomableLedgerImagePane(
                        imagePath = imagePath,
                        isOriginal = showOriginal,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    ReviewEntriesPane(
                        page = page,
                        workshop = currentWorkshop,
                        entries = entries,
                        onVerifyOneTap = onVerifyOneTap,
                        onEditClick = { editingEntry = it },
                        onAddRowClick = { showAddRowDialog = true },
                        onMoveClick = { showMoveDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ZoomableLedgerImagePane(
                        imagePath = imagePath,
                        isOriginal = showOriginal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.42f)
                    )
                    ReviewEntriesPane(
                        page = page,
                        workshop = currentWorkshop,
                        entries = entries,
                        onVerifyOneTap = onVerifyOneTap,
                        onEditClick = { editingEntry = it },
                        onAddRowClick = { showAddRowDialog = true },
                        onMoveClick = { showMoveDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.58f)
                    )
                }
            }
        }
    }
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

    if (showMoveDialog) {
        var selectedId by remember { mutableStateOf(page.workshopId) }
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("نقل الصورة إلى مجلد ورشة أخرى") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "سيتم نقل ملف الصورة تلقائياً وحفظ الاسم المستخرج \"${page.extractedWorkshopRaw}\" كمرادف في القاموس.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    workshops.forEach { w ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            RadioButton(selected = selectedId == w.id, onClick = { selectedId = w.id })
                            Text(w.canonicalName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showMoveDialog = false
                    onReassignWorkshop(page, selectedId)
                }) { Text("نقل وحفظ") }
            },
            dismissButton = {
                TextButton(onClick = { showMoveDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showAddRowDialog) {
        var desc by remember { mutableStateOf("") }
        var qty by remember { mutableStateOf("1") }
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRowDialog = false },
            title = { Text("إضافة بند جديد لهذه الصفحة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("الوصف / البند") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qty,
                            onValueChange = { qty = it },
                            label = { Text("الكمية") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amount,
                            onValueChange = { amount = it },
                            label = { Text("المبلغ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = amount.toDoubleOrNull() ?: 0.0
                    if (desc.isNotBlank()) {
                        onAddManualEntry(page, desc, qty, parsed)
                        showAddRowDialog = false
                    }
                }) { Text("إضافة") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRowDialog = false }) { Text("إلغاء") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف الصفحة المؤرشفة؟") },
            text = { Text("سيتم حذف الصورة وجميع البنود المرتبطة بها نهائياً من قاعدة البيانات المحلية.") },
            confirmButton = {
                Button(onClick = {
                    showDeleteConfirm = false
                    onDeletePage(page)
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun ZoomableLedgerImagePane(
    imagePath: String,
    isOriginal: Boolean,
    modifier: Modifier = Modifier
) {
    var scale by remember(imagePath) { mutableFloatStateOf(1f) }
    var offsetX by remember(imagePath) { mutableFloatStateOf(0f) }
    var offsetY by remember(imagePath) { mutableFloatStateOf(0f) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .pointerInput(imagePath) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 4f)
                    scale = newScale
                    if (newScale > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            }
    ) {
        AsyncImage(
            model = File(imagePath),
            contentDescription = stringResource(R.string.cd_ledger_page),
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        )
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.ZoomIn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isOriginal) "الأصلية (اسحب للتكبير)" else "المحسّنة (اسحب للتكبير)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ReviewEntriesPane(
    page: LedgerPageEntity,
    workshop: WorkshopEntity?,
    entries: List<LedgerEntryEntity>,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onEditClick: (LedgerEntryEntity) -> Unit,
    onAddRowClick: () -> Unit,
    onMoveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pageTotal = entries.sumOf { it.totalAmount }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        if (page.isPlaceholderAi) {
            item { AiFirebaseNoticeBanner() }
        }

        // Metadata / Folder card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "/Workshops/${workshop?.folderName ?: "-"}/images/",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ReviewStatusBadge(needsReview = page.needsReview, isVerified = !page.needsReview)
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ConfidenceBadge(score = page.workshopConfidence, label = "الورشة")
                        ConfidenceBadge(score = page.dateConfidence, label = "التاريخ")
                        Text(
                            text = page.pageDate,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val pageCurrency = entries.firstOrNull { it.totalAmount > 0.0 }?.currency ?: "ر.س"
                        Text(
                            text = if (pageTotal > 0.0) "إجمالي الصفحة: ${formatCurrency(pageTotal, pageCurrency)}"
                            else "عدد الأصناف: ${entries.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = onMoveClick) { Text("تغيير المجلد") }
                            OutlinedButton(
                                onClick = onAddRowClick,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("بند")
                            }
                        }
                    }
                }
            }
        }

        if (entries.isNotEmpty()) {
            item {
                LedgerDataTable(
                    entries = entries,
                    showWorkshopColumn = false,
                    showDateColumn = false,
                    showPrices = true,
                    onVerifyOneTap = onVerifyOneTap,
                    onEditClick = onEditClick,
                    onViewImageClick = null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
