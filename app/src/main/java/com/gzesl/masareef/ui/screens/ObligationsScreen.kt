package com.gzesl.masareef.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldContainer
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary
import com.gzesl.masareef.ui.viewmodel.MizanUiState
import com.gzesl.masareef.ui.viewmodel.ObligationItemUi
import kotlin.math.roundToInt

@Composable
fun ObligationsScreen(
    uiState: MizanUiState,
    onTogglePaid: (ObligationItemUi) -> Unit,
    onUpdateAmount: (ObligationItemUi, Double, Boolean) -> Unit,
    onAddObligation: (name: String, amount: Double, minRange: Double?, maxRange: Double?) -> Unit,
    onDeleteObligation: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingItem by remember { mutableStateOf<ObligationItemUi?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val summary = uiState.budgetSummary
    val totalCount = uiState.obligations.size
    val paidCount = uiState.obligations.count { it.isPaid }
    val paidRatio = if (summary.totalFixedObligations > 0) {
        (summary.paidFixedObligations / summary.totalFixedObligations).toFloat().coerceIn(0f, 1f)
    } else 0f
    val animatedRing by animateFloatAsState(
        targetValue = paidRatio,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "ob_ring"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "الالتزامات الشهرية",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "دورة ${uiState.cycleInfo.dateRangeArabic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.testTag("add_obligation_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة بند")
                }
            }
        }

        // Cycle Completion Ring Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier.size(86.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(86.dp)) {
                            val stroke = 9.dp.toPx()
                            drawArc(
                                color = ObsidianSurfaceElevated,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = EmeraldPrimary,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedRing,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$paidCount/$totalCount",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldBright,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "مدفوع",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("الإجمالي المخصص", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                text = PaydayCycleEngine.formatSar(summary.totalFixedObligations),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تم سداده", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                text = PaydayCycleEngine.formatSar(summary.paidFixedObligations),
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldBright
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("متبقي للدفع", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                text = PaydayCycleEngine.formatSar(summary.unpaidFixedObligations),
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberSecondary
                            )
                        }
                    }
                }
            }
        }

        items(uiState.obligations, key = { "ob_${it.obligation.id}" }) { item ->
            ObligationEnvelopeCard(
                item = item,
                onTogglePaid = { onTogglePaid(item) },
                onQuickRangeApply = { newAmount -> onUpdateAmount(item, newAmount, false) },
                onEditAmount = { editingItem = item },
                onDelete = { onDeleteObligation(item.obligation.id) }
            )
        }
    }

    editingItem?.let { target ->
        EditObligationAmountDialog(
            item = target,
            onDismiss = { editingItem = null },
            onConfirm = { newAmount, saveAsDefault ->
                onUpdateAmount(target, newAmount, saveAsDefault)
                editingItem = null
            }
        )
    }

    if (showAddDialog) {
        AddObligationDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, amount, minR, maxR ->
                onAddObligation(name, amount, minR, maxR)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ObligationEnvelopeCard(
    item: ObligationItemUi,
    onTogglePaid: () -> Unit,
    onQuickRangeApply: (Double) -> Unit,
    onEditAmount: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (item.isPaid) EmeraldPrimary.copy(alpha = 0.5f) else ObsidianOutline,
        label = "ob_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (item.isPaid) EmeraldContainer.copy(alpha = 0.25f) else ObsidianSurface,
        label = "ob_bg"
    )

    val hasRange = item.obligation.minRangeAmount != null &&
        item.obligation.maxRangeAmount != null &&
        item.obligation.maxRangeAmount > item.obligation.minRangeAmount

    var showQuickSlider by remember { mutableStateOf(false) }
    var sliderValue by remember(item.cycleAmount) { mutableFloatStateOf(item.cycleAmount.toFloat()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.obligation.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (item.isPaid) TextSecondary else TextPrimary,
                        textDecoration = if (item.isPaid) TextDecoration.LineThrough else TextDecoration.None
                    )
                    if (hasRange) {
                        Text(
                            text = "نطاق متغير: ${PaydayCycleEngine.formatSar(item.obligation.minRangeAmount!!, false)} – ${PaydayCycleEngine.formatSar(item.obligation.maxRangeAmount!!)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberSecondary
                        )
                    }
                }

                Surface(
                    color = if (item.isPaid) EmeraldContainer else ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = PaydayCycleEngine.formatSar(item.cycleAmount),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (item.isPaid) EmeraldBright else TextPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isPaid) {
                    Button(
                        onClick = onTogglePaid,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_obligation_${item.obligation.id}")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تم الدفع")
                    }
                } else {
                    OutlinedButton(
                        onClick = onTogglePaid,
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("toggle_obligation_${item.obligation.id}")
                    ) {
                        Icon(
                            Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("تحديد كـ تم الدفع", color = EmeraldBright)
                    }
                }

                if (hasRange) {
                    OutlinedButton(
                        onClick = { showQuickSlider = !showQuickSlider },
                        border = BorderStroke(1.dp, AmberSecondary.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "ضبط سريع", tint = AmberSecondary, modifier = Modifier.size(18.dp))
                    }
                }

                OutlinedButton(
                    onClick = onEditAmount,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.testTag("edit_obligation_${item.obligation.id}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "تعديل المبلغ", modifier = Modifier.size(18.dp))
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_obligation_${item.obligation.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف الالتزام",
                        tint = TextMuted
                    )
                }
            }

            AnimatedVisibility(visible = showQuickSlider && hasRange) {
                val minR = item.obligation.minRangeAmount ?: 0.0
                val maxR = item.obligation.maxRangeAmount ?: minR
                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("ضبط مبلغ هذا الشهر", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Text(
                                text = PaydayCycleEngine.formatSar(sliderValue.toDouble()),
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberSecondary
                            )
                        }
                        Slider(
                            value = sliderValue.coerceIn(minR.toFloat(), maxR.toFloat()),
                            onValueChange = { raw ->
                                sliderValue = ((raw / 50f).roundToInt() * 50).toFloat()
                            },
                            valueRange = minR.toFloat()..maxR.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = AmberSecondary,
                                activeTrackColor = AmberSecondary
                            )
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rangePresets(minR, maxR).forEach { preset ->
                                SuggestionChip(
                                    onClick = {
                                        sliderValue = preset.toFloat()
                                        onQuickRangeApply(preset.toDouble())
                                    },
                                    label = { Text("$preset") }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                onQuickRangeApply(sliderValue.toDouble())
                                showQuickSlider = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AmberSecondary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("اعتماد ${PaydayCycleEngine.formatSar(sliderValue.toDouble())}")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditObligationAmountDialog(
    item: ObligationItemUi,
    onDismiss: () -> Unit,
    onConfirm: (Double, Boolean) -> Unit
) {
    var amountText by remember { mutableStateOf(item.cycleAmount.toInt().toString()) }
    var saveAsDefault by remember { mutableStateOf(false) }

    val minR = item.obligation.minRangeAmount
    val maxR = item.obligation.maxRangeAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("تعديل مبلغ ${item.obligation.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("المبلغ لهذه الدورة (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (minR != null && maxR != null && maxR > minR) {
                    val currentSlider = (amountText.toFloatOrNull() ?: item.cycleAmount.toFloat())
                        .coerceIn(minR.toFloat(), maxR.toFloat())
                    Slider(
                        value = currentSlider,
                        onValueChange = { value ->
                            val rounded = ((value / 50f).roundToInt() * 50)
                            amountText = rounded.toString()
                        },
                        valueRange = minR.toFloat()..maxR.toFloat()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rangePresets(minR, maxR).forEach { preset ->
                            SuggestionChip(
                                onClick = { amountText = preset.toString() },
                                label = { Text("$preset") }
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = saveAsDefault,
                        onCheckedChange = { saveAsDefault = it }
                    )
                    Text(
                        text = "حفظ كقيمة افتراضية للدورات القادمة",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = amountText.toDoubleOrNull()
                    if (parsed != null && parsed >= 0.0) {
                        onConfirm(parsed, saveAsDefault)
                    }
                }
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

@Composable
private fun AddObligationDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, amount: Double, minRange: Double?, maxRange: Double?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("إضافة التزام شهري جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الالتزام") },
                    placeholder = { Text("مثال: اشتراك الإنترنت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("المبلغ الشهري (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    if (name.isNotBlank() && amount != null && amount > 0.0) {
                        onConfirm(name.trim(), amount, null, null)
                    }
                }
            ) {
                Text("إضافة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}

/** Five evenly spaced amounts across an obligation's range, rounded to 50. */
private fun rangePresets(min: Double, max: Double): List<Int> {
    if (max <= min) return listOf(min.roundToInt())
    return (0..4).map { i ->
        val v = min + (max - min) * i / 4.0
        ((v / 50.0).roundToInt() * 50)
    }.distinct()
}
