package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.util.ImageEnhancementParams
import com.example.ui.components.AiFirebaseNoticeBanner
import com.example.ui.viewmodel.ScanProcessingState
import com.example.ui.viewmodel.ScanSession
import kotlin.math.roundToInt

@Composable
fun ScanEnhanceScreen(
    session: ScanSession?,
    scanState: ScanProcessingState,
    isPlaceholderAi: Boolean,
    onUpdateParams: (ImageEnhancementParams) -> Unit,
    onToggleShowOriginal: () -> Unit,
    onProcessAndArchive: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancel)

    if (session == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val params = session.params
    val activeBitmap = if (session.showOriginal) session.originalBitmap else session.enhancedBitmap

    val baseQuarterRotation = (params.rotationDegrees / 90f).roundToInt() * 90f
    val fineDeskew = (params.rotationDegrees - baseQuarterRotation).coerceIn(-15f, 15f)

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Top header bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onCancel, modifier = Modifier.testTag("enhance_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "تحسين الصفحة قبل القراءة",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (session.targetWorkshopName != null) {
                        "الورشة: ${session.targetWorkshopName} • ${if (session.showOriginal) "الأصلية" else "المحسّنة"}"
                    } else {
                        if (session.showOriginal) "عرض: الصورة الأصلية" else "عرض: الصورة المحسّنة"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onToggleShowOriginal,
                modifier = Modifier.testTag("toggle_before_after")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Compare,
                    contentDescription = "مقارنة قبل وبعد",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = { onUpdateParams(ImageEnhancementParams(contrast = 1f, brightness = 0f, rotationDegrees = 0f)) },
                modifier = Modifier.testTag("reset_enhancement")
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = "إعادة ضبط",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Live preview area
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Image(
                bitmap = activeBitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_ledger_page),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            )
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = if (session.showOriginal) "الأصلية" else "المحسّنة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            if (scanState is ScanProcessingState.Extracting || scanState is ScanProcessingState.Enhancing) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(20.dp)
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (scanState is ScanProcessingState.Extracting)
                                    "جارٍ قراءة البيانات وتنظيم المجلد..."
                                else "جارٍ تجهيز الصورة...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Enhancement controls sheet
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isPlaceholderAi) {
                    AiFirebaseNoticeBanner()
                }
                if (scanState is ScanProcessingState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = scanState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // Quick mode toggles & 90° rotation
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = params.blackAndWhite,
                        onClick = { onUpdateParams(params.copy(blackAndWhite = !params.blackAndWhite)) },
                        label = { Text("رمادي") },
                        leadingIcon = { Icon(Icons.Outlined.Contrast, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("toggle_bw_chip")
                    )
                    FilterChip(
                        selected = params.crispThreshold,
                        onClick = {
                            val next = !params.crispThreshold
                            onUpdateParams(
                                params.copy(
                                    crispThreshold = next,
                                    blackAndWhite = if (next) true else params.blackAndWhite,
                                    contrast = if (next) 1.35f else 1.15f
                                )
                            )
                        },
                        label = { Text("أبيض/أسود واضح") },
                        modifier = Modifier.testTag("toggle_crisp_chip")
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = { onUpdateParams(params.copy(rotationDegrees = params.rotationDegrees - 90f)) }) {
                        Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = "تدوير يسار 90°")
                    }
                    IconButton(onClick = { onUpdateParams(params.copy(rotationDegrees = params.rotationDegrees + 90f)) }) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "تدوير يمين 90°")
                    }
                }

                LabeledSlider(
                    label = "التباين (رفع وضوح الحبر)",
                    valueText = "${(params.contrast * 100).roundToInt()}%",
                    value = params.contrast,
                    range = 0.7f..2.1f,
                    onValueChange = { onUpdateParams(params.copy(contrast = it)) }
                )
                val formattedDeskew = if (kotlin.math.abs(fineDeskew) < 0.05f) "0.0°"
                else "${String.format(java.util.Locale.US, "%.1f", fineDeskew)}°"
                LabeledSlider(
                    label = "إزالة الميلان (Deskew)",
                    valueText = formattedDeskew,
                    value = fineDeskew + 15f,
                    range = 0f..30f,
                    onValueChange = { shifted ->
                        val nextFine = (shifted - 15f).coerceIn(-15f, 15f)
                        onUpdateParams(params.copy(rotationDegrees = baseQuarterRotation + nextFine))
                    }
                )
                LabeledSlider(
                    label = "قص حواف الصفحة",
                    valueText = "${(params.cropHorizontalFraction * 100).roundToInt()}%",
                    value = params.cropHorizontalFraction,
                    range = 0f..0.2f,
                    onValueChange = {
                        onUpdateParams(
                            params.copy(
                                cropHorizontalFraction = it,
                                cropVerticalFraction = it
                            )
                        )
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        modifier = Modifier.height(50.dp)
                    ) {
                        Text("إلغاء")
                    }
                    Button(
                        onClick = onProcessAndArchive,
                        enabled = scanState !is ScanProcessingState.Extracting,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("process_and_archive_button")
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("قراءة وأرشفة داخل المجلد")
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
