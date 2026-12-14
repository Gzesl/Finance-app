package com.gzesl.masareef.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.domain.BankAlertAnalysis
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.IgnoreReason
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.ui.theme.EmeraldContainer
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianOutline
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.RoseError
import com.gzesl.masareef.ui.theme.SkyContainer
import com.gzesl.masareef.ui.theme.SkyTertiary
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickExpenseSheet(
    initialCategory: ExpenseCategory = ExpenseCategory.GROCERIES,
    onDismiss: () -> Unit,
    onSaveExpense: (amount: Double, category: ExpenseCategory, merchant: String, note: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var amountText by remember { mutableStateOf("") }
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var merchant by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val quickAmounts = listOf(15, 25, 50, 100, 200, 500)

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
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "تسجيل مصروف سريع",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = BankMessageParser.normalizeDigits(it)
                    showError = false
                },
                label = { Text("المبلغ (ر.س)") },
                placeholder = { Text("مثال: 45.50") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = showError,
                supportingText = if (showError) {
                    { Text("أدخل مبلغاً صحيحاً أكبر من صفر", color = RoseError) }
                } else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_amount_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickAmounts.forEach { preset ->
                    SuggestionChip(
                        onClick = {
                            amountText = preset.toString()
                            showError = false
                        },
                        label = { Text("$preset ر.س") }
                    )
                }
            }

            Text(
                text = "التصنيف",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpenseCategory.entries.forEach { category ->
                    val isSelected = category == selectedCategory
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = category },
                        label = { Text(category.arabicLabel) },
                        leadingIcon = {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = if (isSelected) category.accentColor else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = category.accentColor.copy(alpha = 0.2f),
                            selectedLabelColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("category_chip_${category.name}")
                    )
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("المتجر / الجهة (اختياري)") },
                placeholder = { Text("مثال: بنده، ستاربكس، الدريس") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_merchant_input")
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("ملاحظة (اختياري)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_note_input")
            )

            Button(
                onClick = {
                    val parsed = amountText.trim().toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        showError = true
                    } else {
                        onSaveExpense(parsed, selectedCategory, merchant, note)
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_expense_button")
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("حفظ المصروف", style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankSmsParserSheet(
    onDismiss: () -> Unit,
    onSaveParsedExpense: (amount: Double, category: ExpenseCategory, merchant: String, rawMessage: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboardManager = LocalClipboardManager.current

    var rawText by remember { mutableStateOf("") }
    val analysis = remember(rawText) { BankMessageParser.analyze(rawText) }
    val parsed = (analysis as? BankAlertAnalysis.Parsed)?.alert
    var selectedCategory by remember(parsed) {
        mutableStateOf(parsed?.suggestedCategory ?: ExpenseCategory.OTHER)
    }
    var editedMerchant by remember(parsed) {
        mutableStateOf(parsed?.merchant.orEmpty())
    }

    val sampleMessages = listOf(
        "البنك\nشراء بمبلغ 64.50 ر.س من أسواق التميمي عبر بطاقة *4821",
        "عملية شراء: 22.00 SAR لدى STARBUCKS البطاقة: 1094",
        "خصم مبلغ 115.00 ريال من صيدلية النهدي مدى"
    )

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
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = SkyTertiary
                )
                Text(
                    text = "محلل رسائل البنك المحلي",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }

            Text(
                text = "يعمل التحليل محلياً على جهازك بالكامل دون إرسال أي بيانات للخارج. الصق رسالة البنك لاستخراج المبلغ والمتجر تلقائياً.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("نص رسالة البنك") },
                placeholder = { Text("مثال: شراء بمبلغ 45.00 ر.س من بنده عبر بطاقة...") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sms_paste_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val clip = clipboardManager.getText()?.text
                        if (!clip.isNullOrBlank()) {
                            rawText = clip
                        }
                    },
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("لصق من الحافظة")
                }

                OutlinedButton(
                    onClick = { rawText = sampleMessages.random() },
                    border = BorderStroke(1.dp, SkyTertiary.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("تجربة رسالة مثال")
                }
            }

            if (parsed != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceElevated),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "النتيجة المستخرجة",
                                style = MaterialTheme.typography.titleSmall,
                                color = SkyTertiary
                            )
                            Text(
                                text = PaydayCycleEngine.formatSar(parsed.amount),
                                style = MaterialTheme.typography.headlineSmall,
                                color = EmeraldPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (!parsed.isExpenseTransaction) {
                            Text(
                                text = "ملاحظة: هذه رسالة إيداع أو حوالة واردة وليست مصروفاً. الحوالات الواردة من رسائل SMS تُسجَّل تلقائياً في «فلوس جاتني هالدورة»، ويمكنك إضافتها يدوياً بزر «جاتني فلوس».",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoseError
                            )
                        }

                        OutlinedTextField(
                            value = editedMerchant,
                            onValueChange = { editedMerchant = it },
                            label = { Text("اسم المتجر") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExpenseCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = cat == selectedCategory,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.arabicLabel) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                onSaveParsedExpense(
                                    parsed.amount,
                                    selectedCategory,
                                    editedMerchant.ifBlank { parsed.merchant },
                                    rawText
                                )
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("confirm_parsed_expense_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("حفظ المصروف المستخرج")
                        }
                    }
                }
            } else if (rawText.isNotBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SkyContainer.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = (analysis as? BankAlertAnalysis.Ignored)?.reason?.arabicLabel
                            ?: IgnoreReason.NO_AMOUNT.arabicLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}
