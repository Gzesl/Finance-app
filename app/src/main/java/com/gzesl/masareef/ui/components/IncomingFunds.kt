package com.gzesl.masareef.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.CycleIncomeEntity
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.IncomeKind
import com.gzesl.masareef.domain.PaydayCycleEngine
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Quick sources offered when recording received money. */
val INCOMING_FUNDS_SOURCES = listOf("تحويل", "هدية", "سلفة", "تعويض")

/** Prominent dashboard action that opens the "جاتني فلوس" dialog. */
@Composable
fun AddFundsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = EmeraldPrimary.copy(alpha = 0.16f),
            contentColor = EmeraldBright
        ),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("add_funds_button")
    ) {
        Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(
            text = "  جاتني فلوس — إضافة رصيد",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}

/** Colour that marks each kind of received money. */
fun incomeKindColor(kind: IncomeKind): Color = when (kind) {
    IncomeKind.EXTRA -> EmeraldPrimary
    IncomeKind.PER_DIEM -> SkyTertiary
    IncomeKind.SALARY -> TextMuted
}

/**
 * Money received this cycle, split into extra money and الانتدابات (salary credits are listed but
 * never added again). Each entry has a one-tap button to move it between the buckets; tapping the
 * entry itself opens it for editing.
 */
@Composable
fun IncomingFundsCard(
    incomes: List<CycleIncomeEntity>,
    onOpen: (CycleIncomeEntity) -> Unit,
    onSetKind: (CycleIncomeEntity, IncomeKind) -> Unit,
    modifier: Modifier = Modifier
) {
    if (incomes.isEmpty()) return
    fun sumOf(kind: IncomeKind) = incomes.filter { IncomeKind.fromName(it.kind) == kind }.sumOf { it.amount }
    val extra = sumOf(IncomeKind.EXTRA)
    val perDiem = sumOf(IncomeKind.PER_DIEM)
    val salary = sumOf(IncomeKind.SALARY)
    Card(
        modifier = modifier.fillMaxWidth().testTag("incoming_funds_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Savings, contentDescription = null, tint = EmeraldBright)
                Text(
                    text = "فلوس جاتني هالدورة",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "+${PaydayCycleEngine.formatSar(extra + perDiem)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldBright,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("incoming_funds_total")
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BucketPill("إضافي", extra, IncomeKind.EXTRA, "bucket_extra_total")
                BucketPill("الانتدابات", perDiem, IncomeKind.PER_DIEM, "bucket_per_diem_total")
                if (salary > 0.0) BucketPill("راتب (لا يُضاف)", salary, IncomeKind.SALARY, "bucket_salary_total")
            }
            Text(
                text = "الإضافي والانتدابات تُضاف إلى الحر المتبقي فقط ولا تغيّر مجموع المصاريف.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            incomes.forEach { income ->
                val kind = IncomeKind.fromName(income.kind)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurfaceElevated)
                        .clickable { onOpen(income) }
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        .testTag("income_row_${income.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(incomeKindColor(kind))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = income.note.ifBlank { if (income.source == "SMS") "حوالة واردة" else "رصيد مضاف" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(kind.arabicLabel)
                                if (income.source == "SMS") append(" • رسالة SMS")
                                append(" • ")
                                append(formatIncomeDate(income.timestampMillis))
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = (if (kind.addsToBalance) "+" else "") + PaydayCycleEngine.formatSar(income.amount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (kind.addsToBalance) EmeraldBright else TextMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                    val (target, label) = when (kind) {
                        IncomeKind.EXTRA -> IncomeKind.PER_DIEM to "للانتدابات"
                        IncomeKind.PER_DIEM -> IncomeKind.EXTRA to "إضافي"
                        IncomeKind.SALARY -> IncomeKind.EXTRA to "ليس راتباً"
                    }
                    TextButton(
                        onClick = { onSetKind(income, target) },
                        modifier = Modifier.testTag("income_kind_toggle_${income.id}")
                    ) {
                        Text(label, color = incomeKindColor(target).takeIf { target != IncomeKind.SALARY } ?: TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BucketPill(label: String, amount: Double, kind: IncomeKind, tag: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(incomeKindColor(kind).copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(incomeKindColor(kind)))
        Text(
            text = "$label ${PaydayCycleEngine.formatSar(amount)}",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary
        )
    }
}

/**
 * Add a new top-up ([existing] = null) or edit / delete one entered by mistake.
 * [onSave] receives the amount and the note (source plus optional detail).
 */
@Composable
fun IncomingFundsDialog(
    existing: CycleIncomeEntity?,
    onDismiss: () -> Unit,
    onSave: (Double, String, IncomeKind) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val initialNote = existing?.note.orEmpty()
    val initialSource = INCOMING_FUNDS_SOURCES.firstOrNull {
        initialNote == it || initialNote.startsWith("$it — ")
    }
    var amountText by remember(existing?.id) {
        mutableStateOf(
            existing?.amount?.let { PaydayCycleEngine.formatSar(it, includeCurrency = false).replace(",", "") }
                .orEmpty()
        )
    }
    var source by remember(existing?.id) { mutableStateOf(initialSource) }
    var detail by remember(existing?.id) {
        mutableStateOf(
            if (initialSource != null) initialNote.removePrefix(initialSource).removePrefix(" — ") else initialNote
        )
    }
    var confirmDelete by remember(existing?.id) { mutableStateOf(false) }
    var kind by remember(existing?.id) { mutableStateOf(IncomeKind.fromName(existing?.kind)) }

    val amount = BankMessageParser.normalizeDigits(amountText).replace(",", "").trim().toDoubleOrNull()
    val valid = amount != null && amount > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("incoming_funds_dialog"),
        containerColor = ObsidianSurface,
        title = { Text(if (existing == null) "جاتني فلوس" else "تعديل المبلغ المضاف") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "يُضاف المبلغ إلى رصيد الدورة الحالية ويُعاد حساب حد الصرف اليومي، دون أن يمس المصاريف المسجلة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("المبلغ (ر.س)") },
                    placeholder = { Text("مثال: 200") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = amountText.isNotBlank() && !valid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_funds_amount_field")
                )
                Text("نوع المبلغ", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IncomeKind.entries.forEach { option ->
                        FilterChip(
                            selected = kind == option,
                            onClick = { kind = option },
                            label = { Text(option.arabicLabel) },
                            modifier = Modifier.testTag("add_funds_kind_${option.name}")
                        )
                    }
                }
                if (kind == IncomeKind.SALARY) {
                    Text(
                        text = "الراتب أساس الدورة أصلاً، فلن يُضاف مرة ثانية إلى الرصيد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Text("المصدر (اختياري)", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    INCOMING_FUNDS_SOURCES.forEach { option ->
                        FilterChip(
                            selected = source == option,
                            onClick = { source = if (source == option) null else option },
                            label = { Text(option) },
                            modifier = Modifier.testTag("add_funds_source_$option")
                        )
                    }
                }
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it.take(80) },
                    label = { Text("ملاحظة (اختياري)") },
                    placeholder = { Text("مثال: من أبو محمد") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_funds_note_field")
                )
                val raw = existing?.rawMessage
                if (!raw.isNullOrBlank()) {
                    Text("نص الرسالة الأصلية", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                    SelectionContainer {
                        Text(
                            text = raw,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianSurfaceElevated)
                                .padding(10.dp)
                                .testTag("income_raw_message")
                        )
                    }
                    existing?.sender?.takeIf { it.isNotBlank() }?.let {
                        Text("المرسل: $it", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = {
                            if (confirmDelete) {
                                onDelete()
                                onDismiss()
                            } else {
                                confirmDelete = true
                            }
                        },
                        modifier = Modifier.testTag("delete_funds_button")
                    ) {
                        Text(
                            text = if (confirmDelete) "اضغط مرة أخرى لتأكيد الحذف" else "حذف هذا المبلغ",
                            color = RoseError
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid,
                onClick = {
                    val note = listOfNotNull(source, detail.trim().ifBlank { null }).joinToString(" — ")
                    onSave(amount ?: 0.0, note, kind)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier.testTag("save_funds_button")
            ) {
                Text(if (existing == null) "إضافة" else "حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

private fun formatIncomeDate(millis: Long): String =
    SimpleDateFormat("d MMM • h:mm a", Locale("ar")).format(Date(millis))
