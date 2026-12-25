package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.LedgerEntryEntity
import java.util.Locale

private val COL_INDEX = 40.dp
private val COL_WORKSHOP = 114.dp
private val COL_ITEM = 192.dp
private val COL_QTY = 78.dp
private val COL_UNIT_PRICE = 84.dp
private val COL_TOTAL = 100.dp
private val COL_DATE = 96.dp
private val COL_STATUS = 80.dp

private fun formatNumberCompact(value: Double): String {
    return if (value % 1.0 == 0.0) String.format(Locale.US, "%,.0f", value)
    else String.format(Locale.US, "%,.2f", value)
}

/**
 * Structured RTL spreadsheet-style data table for ledger entries.
 * Uses a single shared horizontal scroll container so header, data rows,
 * and totals footer columns remain locked in exact vertical alignment.
 */
@Composable
fun LedgerDataTable(
    entries: List<LedgerEntryEntity>,
    workshopNamesById: Map<Long, String> = emptyMap(),
    showWorkshopColumn: Boolean = false,
    showDateColumn: Boolean = true,
    showPrices: Boolean = true,
    onVerifyOneTap: (LedgerEntryEntity) -> Unit,
    onEditClick: (LedgerEntryEntity) -> Unit,
    onViewImageClick: ((LedgerEntryEntity) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val hasAnyPrice = remember(entries, showPrices) {
        showPrices && entries.any { it.unitPrice > 0.0 || it.totalAmount > 0.0 }
    }
    val actionColWidth = if (onViewImageClick != null) 144.dp else 96.dp

    val totalQuantity = remember(entries) {
        var sum = 0.0
        var hasNumeric = false
        for (e in entries) {
            val q = e.quantity.trim().toDoubleOrNull()
            if (q != null) {
                sum += q
                hasNumeric = true
            }
        }
        if (hasNumeric) formatNumberCompact(sum) else "—"
    }

    val totalsByCurrency = remember(entries, hasAnyPrice) {
        if (!hasAnyPrice) emptyMap()
        else entries
            .filter { it.totalAmount > 0.0 }
            .groupBy { it.currency.ifBlank { "ر.س" } }
            .mapValues { (_, list) -> list.sumOf { it.totalAmount } }
    }

    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Swipe,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "اسحب الجدول أفقياً لعرض جميع الأعمدة • اضغط على أي صف للتعديل",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ledger_data_table")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            ) {
                // Header row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(IntrinsicSize.Min)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    HeaderCell("#", COL_INDEX, TextAlign.Center)
                    VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                    if (showWorkshopColumn) {
                        HeaderCell("الورشة", COL_WORKSHOP)
                        VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                    }
                    HeaderCell("الصنف / المادة", COL_ITEM)
                    VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                    HeaderCell("العدد", COL_QTY, TextAlign.Center)
                    if (hasAnyPrice) {
                        VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                        HeaderCell("الإفرادي", COL_UNIT_PRICE, TextAlign.Center)
                        VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                        HeaderCell("الإجمالي", COL_TOTAL, TextAlign.Center)
                    }
                    if (showDateColumn) {
                        VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                        HeaderCell("التاريخ", COL_DATE, TextAlign.Center)
                    }
                    VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                    HeaderCell("الحالة", COL_STATUS, TextAlign.Center)
                    VerticalGridLine(MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.25f))
                    HeaderCell("إجراء", actionColWidth, TextAlign.Center)
                }

                // Data rows
                entries.forEachIndexed { idx, entry ->
                    val isPending = entry.needsReview && !entry.isManuallyVerified
                    val rowBg = when {
                        isPending -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                        idx % 2 == 0 -> MaterialTheme.colorScheme.surfaceContainerLowest
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }

                    HorizontalDivider(color = dividerColor, thickness = 1.dp)

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .height(IntrinsicSize.Min)
                            .background(rowBg)
                            .clickable { onEditClick(entry) }
                            .testTag("table_row_${entry.id}")
                    ) {
                        // Index
                        BodyCell(COL_INDEX, Alignment.Center) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        VerticalGridLine(dividerColor)

                        // Optional workshop
                        if (showWorkshopColumn) {
                            BodyCell(COL_WORKSHOP, Alignment.CenterStart) {
                                Text(
                                    text = workshopNamesById[entry.workshopId] ?: "—",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            VerticalGridLine(dividerColor)
                        }

                        // Item description (+ warning note if pending)
                        BodyCell(COL_ITEM, Alignment.CenterStart) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = entry.itemDescription,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isPending && entry.reviewNote.isNotBlank()) {
                                    Text(
                                        text = "⚠ ${entry.reviewNote}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        VerticalGridLine(dividerColor)

                        // Quantity (عـــ)
                        val qtyMissing = entry.quantity.isBlank()
                        BodyCell(COL_QTY, Alignment.Center) {
                            Surface(
                                color = if (qtyMissing) MaterialTheme.colorScheme.errorContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (qtyMissing) "غير محدد" else entry.quantity,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (qtyMissing) MaterialTheme.colorScheme.onErrorContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (hasAnyPrice) {
                            VerticalGridLine(dividerColor)
                            BodyCell(COL_UNIT_PRICE, Alignment.Center) {
                                Text(
                                    text = if (entry.unitPrice > 0.0) formatNumberCompact(entry.unitPrice) else "—",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (entry.unitPrice > 0.0) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                            VerticalGridLine(dividerColor)
                            BodyCell(COL_TOTAL, Alignment.Center) {
                                Text(
                                    text = if (entry.totalAmount > 0.0) {
                                        "${formatNumberCompact(entry.totalAmount)} ${entry.currency}"
                                    } else "—",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.totalAmount > 0.0) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }

                        if (showDateColumn) {
                            VerticalGridLine(dividerColor)
                            BodyCell(COL_DATE, Alignment.Center) {
                                Text(
                                    text = entry.entryDate,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }

                        VerticalGridLine(dividerColor)
                        BodyCell(COL_STATUS, Alignment.Center) {
                            ReviewStatusBadge(
                                needsReview = isPending,
                                isVerified = entry.isManuallyVerified
                            )
                        }

                        VerticalGridLine(dividerColor)
                        // Actions with full 48.dp touch targets
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.width(actionColWidth)
                        ) {
                            if (isPending) {
                                IconButton(
                                    onClick = { onVerifyOneTap(entry) },
                                    modifier = Modifier.testTag("verify_entry_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = "اعتماد البند",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onEditClick(entry) },
                                modifier = Modifier.testTag("edit_entry_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "تعديل البند",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (onViewImageClick != null) {
                                IconButton(
                                    onClick = { onViewImageClick(entry) },
                                    modifier = Modifier.testTag("view_source_page_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ImageSearch,
                                        contentDescription = "عرض الصورة الأصلية",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Totals Footer Row
                if (entries.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.primary, thickness = 1.5.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .height(IntrinsicSize.Min)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        BodyCell(COL_INDEX, Alignment.Center) {
                            Text(
                                text = "∑",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        VerticalGridLine(dividerColor)
                        if (showWorkshopColumn) {
                            BodyCell(COL_WORKSHOP, Alignment.CenterStart) {
                                Text(
                                    text = "",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            VerticalGridLine(dividerColor)
                        }
                        BodyCell(COL_ITEM, Alignment.CenterStart) {
                            Text(
                                text = "الإجمالي (${entries.size} أصناف)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        VerticalGridLine(dividerColor)
                        BodyCell(COL_QTY, Alignment.Center) {
                            Text(
                                text = totalQuantity,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (hasAnyPrice) {
                            VerticalGridLine(dividerColor)
                            BodyCell(COL_UNIT_PRICE, Alignment.Center) {
                                Text(
                                    text = "—",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            VerticalGridLine(dividerColor)
                            BodyCell(COL_TOTAL, Alignment.Center) {
                                val summaryText = if (totalsByCurrency.isEmpty()) "—"
                                else totalsByCurrency.entries.joinToString("\n") { (cur, sum) ->
                                    "${formatNumberCompact(sum)} $cur"
                                }
                                Text(
                                    text = summaryText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        if (showDateColumn) {
                            VerticalGridLine(dividerColor)
                            Spacer(modifier = Modifier.width(COL_DATE))
                        }
                        VerticalGridLine(dividerColor)
                        Spacer(modifier = Modifier.width(COL_STATUS))
                        VerticalGridLine(dividerColor)
                        Spacer(modifier = Modifier.width(actionColWidth))
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCell(
    text: String,
    width: Dp,
    textAlign: TextAlign = TextAlign.Start
) {
    Box(
        contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 8.dp, vertical = 12.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            textAlign = textAlign,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BodyCell(
    width: Dp,
    contentAlignment: Alignment,
    content: @Composable () -> Unit
) {
    Box(
        contentAlignment = contentAlignment,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        content()
    }
}

@Composable
private fun VerticalGridLine(color: Color) {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(color)
    )
}
