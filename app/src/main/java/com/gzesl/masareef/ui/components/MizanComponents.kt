package com.gzesl.masareef.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.model.PendingAlertEntity
import com.gzesl.masareef.domain.BudgetSummary
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianBackground
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.RoseContainer
import com.gzesl.masareef.ui.theme.RoseError
import com.gzesl.masareef.ui.theme.SkyContainer
import com.gzesl.masareef.ui.theme.SkyTertiary
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CockpitHeroCard(
    summary: BudgetSummary,
    bankName: String,
    modifier: Modifier = Modifier
) {
    val healthColor by animateColorAsState(
        targetValue = when {
            summary.isCycleDeficit || summary.isOverspendingToday -> RoseError
            summary.safeDailySpend < 45.0 -> AmberSecondary
            else -> EmeraldBright
        },
        label = "cockpit_health"
    )

    val cycleFraction = (summary.cycle.elapsedDays.toFloat() / summary.cycle.totalDays.coerceAtLeast(1).toFloat())
        .coerceIn(0.03f, 1f)
    val animatedCycleFraction by animateFloatAsState(
        targetValue = cycleFraction,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "cycle_arc"
    )

    val todayBurnRatio = (summary.todayExpenses / summary.safeDailySpend.coerceAtLeast(1.0))
        .toFloat()
        .coerceIn(0f, 1f)
    val animatedTodayBurn by animateFloatAsState(
        targetValue = todayBurnRatio,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "today_burn"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, healthColor.copy(alpha = 0.3f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            healthColor.copy(alpha = 0.14f),
                            Color(0xFF0E1724),
                            ObsidianSurface
                        ),
                        center = Offset(300f, 120f),
                        radius = 750f
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                // Top cycle pill & pace indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = ObsidianBackground.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Text(
                            text = if (bankName.isBlank()) summary.cycle.dateRangeArabic else "${summary.cycle.dateRangeArabic} • $bankName",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        color = healthColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = null,
                                tint = healthColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "متبقي ${summary.cycle.remainingDays} يوم",
                                style = MaterialTheme.typography.labelMedium,
                                color = healthColor
                            )
                        }
                    }
                }

                // Interactive Dual-Arc Cockpit Gauge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(210.dp)) {
                        val strokeWidthOuter = 14.dp.toPx()
                        val strokeWidthInner = 8.dp.toPx()
                        val outerInset = strokeWidthOuter / 2f
                        val outerSize = Size(size.width - strokeWidthOuter, size.height - strokeWidthOuter)
                        val innerOffset = 22.dp.toPx()
                        val innerSize = Size(size.width - innerOffset * 2, size.height - innerOffset * 2)

                        // Outer track (240 degree horseshoe)
                        drawArc(
                            color = ObsidianSurfaceElevated,
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = Offset(outerInset, outerInset),
                            size = outerSize,
                            style = Stroke(width = strokeWidthOuter, cap = StrokeCap.Round)
                        )

                        // Outer active arc: Today's spending vs Safe Daily Spend
                        drawArc(
                            brush = Brush.sweepGradient(
                                listOf(EmeraldPrimary, healthColor, healthColor)
                            ),
                            startAngle = 150f,
                            sweepAngle = 240f * (1f - animatedTodayBurn).coerceAtLeast(0.04f),
                            useCenter = false,
                            topLeft = Offset(outerInset, outerInset),
                            size = outerSize,
                            style = Stroke(width = strokeWidthOuter, cap = StrokeCap.Round)
                        )

                        // Inner track: Payday Cycle Progress
                        drawArc(
                            color = ObsidianOutline.copy(alpha = 0.45f),
                            startAngle = 150f,
                            sweepAngle = 240f,
                            useCenter = false,
                            topLeft = Offset(innerOffset, innerOffset),
                            size = innerSize,
                            style = Stroke(width = strokeWidthInner, cap = StrokeCap.Round)
                        )

                        // Inner active arc: Elapsed cycle days
                        drawArc(
                            color = SkyTertiary.copy(alpha = 0.7f),
                            startAngle = 150f,
                            sweepAngle = 240f * animatedCycleFraction,
                            useCenter = false,
                            topLeft = Offset(innerOffset, innerOffset),
                            size = innerSize,
                            style = Stroke(width = strokeWidthInner, cap = StrokeCap.Round)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(top = 10.dp)
                    ) {
                        // Primary figure: what can still be spent today.
                        val overToday = summary.todayRemainingSafe < 0
                        val todayValue = PaydayCycleEngine.formatSar(
                            kotlin.math.abs(summary.todayRemainingSafe),
                            includeCurrency = false
                        )
                        Text(
                            text = if (overToday) "تجاوزت حد اليوم بـ" else "المتبقي لليوم",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = todayValue,
                            style = if (todayValue.length > 7) MaterialTheme.typography.displayMedium else MaterialTheme.typography.displayLarge,
                            color = healthColor,
                            maxLines = 1,
                            modifier = Modifier.testTag("today_remaining_value")
                        )
                        Text(
                            text = "ر.س",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        // Secondary: the daily safe limit, where the free balance used to be.
                        Surface(
                            color = healthColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "الحد اليومي الآمن ${PaydayCycleEngine.formatSar(summary.safeDailySpend)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = healthColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("safe_daily_spend_value")
                            )
                        }
                    }
                }

                // Salary Waterfall Allocation Bar, headed by the free balance left in the cycle
                SalaryWaterfallBar(
                    summary = summary,
                    trailingTestTag = "available_balance_value"
                )

                if (summary.isCycleDeficit) {
                    Surface(
                        color = RoseContainer.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = RoseError,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "المصاريف والالتزامات تتجاوز الراتب بـ ${PaydayCycleEngine.formatSar(-summary.remainingSpendableBalance)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SalaryWaterfallBar(
    summary: BudgetSummary,
    modifier: Modifier = Modifier,
    trailingText: String = "الحر المتبقي: ${PaydayCycleEngine.formatSar(summary.remainingSpendableBalance)}",
    trailingColor: Color = if (summary.remainingSpendableBalance >= 0) EmeraldBright else RoseError,
    trailingTestTag: String = "waterfall_trailing_value"
) {
    // Funds added during the cycle enlarge the bar, so the free segment grows with them.
    val total = (summary.salary + summary.extraIncomeInCycle).coerceAtLeast(1.0)
    val fixedFrac = (summary.totalFixedObligations / total).toFloat().coerceIn(0f, 1f)
    val debtFrac = (summary.totalActiveDebtInstallments / total).toFloat().coerceIn(0f, 1f)
    val fuelFrac = (summary.fuel.reservedFromSalary / total).toFloat().coerceIn(0f, 1f)
    val expenseFrac = (summary.expensesChargedToBalance / total).toFloat().coerceIn(0f, 1f)
    val freeFrac = (1f - fixedFrac - debtFrac - fuelFrac - expenseFrac).coerceAtLeast(0f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (summary.extraIncomeInCycle > 0.0) {
                    "الراتب + إضافات (${PaydayCycleEngine.formatSar(summary.salary + summary.extraIncomeInCycle)})"
                } else {
                    "توزيع الراتب (${PaydayCycleEngine.formatSar(summary.salary)})"
                },
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = trailingColor,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.testTag(trailingTestTag)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(50))
                .background(ObsidianSurfaceElevated),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (fixedFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(fixedFrac)
                        .height(10.dp)
                        .background(SkyTertiary)
                )
            }
            if (debtFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(debtFrac)
                        .height(10.dp)
                        .background(AmberSecondary)
                )
            }
            if (fuelFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(fuelFrac)
                        .height(10.dp)
                        .background(ExpenseCategory.FUEL_CAR.accentColor.copy(alpha = 0.55f))
                )
            }
            if (expenseFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(expenseFrac)
                        .height(10.dp)
                        .background(RoseError)
                )
            }
            if (freeFrac > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(freeFrac)
                        .height(10.dp)
                        .background(EmeraldPrimary)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            WaterfallLegendDot("التزامات", SkyTertiary)
            WaterfallLegendDot("ديون", AmberSecondary)
            if (fuelFrac > 0.01f) {
                WaterfallLegendDot("بنزين", ExpenseCategory.FUEL_CAR.accentColor.copy(alpha = 0.55f))
            }
            WaterfallLegendDot("مصروف", RoseError)
            WaterfallLegendDot("متبقي", EmeraldPrimary)
        }
    }
}

@Composable
private fun WaterfallLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
    }
}

@Composable
fun BentoMetricTile(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExpenseRowCard(
    expense: ExpenseEntity,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val category = ExpenseCategory.fromNameOrLabel(expense.category)
    val timeFormatter = SimpleDateFormat("hh:mm a", Locale("ar"))
    val timeText = timeFormatter.format(Date(expense.timestampMillis))

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("expense_row_${expense.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(category.accentColor.copy(alpha = 0.14f))
                    .border(1.dp, category.accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = category.arabicLabel,
                    tint = category.accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = expense.merchant.ifBlank { category.arabicLabel },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = category.arabicLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = category.accentColor
                    )
                    Text(text = "•", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    if (expense.source != "MANUAL") {
                        Surface(
                            color = SkyContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = when {
                                    expense.source == "RECEIPT" -> "فاتورة ›"
                                    expense.source == "NOTIFICATION" && expense.sourcePackage?.startsWith("sms:") != true -> "إشعار ›"
                                    else -> "رسالة ›"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyTertiary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                if (expense.note.isNotBlank()) {
                    Text(
                        text = expense.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "-${PaydayCycleEngine.formatSar(expense.amount)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = RoseError,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("delete_expense_${expense.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف المصروف",
                        tint = TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PendingBankAlertBanner(
    alert: PendingAlertEntity,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val category = ExpenseCategory.fromNameOrLabel(alert.suggestedCategory)
    var showMessage by remember(alert.id) { mutableStateOf(false) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SkyContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, SkyTertiary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = SkyTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "تم التقاط رسالة بنكية",
                    style = MaterialTheme.typography.titleSmall,
                    color = SkyTertiary
                )
            }
            Text(
                text = "${alert.parsedMerchant} • ${PaydayCycleEngine.formatSar(alert.parsedAmount)} (${category.arabicLabel})",
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(
                onClick = { showMessage = !showMessage },
                modifier = Modifier.testTag("toggle_alert_message_${alert.id}")
            ) {
                Text(if (showMessage) "إخفاء الرسالة" else "عرض محتوى الرسالة", color = SkyTertiary)
            }
            if (showMessage) {
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = listOf(alert.title, alert.rawText)
                            .filter { it.isNotBlank() }
                            .distinct()
                            .joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_alert_${alert.id}")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("اعتماد")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.testTag("dismiss_alert_${alert.id}")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("تجاهل")
                }
            }
        }
    }
}
