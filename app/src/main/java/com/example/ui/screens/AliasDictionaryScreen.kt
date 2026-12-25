package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.WorkshopAliasEntity
import com.example.data.local.WorkshopEntity
import com.example.data.repository.WorkshopMatch
import com.example.ui.components.ConfidenceBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AliasDictionaryScreen(
    workshops: List<WorkshopEntity>,
    aliases: List<WorkshopAliasEntity>,
    onAddAlias: (Long, String) -> Unit,
    onDeleteAlias: (WorkshopAliasEntity) -> Unit,
    onTestFuzzyMatch: suspend (String) -> WorkshopMatch,
    modifier: Modifier = Modifier
) {
    var testQuery by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<WorkshopMatch?>(null) }
    var addAliasForWorkshop by remember { mutableStateOf<WorkshopEntity?>(null) }

    LaunchedEffect(testQuery, workshops, aliases) {
        testResult = if (testQuery.isBlank()) null else onTestFuzzyMatch(testQuery)
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)) {
                Text(
                    text = "قاموس أسماء الورشات",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "يربط التهجئات المختلفة (مثل: ورشة أبو أحمد / ورشه ابو احمد / Abu Ahmad) بمجلد واحد تلقائياً لتجنب تكرار المجلدات.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Interactive Fuzzy Match Tester
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Spellcheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختبار المطابقة الذكية (Fuzzy Matching)", style = MaterialTheme.typography.titleSmall)
                    }
                    OutlinedTextField(
                        value = testQuery,
                        onValueChange = { testQuery = it },
                        placeholder = { Text("اكتب تهجئة مختلفة مثل: ورشه ابو احمد أو Al-Noor") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("fuzzy_test_input")
                    )
                    testResult?.let { match ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (match.workshop != null) {
                                            "تطابق مع: ${match.workshop.canonicalName}"
                                        } else {
                                            "لا يوجد تطابق كافٍ — سيُنشأ مجلد جديد"
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    val methodLabel = when (match.matchedBy) {
                                        "alias" -> "عبر قاموس المرادفات"
                                        "exact" -> "تطابق تام بعد التوحيد الإملائي"
                                        "fuzzy" -> "تشابه إملائي (Levenshtein)"
                                        else -> "اسم جديد"
                                    }
                                    Text(
                                        text = methodLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ConfidenceBadge(score = match.score, label = "تشابه")
                            }
                        }
                    }
                }
            }
        }

        // Canonical workshops & their aliases
        items(workshops, key = { it.id }) { workshop ->
            val wAliases = aliases.filter { it.workshopId == workshop.id }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().widthIn(max = 840.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(workshop.canonicalName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "/Workshops/${workshop.folderName}/images/",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { addAliasForWorkshop = workshop },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("add_alias_btn_${workshop.id}")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("مرادف")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    if (wAliases.isEmpty()) {
                        Text(
                            text = "لا توجد مرادفات مسجّلة بعد — أضف التهجئات المتكررة لتوحيدها.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            wAliases.forEach { alias ->
                                InputChip(
                                    selected = false,
                                    onClick = {},
                                    label = { Text(alias.aliasText) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { onDeleteAlias(alias) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "حذف المرادف",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }

    addAliasForWorkshop?.let { workshop ->
        var aliasText by remember(workshop.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addAliasForWorkshop = null },
            title = { Text("إضافة مرادف لـ ${workshop.canonicalName}") },
            text = {
                OutlinedTextField(
                    value = aliasText,
                    onValueChange = { aliasText = it },
                    label = { Text("التهجئة البديلة أو الاسم بالإنجليزية") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_alias_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (aliasText.isNotBlank()) {
                            onAddAlias(workshop.id, aliasText)
                            addAliasForWorkshop = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_alias")
                ) {
                    Text("إضافة")
                }
            },
            dismissButton = {
                TextButton(onClick = { addAliasForWorkshop = null }) { Text("إلغاء") }
            }
        )
    }
}
