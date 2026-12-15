package com.gzesl.masareef.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.PendingAlertEntity
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.domain.IncomeKind
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.components.AddFundsButton
import com.gzesl.masareef.ui.components.BentoMetricTile
import com.gzesl.masareef.ui.components.CockpitHeroCard
import com.gzesl.masareef.ui.components.ExpenseRowCard
import com.gzesl.masareef.ui.components.FuelBudgetCard
import com.gzesl.masareef.ui.components.FuelBudgetDialog
import com.gzesl.masareef.ui.components.IncomingFundsCard
import com.gzesl.masareef.ui.components.IncomingFundsDialog
import com.gzesl.masareef.ui.components.PendingBankAlertBanner
import com.gzesl.masareef.ui.sheets.ExpenseDetailSheet
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.RoseError
import com.gzesl.masareef.ui.theme.SkyContainer
import com.gzesl.masareef.ui.theme.SkyTertiary
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary
import com.gzesl.masareef.ui.viewmodel.CategorySpendUi
import com.gzesl.masareef.ui.viewmodel.MizanUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: MizanUiState,
    onOpenAddExpense: (ExpenseCategory) -> Unit,
    onOpenSmsParser: () -> Unit,
    onOpenReceiptScanner: () -> Unit,
    onNavigateObligations: () -> Unit,
    onNavigateDebts: () -> Unit,
    onDeleteExpense: (Long) -> Unit,
    onChangeExpenseCategory: (ExpenseEntity, ExpenseCategory) -> Unit,
    onAcceptPendingAlert: (PendingAlertEntity) -> Unit,
    onDismissPendingAlert: (Long) -> Unit,
    onSaveFuelBudget: (Double, FuelBudgetMode) -> Unit,
    onAddIncome: (Double, String, IncomeKind) -> Unit,
    onUpdateIncome: (Long, Double, String, IncomeKind) -> Unit,
    onDeleteIncome: (Long) -> Unit,
    onSetIncomeKind: (Long, IncomeKind) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFuelDialog by remember { mutableStateOf(false) }
    var showAddFunds by remember { mutableStateOf(false) }
    var editingIncomeId by remember { mutableStateOf<Long?>(null) }
    var selectedCategoryFilter by remember { mutableStateOf<ExpenseCategory?>(null) }
    var openedExpenseId by remember { mutableStateOf<Long?>(null) }

    val filteredExpenses = remember(uiState.expensesInCycle, selectedCategoryFilter) {
        if (selectedCategoryFilter == null) {
            uiState.expensesInCycle
        } else {
            uiState.expensesInCycle.filter {
                ExpenseCategory.fromNameOrLabel(it.category) == selectedCategoryFilter
            }
        }
    }

    val groupedExpenses = remember(filteredExpenses) {
        groupExpensesByDay(filteredExpenses)
    }

    val unpaidObligationsCount = uiState.obligations.count { !it.isPaid }
    val totalRemainingDebt = uiState.debts.sumOf { it.debt.remainingBalance }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "مصاريف",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "الراتب القادم: ${uiState.cycleInfo.nextPaydayArabic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Text(
                        text = "اليوم ${uiState.cycleInfo.elapsedDays} / ${uiState.cycleInfo.totalDays}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldBright,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item {
            CockpitHeroCard(
                summary = uiState.budgetSummary,
                bankName = uiState.settings.bankName
            )
        }

        item {
            AddFundsButton(onClick = { showAddFunds = true })
        }

        if (uiState.incomesInCycle.isNotEmpty()) {
            item {
                IncomingFundsCard(
                    incomes = uiState.incomesInCycle,
                    onOpen = { income: CycleIncomeEntity -> editingIncomeId = income.id },
                    onSetKind = { income, kind -> onSetIncomeKind(income.id, kind) }
                )
            }
        }

        items(uiState.pendingAlerts, key = { "alert_${it.id}" }) { alert ->
            PendingBankAlertBanner(
                alert = alert,
                onAccept = { onAcceptPendingAlert(alert) },
                onDismiss = { onDismissPendingAlert(alert.id) }
            )
        }

        // 2x2 Bento Insights Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BentoMetricTile(
                        title = "صرف اليوم",
                        value = PaydayCycleEngine.formatSar(uiState.budgetSummary.todayExpenses),
                        subtitle = when {
                            uiState.budgetSummary.isOverspendingToday -> "تجاوزت الحد اليومي"
                            uiState.budgetSummary.todayFuelFromReserve > 0.0 ->
                                "+ ${PaydayCycleEngine.formatSar(uiState.budgetSummary.todayFuelFromReserve)} بنزين من المخصص"
                            else -> "ضمن الحد الآمن"
                        },
                        accent = if (uiState.budgetSummary.isOverspendingToday) RoseError else EmeraldBright,
                        modifier = Modifier.weight(1f)
                    )
                    BentoMetricTile(
                        title = "التزامات متبقية",
                        value = PaydayCycleEngine.formatSar(uiState.budgetSummary.unpaidFixedObligations),
                        subtitle = if (unpaidObligationsCount == 0) "كل الالتزامات مسددة" else "$unpaidObligationsCount بنود بانتظار الدفع",
                        accent = if (unpaidObligationsCount == 0) EmeraldBright else SkyTertiary,
                        onClick = onNavigateObligations,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BentoMetricTile(
                        title = "إجمالي صرف الدورة",
                        value = PaydayCycleEngine.formatSar(uiState.budgetSummary.totalExpensesInCycle),
                        subtitle = "${uiState.expensesInCycle.size} عملية مسجلة",
                        accent = RoseError,
                        modifier = Modifier.weight(1f)
                    )
                    BentoMetricTile(
                        title = "رصيد الديون",
                        value = PaydayCycleEngine.formatSar(totalRemainingDebt),
                        subtitle = "القسط: ${PaydayCycleEngine.formatSar(uiState.budgetSummary.totalActiveDebtInstallments)}",
                        accent = if (totalRemainingDebt <= 0.01) EmeraldBright else AmberSecondary,
                        onClick = onNavigateDebts,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            FuelBudgetCard(
                fuel = uiState.budgetSummary.fuel,
                onEdit = { showFuelDialog = true },
                onAddFuelExpense = { onOpenAddExpense(ExpenseCategory.FUEL_CAR) }
            )
        }

        // 1-Tap Quick-Capture Category Dock + Bank SMS Action
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "تسجيل سريع بلمسة واحدة",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )

                        Surface(
                            color = SkyContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, SkyTertiary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onOpenSmsParser)
                                .testTag("home_sms_parser_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = SkyTertiary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "تحليل رسالة بنكية",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SkyTertiary
                                )
                            }
                        }
                    }

                    Surface(
                        color = EmeraldPrimary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onOpenReceiptScanner)
                            .testTag("home_receipt_scan_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ReceiptLong,
                                contentDescription = null,
                                tint = EmeraldBright,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "مسح فاتورة",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "للدفع الكاش أو أي شراء ما وصلته رسالة",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpenseCategory.entries.forEach { category ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .width(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenAddExpense(category) }
                                    .padding(vertical = 4.dp)
                                    .testTag("quick_cat_${category.name}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(category.accentColor.copy(alpha = 0.14f))
                                        .border(1.dp, category.accentColor.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = category.icon,
                                        contentDescription = category.arabicLabel,
                                        tint = category.accentColor,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = category.arabicLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        if (uiState.categoryBreakdown.isNotEmpty()) {
            item {
                CategoryBreakdownCard(
                    categories = uiState.categoryBreakdown,
                    totalExpenses = uiState.budgetSummary.totalExpensesInCycle
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "سجل المصاريف (${filteredExpenses.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategoryFilter == null,
                        onClick = { selectedCategoryFilter = null },
                        label = { Text("الكل") }
                    )
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryFilter == cat,
                            onClick = {
                                selectedCategoryFilter = if (selectedCategoryFilter == cat) null else cat
                            },
                            label = { Text(cat.arabicLabel) }
                        )
                    }
                }
            }
        }

        if (groupedExpenses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "لا توجد مصاريف مسجلة في هذه القائمة",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "اختر أي تصنيف من الأعلى لتسجيل مصروفك فوراً أو الصق رسالة البنك.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            groupedExpenses.forEach { (dayLabel, dayExpenses) ->
                item(key = "header_$dayLabel") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = dayLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        Text(
                            text = PaydayCycleEngine.formatSar(dayExpenses.sumOf { it.amount }),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                    }
                }
                items(dayExpenses, key = { "exp_${it.id}" }) { expense ->
                    ExpenseRowCard(
                        expense = expense,
                        onClick = { openedExpenseId = expense.id },
                        onDelete = { onDeleteExpense(expense.id) }
                    )
                }
            }
        }
    }

    if (showFuelDialog) {
        FuelBudgetDialog(
            fuel = uiState.budgetSummary.fuel,
            onDismiss = { showFuelDialog = false },
            onSave = onSaveFuelBudget
        )
    }

    if (showAddFunds) {
        IncomingFundsDialog(
            existing = null,
            onDismiss = { showAddFunds = false },
            onSave = onAddIncome
        )
    }

    val editingIncome = editingIncomeId?.let { id -> uiState.incomesInCycle.firstOrNull { it.id == id } }
    if (editingIncome != null) {
        IncomingFundsDialog(
            existing = editingIncome,
            onDismiss = { editingIncomeId = null },
            onSave = { amount, note, kind -> onUpdateIncome(editingIncome.id, amount, note, kind) },
            onDelete = { onDeleteIncome(editingIncome.id) }
        )
    }

    // Look the expense up from live state so a category change shows immediately.
    val openedExpense = openedExpenseId?.let { id -> uiState.expensesInCycle.firstOrNull { it.id == id } }
    if (openedExpense != null) {
        ExpenseDetailSheet(
            expense = openedExpense,
            onDismiss = { openedExpenseId = null },
            onChangeCategory = { cat -> onChangeExpenseCategory(openedExpense, cat) },
            onDelete = {
                openedExpenseId = null
                onDeleteExpense(openedExpense.id)
            }
        )
    }
}

private fun groupExpensesByDay(expenses: List<ExpenseEntity>): List<Pair<String, List<ExpenseEntity>>> {
    if (expenses.isEmpty()) return emptyList()
    val todayCal = Calendar.getInstance()
    val yesterdayCal = (todayCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val dayFmt = SimpleDateFormat("EEEE • d MMM", Locale("ar"))

    return expenses.groupBy { exp ->
        val c = Calendar.getInstance().apply { timeInMillis = exp.timestampMillis }
        when {
            c.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
                c.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) -> "اليوم"
            c.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
                c.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR) -> "أمس"
            else -> dayFmt.format(Date(exp.timestampMillis))
        }
    }.toList()
}

@Composable
private fun CategoryBreakdownCard(
    categories: List<CategorySpendUi>,
    totalExpenses: Double
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.6f))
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
                Text(
                    text = "أعلى تصنيفات الصرف",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = PaydayCycleEngine.formatSar(totalExpenses),
                    style = MaterialTheme.typography.labelLarge,
                    color = TextSecondary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ObsidianSurfaceElevated)
            ) {
                categories.forEach { item ->
                    val weight = item.ratio.coerceAtLeast(0.03f)
                    Box(
                        modifier = Modifier
                            .weight(weight)
                            .height(10.dp)
                            .background(item.category.accentColor)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.take(4).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(item.category.accentColor)
                            )
                            Text(
                                text = item.category.arabicLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = "${PaydayCycleEngine.formatSar(item.totalAmount)} (${(item.ratio * 100).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}
