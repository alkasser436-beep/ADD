package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.WorkshopEntity
import com.example.data.util.ArabicTextNormalizer
import com.example.ui.components.ConfidenceBadge
import com.example.ui.components.EmptyArchiveCard
import com.example.ui.components.LedgerDataTable
import com.example.ui.components.ReviewStatusBadge
import com.example.ui.components.formatCurrency
import com.example.ui.viewmodel.EntryFilterMode

@Composable
fun EntriesTableScreen(
    entries: List<LedgerEntryEntity>,
    workshops: List<WorkshopEntity>,
    searchQuery: String,
    filterMode: EntryFilterMode,
    selectedWorkshopFilterId: Long?,
    onSearchChange: (String) -> Unit,
    onFilterModeChange: (EntryFilterMode) -> Unit,
    onWorkshopFilterChange: (Long?) -> Unit,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onSaveEntry: (LedgerEntryEntity) -> Unit,
    onDeleteEntry: (LedgerEntryEntity) -> Unit,
    onOpenPageReview: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val workshopMap = remember(workshops) { workshops.associateBy { it.id } }
    var editingEntry by remember { mutableStateOf<LedgerEntryEntity?>(null) }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "جداول جميع الورشات",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("ابحث بالورشة، المادة، العدد (عـــ) أو المبلغ...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("entries_search_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = filterMode == EntryFilterMode.ALL,
                    onClick = { onFilterModeChange(EntryFilterMode.ALL) },
                    label = { Text("الكل") },
                    modifier = Modifier.testTag("filter_all")
                )
                FilterChip(
                    selected = filterMode == EntryFilterMode.NEEDS_REVIEW,
                    onClick = { onFilterModeChange(EntryFilterMode.NEEDS_REVIEW) },
                    label = { Text("تحتاج [مراجعة]") },
                    leadingIcon = {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("filter_needs_review")
                )
                FilterChip(
                    selected = filterMode == EntryFilterMode.VERIFIED,
                    onClick = { onFilterModeChange(EntryFilterMode.VERIFIED) },
                    label = { Text("موثّقة") },
                    leadingIcon = {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("filter_verified")
                )
            }

            if (workshops.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = selectedWorkshopFilterId == null,
                        onClick = { onWorkshopFilterChange(null) },
                        label = { Text("كل الورشات") }
                    )
                    workshops.forEach { w ->
                        FilterChip(
                            selected = selectedWorkshopFilterId == w.id,
                            onClick = {
                                onWorkshopFilterChange(if (selectedWorkshopFilterId == w.id) null else w.id)
                            },
                            label = { Text(w.canonicalName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            EmptyArchiveCard(
                title = "لا توجد بنود مطابقة",
                subtitle = "جرّب تغيير البحث أو الفلتر، أو افتح ورشة وأضف صورة من الدفتر."
            )
        } else {
            val workshopNamesById = remember(workshops) {
                workshops.associate { it.id to it.canonicalName }
            }
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    LedgerDataTable(
                        entries = entries,
                        workshopNamesById = workshopNamesById,
                        showWorkshopColumn = true,
                        showDateColumn = true,
                        showPrices = true,
                        onVerifyOneTap = onVerifyOneTap,
                        onEditClick = { editingEntry = it },
                        onViewImageClick = { onOpenPageReview(it.pageId) },
                        modifier = Modifier.fillMaxWidth().widthIn(max = 960.dp)
                    )
                }
                item { Spacer(modifier = Modifier.height(36.dp)) }
            }
        }
    }

    editingEntry?.let { entry ->
        EditEntryDialog(
            entry = entry,
            onDismiss = { editingEntry = null },
            onSave = { updated ->
                onSaveEntry(updated)
                editingEntry = null
            },
            onDelete = {
                onDeleteEntry(entry)
                editingEntry = null
            }
        )
    }
}

@Composable
fun LedgerEntryRowCard(
    entry: LedgerEntryEntity,
    workshopName: String?,
    isPendingReview: Boolean,
    onVerifyOneTap: () -> Unit,
    onEditClick: () -> Unit,
    onViewImageClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val container = if (isPendingReview) {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val border = if (isPendingReview) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = container,
        shadowElevation = if (isPendingReview) 2.dp else 1.dp,
        border = BorderStroke(if (isPendingReview) 1.5.dp else 1.dp, border),
        modifier = modifier.testTag("entry_card_${entry.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (workshopName != null) {
                    Text(
                        text = "$workshopName • ${entry.entryDate}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = "سطر #${entry.rowIndex} • ${entry.entryDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ReviewStatusBadge(needsReview = isPendingReview, isVerified = entry.isManuallyVerified)
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.itemDescription,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    // Bold highlighted badge showing the parsed `عـــ` count!
                    val qtyMissing = entry.quantity.isBlank()
                    Surface(
                        color = if (qtyMissing) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (qtyMissing) "عـــ العدد: غير محدد" else "عـــ العدد: ${entry.quantity}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (qtyMissing) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    if (entry.totalAmount > 0.0) {
                        Text(
                            text = formatCurrency(entry.totalAmount, entry.currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPendingReview) MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.secondary
                        )
                        ConfidenceBadge(score = entry.amountConfidence, label = "ثقة")
                    } else {
                        Text(
                            text = "بدون سعر",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val effectiveConf = minOf(entry.itemConfidence, entry.quantityConfidence)
                        ConfidenceBadge(score = effectiveConf, label = "ثقة")
                    }
                }
            }

            if (isPendingReview && entry.reviewNote.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "⚠ ${entry.reviewNote}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isPendingReview) {
                    Button(
                        onClick = onVerifyOneTap,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("verify_entry_${entry.id}")
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("اعتماد", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onEditClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("edit_entry_${entry.id}")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("تعديل")
                }
                if (onViewImageClick != null) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onViewImageClick,
                        modifier = Modifier.testTag("view_source_page_${entry.id}")
                    ) {
                        Icon(Icons.Outlined.ImageSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("الصورة")
                    }
                }
            }
        }
    }
}

@Composable
fun EditEntryDialog(
    entry: LedgerEntryEntity,
    onDismiss: () -> Unit,
    onSave: (LedgerEntryEntity) -> Unit,
    onDelete: () -> Unit
) {
    var description by remember(entry.id) { mutableStateOf(entry.itemDescription.replace("[مراجعة]", "").trim()) }
    var quantity by remember(entry.id) { mutableStateOf(entry.quantity) }
    var unitPriceText by remember(entry.id) {
        mutableStateOf(if (entry.unitPrice > 0.0) entry.unitPrice.toString() else "")
    }
    var amountText by remember(entry.id) {
        mutableStateOf(if (entry.totalAmount > 0.0) entry.totalAmount.toString() else "")
    }
    var dateText by remember(entry.id) { mutableStateOf(entry.entryDate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تعديل الصف والعدد (عـــ)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("الصنف / المادة (يمكن كتابة عـــ 5)") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_desc_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it },
                        label = { Text("العدد") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = unitPriceText,
                        onValueChange = { unitPriceText = it },
                        label = { Text("الإفرادي") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("الإجمالي (${entry.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("edit_amount_input")
                    )
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("التاريخ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("حذف الصف", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedAin = ArabicTextNormalizer.parseAinQuantityNotation(description)
                    val cleanDesc = parsedAin?.first ?: description.trim()
                    val cleanQty = parsedAin?.second ?: ArabicTextNormalizer.normalizeDigits(quantity.trim())
                    val qtyNum = cleanQty.toDoubleOrNull()
                    val parsedUnit = ArabicTextNormalizer.normalizeDigits(unitPriceText.trim()).toDoubleOrNull() ?: 0.0
                    val rawTotal = ArabicTextNormalizer.normalizeDigits(amountText.trim()).toDoubleOrNull() ?: 0.0
                    val finalTotal = if (rawTotal > 0.0) rawTotal
                    else if (parsedUnit > 0.0 && qtyNum != null) parsedUnit * qtyNum
                    else 0.0
                    val finalUnit = if (parsedUnit > 0.0) parsedUnit else if (qtyNum != null && qtyNum > 0.0 && finalTotal > 0.0) finalTotal / qtyNum else 0.0
                    onSave(
                        entry.copy(
                            itemDescription = cleanDesc.ifBlank { entry.itemDescription },
                            quantity = cleanQty,
                            unitPrice = finalUnit,
                            totalAmount = finalTotal,
                            entryDate = dateText.trim().ifBlank { entry.entryDate },
                            needsReview = false,
                            isManuallyVerified = true,
                            itemConfidence = 100,
                            quantityConfidence = 100,
                            amountConfidence = 100,
                            reviewNote = "تم التعديل والاعتماد يدوياً"
                        )
                    )
                },
                modifier = Modifier.testTag("save_entry_dialog_button")
            ) {
                Text("حفظ واعتماد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
