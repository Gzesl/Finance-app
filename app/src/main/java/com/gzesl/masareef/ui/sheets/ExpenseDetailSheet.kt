package com.gzesl.masareef.ui.sheets

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.data.repository.MizanRepository
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.PaydayCycleEngine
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

/**
 * Details of one expense: amount, merchant, category picker, and — for expenses that came from
 * a bank notification or a pasted message — the full original message text.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseDetailSheet(
    expense: ExpenseEntity,
    onDismiss: () -> Unit,
    onChangeCategory: (ExpenseCategory) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val currentCategory = ExpenseCategory.fromNameOrLabel(expense.category)
    var confirmDelete by remember { mutableStateOf(false) }

    val dateText = remember(expense.timestampMillis) {
        SimpleDateFormat("EEEE d MMMM yyyy • hh:mm a", Locale("ar")).format(Date(expense.timestampMillis))
    }
    val isSms = expense.sourcePackage?.startsWith(MizanRepository.SMS_SOURCE_PREFIX) == true
    val sourceLabel = when (expense.source) {
        "NOTIFICATION" -> if (isSms) "رسالة SMS بنكية" else "إشعار بنكي تلقائي"
        "SMS_PASTE" -> "رسالة ملصقة"
        "RECEIPT" -> "صورة فاتورة"
        else -> "إدخال يدوي"
    }
    val smsSender = if (isSms) expense.sourcePackage?.removePrefix(MizanRepository.SMS_SOURCE_PREFIX) else null
    val appLabel = remember(expense.sourcePackage) { if (isSms) null else appLabelFor(context, expense.sourcePackage) }
    val hasMessage = !expense.rawMessage.isNullOrBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
                .testTag("expense_detail_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = currentCategory.icon,
                    contentDescription = null,
                    tint = currentCategory.accentColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = expense.merchant.ifBlank { currentCategory.arabicLabel },
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(text = dateText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Text(
                    text = "-${PaydayCycleEngine.formatSar(expense.amount)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = RoseError,
                    fontWeight = FontWeight.Bold
                )
            }

            DetailRow("المصدر", sourceLabel)
            if (!expense.notificationTitle.isNullOrBlank()) DetailRow("عنوان الإشعار", expense.notificationTitle)
            if (!smsSender.isNullOrBlank()) DetailRow("المرسل", smsSender)
            if (appLabel != null) DetailRow("التطبيق", appLabel)
            if (expense.note.isNotBlank()) DetailRow("ملاحظة", expense.note)

            HorizontalDivider(color = ObsidianOutline)

            Text("التصنيف", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExpenseCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = cat == currentCategory,
                        onClick = { onChangeCategory(cat) },
                        label = { Text(cat.arabicLabel) },
                        leadingIcon = {
                            Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cat.accentColor.copy(alpha = 0.22f),
                            selectedLabelColor = TextPrimary,
                            selectedLeadingIconColor = cat.accentColor
                        ),
                        modifier = Modifier.testTag("detail_category_${cat.name}")
                    )
                }
            }
            if (!BankMessageParser.isGenericMerchant(expense.merchant)) {
                Text(
                    text = "عند تغيير التصنيف سيتذكّره التطبيق لعمليات «${expense.merchant}» القادمة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            if (hasMessage) {
                HorizontalDivider(color = ObsidianOutline)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Sms, contentDescription = null, tint = SkyTertiary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (expense.source == "RECEIPT") "النص المقروء من الفاتورة" else "نص الرسالة الأصلية",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(fullMessage(expense)))
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ الرسالة", tint = TextSecondary)
                    }
                }
                Surface(
                    color = ObsidianSurfaceElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SelectionContainer {
                        Text(
                            text = fullMessage(expense),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier
                                .padding(14.dp)
                                .testTag("original_message_text")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    border = BorderStroke(1.dp, RoseError.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_delete_button")
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RoseError)
                    Spacer(Modifier.width(6.dp))
                    Text("حذف", color = RoseError)
                }
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("تم")
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف المصروف؟") },
            text = { Text("سيُحذف ${PaydayCycleEngine.formatSar(expense.amount)} من سجل الدورة.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("حذف", color = RoseError) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.width(96.dp)
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

private fun fullMessage(expense: ExpenseEntity): String {
    val title = expense.notificationTitle?.trim().orEmpty()
    val body = expense.rawMessage?.trim().orEmpty()
    // Older entries stored "title\nbody" in rawMessage; don't repeat the title.
    return if (title.isNotEmpty() && !body.startsWith(title)) "$title\n$body" else body
}

/** Human-readable name of the app that posted the notification, falling back to its package name. */
private fun appLabelFor(context: Context, packageName: String?): String? {
    if (packageName.isNullOrBlank()) return null
    return runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, PackageManager.GET_META_DATA)).toString()
    }.getOrNull() ?: packageName
}
