package com.gzesl.masareef.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.domain.FuelBudgetStatus
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.RoseError
import com.gzesl.masareef.ui.theme.SkyTertiary
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary

/** Home-screen card: fuel spent vs. the monthly fuel allowance for the current payday cycle. */
@Composable
fun FuelBudgetCard(
    fuel: FuelBudgetStatus,
    onEdit: () -> Unit,
    onAddFuelExpense: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when {
        fuel.isOverBudget -> RoseError
        fuel.usedRatio >= 0.8f -> AmberSecondary
        else -> SkyTertiary
    }
    val animatedRatio by animateFloatAsState(
        targetValue = fuel.usedRatio,
        animationSpec = tween(durationMillis = 550),
        label = "fuel_ratio"
    )

    Card(
        onClick = onEdit,
        modifier = modifier
            .fillMaxWidth()
            .testTag("fuel_budget_card"),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(SkyTertiary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.LocalGasStation, contentDescription = null, tint = SkyTertiary, modifier = Modifier.size(20.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                ) {
                    Text("خانة البنزين", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text(
                        text = if (fuel.isEnabled) {
                            "${PaydayCycleEngine.formatSar(fuel.monthlyBudget)} شهرياً • ${fuel.mode.arabicLabel}"
                        } else {
                            "حدّد مبلغ البنزين الشهري لمتابعته"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                IconButton(onClick = onAddFuelExpense, modifier = Modifier.testTag("fuel_add_expense_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "تسجيل تعبئة بنزين", tint = SkyTertiary)
                }
                IconButton(onClick = onEdit, modifier = Modifier.testTag("fuel_edit_button")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "تعديل مخصص البنزين", tint = TextSecondary)
                }
            }

            if (fuel.isEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianSurfaceElevated)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedRatio)
                            .height(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accent)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "صرفت ${PaydayCycleEngine.formatSar(fuel.spent)} (${fuel.purchaseCount} عملية)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = if (fuel.isOverBudget) {
                            "تجاوزت بـ ${PaydayCycleEngine.formatSar(fuel.overspent)}"
                        } else {
                            "المتبقي ${PaydayCycleEngine.formatSar(fuel.remaining)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (fuel.isOverBudget) RoseError else EmeraldBright,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("fuel_remaining_text")
                    )
                }
                if (fuel.mode == FuelBudgetMode.RESERVE && fuel.isOverBudget) {
                    Text(
                        text = "الزيادة (${PaydayCycleEngine.formatSar(fuel.overspent)}) خُصمت من المتبقي للصرف.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            } else if (fuel.spent > 0.0) {
                Text(
                    text = "صرف البنزين في هذه الدورة: ${PaydayCycleEngine.formatSar(fuel.spent)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

/** Monthly fuel amount + how it is applied. Used in Settings and in the home-screen dialog. */
@Composable
fun FuelBudgetForm(
    initialAmount: Double,
    initialMode: FuelBudgetMode,
    onSave: (Double, FuelBudgetMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var amountText by remember(initialAmount) {
        mutableStateOf(if (initialAmount > 0.0) PaydayCycleEngine.formatSar(initialAmount, includeCurrency = false).replace(",", "") else "")
    }
    var mode by remember(initialMode) { mutableStateOf(initialMode) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = amountText,
            onValueChange = { amountText = BankMessageParser.normalizeDigits(it) },
            label = { Text("مبلغ البنزين الشهري (ر.س)") },
            placeholder = { Text("مثال: 100 — اتركه فارغاً للإيقاف") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("fuel_amount_field")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(100.0, 200.0, 300.0, 400.0).forEach { preset ->
                FilterChip(
                    selected = amountText.toDoubleOrNull() == preset,
                    onClick = { amountText = preset.toInt().toString() },
                    label = { Text(preset.toInt().toString()) }
                )
            }
        }
        Text("طريقة احتساب المبلغ", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        FuelBudgetMode.entries.forEach { option ->
            FilterChip(
                selected = mode == option,
                onClick = { mode = option },
                label = {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(option.arabicLabel, fontWeight = FontWeight.SemiBold)
                        Text(option.arabicDescription, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SkyTertiary.copy(alpha = 0.18f),
                    selectedLabelColor = TextPrimary
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = mode == option,
                    borderColor = ObsidianOutline,
                    selectedBorderColor = SkyTertiary.copy(alpha = 0.6f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fuel_mode_${option.name}")
            )
        }
        Button(
            onClick = { onSave(amountText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0, mode) },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_fuel_budget_button")
        ) {
            Text("حفظ مخصص البنزين")
        }
    }
}

@Composable
fun FuelBudgetDialog(
    fuel: FuelBudgetStatus,
    onDismiss: () -> Unit,
    onSave: (Double, FuelBudgetMode) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("خانة البنزين الشهرية") },
        text = {
            FuelBudgetForm(
                initialAmount = fuel.monthlyBudget,
                initialMode = fuel.mode,
                onSave = { amount, mode ->
                    onSave(amount, mode)
                    onDismiss()
                }
            )
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
