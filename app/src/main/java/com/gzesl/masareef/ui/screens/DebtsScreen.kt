package com.gzesl.masareef.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.DebtEntity
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.theme.AmberContainer
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldContainer
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.SkyTertiary
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary
import com.gzesl.masareef.ui.viewmodel.DebtItemUi
import com.gzesl.masareef.ui.viewmodel.MizanUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DebtsScreen(
    uiState: MizanUiState,
    onAddDebt: (name: String, totalBalance: Double, monthlyInstallment: Double) -> Unit,
    onUpdateInstallment: (DebtEntity, Double) -> Unit,
    onLogPayment: (DebtEntity, Double, String) -> Unit,
    onDeleteDebt: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var paymentTarget by remember { mutableStateOf<DebtEntity?>(null) }
    var installmentTarget by remember { mutableStateOf<DebtEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val totalInitial = uiState.debts.sumOf { it.debt.initialBalance }.coerceAtLeast(1.0)
    val totalRemaining = uiState.debts.sumOf { it.debt.remainingBalance }
    val totalPaid = (totalInitial - totalRemaining).coerceAtLeast(0.0)
    val totalInstallments = uiState.budgetSummary.totalActiveDebtInstallments
    val overallProgress = if (uiState.debts.isEmpty()) 1f else (totalPaid / totalInitial).toFloat().coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = overallProgress,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "debt_ring"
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
                        text = "خطة التحرر من الديون",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "متابعة الأرصدة ومحاكاة تسريع السداد",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberSecondary),
                    modifier = Modifier.testTag("add_debt_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("إضافة دين")
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, AmberSecondary.copy(alpha = 0.35f))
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
                                color = if (totalRemaining <= 0.01) EmeraldPrimary else AmberSecondary,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${(overallProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (totalRemaining <= 0.01) EmeraldBright else AmberSecondary,
                                fontWeight = FontWeight.Bold
                            )
                            Text("مسدد", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("إجمالي الديون المتبقية", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                        Text(
                            text = PaydayCycleEngine.formatSar(totalRemaining),
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (totalRemaining <= 0.01) EmeraldBright else AmberSecondary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "الأقساط الشهرية النشطة: ${PaydayCycleEngine.formatSar(totalInstallments)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        if (uiState.debts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(36.dp))
                        Text("لا توجد ديون مسجلة حالياً", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                }
            }
        } else {
            items(uiState.debts, key = { "debt_${it.debt.id}" }) { item ->
                DebtTrackerCard(
                    item = item,
                    paydayDay = uiState.settings.paydayDay,
                    onLogPayment = { paymentTarget = item.debt },
                    onEditInstallment = { installmentTarget = item.debt },
                    onApplySimulatedInstallment = { newInst -> onUpdateInstallment(item.debt, newInst) },
                    onDelete = { onDeleteDebt(item.debt.id) }
                )
            }
        }
    }

    paymentTarget?.let { debt ->
        LogDebtPaymentDialog(
            debt = debt,
            onDismiss = { paymentTarget = null },
            onConfirm = { amount, note ->
                onLogPayment(debt, amount, note)
                paymentTarget = null
            }
        )
    }

    installmentTarget?.let { debt ->
        EditInstallmentDialog(
            debt = debt,
            onDismiss = { installmentTarget = null },
            onConfirm = { newInstallment ->
                onUpdateInstallment(debt, newInstallment)
                installmentTarget = null
            }
        )
    }

    if (showAddDialog) {
        AddDebtDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, balance, installment ->
                onAddDebt(name, balance, installment)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun DebtTrackerCard(
    item: DebtItemUi,
    paydayDay: Int,
    onLogPayment: () -> Unit,
    onEditInstallment: () -> Unit,
    onApplySimulatedInstallment: (Double) -> Unit,
    onDelete: () -> Unit
) {
    val debt = item.debt
    val projection = item.projection
    val isPaidOff = debt.remainingBalance <= 0.01
    var showHistory by remember { mutableStateOf(false) }
    var showSimulator by remember { mutableStateOf(false) }

    val maxSim = maxOf(debt.remainingBalance, debt.monthlyInstallment * 2.0, 500.0).toFloat()
    val minSim = minOf(100.0, debt.remainingBalance.coerceAtLeast(100.0)).toFloat()
    var simInstallment by remember(debt.monthlyInstallment) {
        mutableFloatStateOf(debt.monthlyInstallment.toFloat().coerceIn(minSim, maxSim))
    }

    val simulatedProjection = remember(simInstallment, debt.remainingBalance, paydayDay) {
        PaydayCycleEngine.projectDebt(
            debt = debt.copy(monthlyInstallment = simInstallment.toDouble()),
            paydayDay = paydayDay
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(
            1.dp,
            if (isPaidOff) EmeraldPrimary.copy(alpha = 0.5f) else AmberSecondary.copy(alpha = 0.35f)
        )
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = if (isPaidOff) EmeraldBright else AmberSecondary
                    )
                    Text(
                        text = debt.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                }

                Surface(
                    color = if (isPaidOff) EmeraldContainer else AmberContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (isPaidOff) "مسدد" else "${(projection.paidRatio * 100).toInt()}% مسدد",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isPaidOff) EmeraldBright else AmberSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text("الرصيد المتبقي", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(
                        text = PaydayCycleEngine.formatSar(debt.remainingBalance),
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (isPaidOff) EmeraldBright else TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "من أصل ${PaydayCycleEngine.formatSar(debt.initialBalance)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            LinearProgressIndicator(
                progress = { projection.paidRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (isPaidOff) EmeraldPrimary else AmberSecondary,
                trackColor = ObsidianSurfaceElevated,
                strokeCap = StrokeCap.Round
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = TextMuted, modifier = Modifier.size(15.dp))
                    Text(
                        text = if (isPaidOff) "تاريخ السداد: مكتمل" else "التحرر المتوقع: ${projection.projectedPayoffLabel} (${projection.monthsRemaining} شهر)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "القسط الشهري: ${PaydayCycleEngine.formatSar(debt.monthlyInstallment)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isPaidOff) {
                        TextButton(onClick = { showSimulator = !showSimulator }) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = SkyTertiary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("محاكي السداد", color = SkyTertiary)
                        }
                    }
                    TextButton(
                        onClick = onEditInstallment,
                        modifier = Modifier.testTag("edit_installment_${debt.id}")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("تعديل")
                    }
                }
            }

            AnimatedVisibility(visible = showSimulator && !isPaidOff) {
                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SkyTertiary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("محاكي تسريع السداد", style = MaterialTheme.typography.titleSmall, color = SkyTertiary)
                            Text(
                                text = "${PaydayCycleEngine.formatSar(simInstallment.toDouble())} / شهر",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }
                        if (maxSim > minSim) {
                            Slider(
                                value = simInstallment.coerceIn(minSim, maxSim),
                                onValueChange = { raw ->
                                    simInstallment = ((raw / 50f).roundToInt() * 50).toFloat().coerceIn(minSim, maxSim)
                                },
                                valueRange = minSim..maxSim,
                                colors = SliderDefaults.colors(
                                    thumbColor = SkyTertiary,
                                    activeTrackColor = SkyTertiary
                                )
                            )
                        }
                        Text(
                            text = "عند هذا القسط ستنتهي خلال ${simulatedProjection.monthsRemaining} شهر (${simulatedProjection.projectedPayoffLabel})",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldBright
                        )
                        Button(
                            onClick = {
                                onApplySimulatedInstallment(simInstallment.toDouble())
                                showSimulator = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SkyTertiary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("اعتماد هذا القسط")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onLogPayment,
                    enabled = !isPaidOff,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("log_debt_payment_${debt.id}")
                ) {
                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تسجيل دفعة")
                }

                if (item.payments.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showHistory = !showHistory },
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Text("السجل (${item.payments.size})")
                        Icon(
                            imageVector = if (showHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_debt_${debt.id}")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "حذف الدين", tint = TextMuted)
                }
            }

            if (showHistory && item.payments.isNotEmpty()) {
                HorizontalDivider(color = ObsidianOutline)
                val df = SimpleDateFormat("dd MMM yyyy", Locale("ar"))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.payments.take(6).forEach { payment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = df.format(Date(payment.paidAtMillis)) +
                                    if (payment.note.isNotBlank()) " • ${payment.note}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = PaydayCycleEngine.formatSar(payment.amount),
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldBright
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogDebtPaymentDialog(
    debt: DebtEntity,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, note: String) -> Unit
) {
    var amountText by remember {
        mutableStateOf(
            minOf(debt.monthlyInstallment, debt.remainingBalance).toInt().toString()
        )
    }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("تسجيل دفعة سداد — ${debt.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "الرصيد المتبقي الحالي: ${PaydayCycleEngine.formatSar(debt.remainingBalance)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("مبلغ الدفعة (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("ملاحظة (اختياري)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    if (amount != null && amount > 0.0) {
                        onConfirm(amount, note)
                    }
                }
            ) {
                Text("تأكيد السداد")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun EditInstallmentDialog(
    debt: DebtEntity,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var installmentText by remember { mutableStateOf(debt.monthlyInstallment.toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("تعديل القسط الشهري — ${debt.name}") },
        text = {
            OutlinedTextField(
                value = installmentText,
                onValueChange = { installmentText = BankMessageParser.normalizeDigits(it) },
                label = { Text("القسط الشهري (ر.س)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val value = installmentText.toDoubleOrNull()
                    if (value != null && value > 0.0) {
                        onConfirm(value)
                    }
                }
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun AddDebtDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, totalBalance: Double, monthlyInstallment: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var balanceText by remember { mutableStateOf("") }
    var installmentText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("إضافة دين جديد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("اسم الدين / البطاقة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = { balanceText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("الرصيد الإجمالي (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = installmentText,
                    onValueChange = { installmentText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("القسط الشهري (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val balance = balanceText.toDoubleOrNull()
                    val installment = installmentText.toDoubleOrNull()
                    if (name.isNotBlank() && balance != null && balance > 0 && installment != null && installment > 0) {
                        onConfirm(name.trim(), balance, installment)
                    }
                }
            ) {
                Text("إضافة")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
