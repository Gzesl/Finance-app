package com.gzesl.masareef.ui.sheets

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.data.model.ExpenseEntity
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.PaydayCycleEngine
import com.gzesl.masareef.domain.ReceiptScan
import com.gzesl.masareef.receipt.ReceiptTextReader
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.ObsidianSurfaceElevated
import com.gzesl.masareef.ui.theme.RoseError
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.theme.TextPrimary
import com.gzesl.masareef.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything the receipt sheet needs from the app, so the sheet holds no data logic of its own. */
class ReceiptActions(
    val scan: suspend (String) -> ReceiptScan,
    val findSaved: suspend (String) -> ExpenseEntity?,
    val findMatch: suspend (amount: Double, timestampMillis: Long, hasTime: Boolean) -> ExpenseEntity?,
    val save: (amount: Double, category: ExpenseCategory, merchant: String, note: String, timestampMillis: Long, text: String) -> Unit
)

private sealed interface ReceiptStep {
    data object Choose : ReceiptStep
    data object Reading : ReceiptStep
    data class Review(val scan: ReceiptScan, val alreadySaved: ExpenseEntity?) : ReceiptStep
}

/**
 * Pick a receipt photo (gallery or camera, or one shared from another app), read it on the device,
 * then review the amount, store, date and category before saving it as an expense.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScanSheet(
    actions: ReceiptActions,
    onDismiss: () -> Unit,
    sharedImageUri: Uri? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var step by remember { mutableStateOf<ReceiptStep>(ReceiptStep.Choose) }
    var readError by remember { mutableStateOf<String?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun process(uri: Uri) {
        step = ReceiptStep.Reading
        readError = null
        scope.launch {
            val text = runCatching { ReceiptTextReader.read(context, uri) }.getOrElse { "" }
            val scan = actions.scan(text)
            if (text.isBlank()) readError = "تعذّر قراءة نص من الصورة. أدخل المبلغ يدوياً أو جرّب صورة أوضح."
            step = ReceiptStep.Review(scan, if (text.isBlank()) null else actions.findSaved(text))
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) process(uri)
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) process(uri)
    }

    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) process(sharedImageUri)
    }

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
                .imePadding()
                .navigationBarsPadding()
                .testTag("receipt_scan_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("مسح فاتورة", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            when (val current = step) {
                ReceiptStep.Choose -> {
                    Text(
                        text = "صوّر الفاتورة أو اخترها من المعرض، ويقرأ التطبيق المبلغ واسم المحل والتاريخ على جهازك دون رفع الصورة لأي مكان. تراجع البيانات قبل الحفظ.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = {
                            val uri = newCameraUri(context)
                            cameraUri = uri
                            takePhoto.launch(uri)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                        modifier = Modifier.fillMaxWidth().testTag("receipt_camera_button")
                    ) {
                        Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  تصوير الفاتورة")
                    }
                    OutlinedButton(
                        onClick = {
                            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().testTag("receipt_gallery_button")
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("  اختيار من المعرض")
                    }
                }
                ReceiptStep.Reading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 24.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = EmeraldPrimary)
                        Text("جاري قراءة الفاتورة…", color = TextSecondary)
                    }
                }
                is ReceiptStep.Review -> ReceiptReviewForm(
                    scan = current.scan,
                    alreadySaved = current.alreadySaved,
                    readError = readError,
                    actions = actions,
                    onRescan = { step = ReceiptStep.Choose },
                    onDone = onDismiss
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceiptReviewForm(
    scan: ReceiptScan,
    alreadySaved: ExpenseEntity?,
    readError: String?,
    actions: ReceiptActions,
    onRescan: () -> Unit,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var amountText by remember(scan) {
        mutableStateOf(scan.amount?.let { PaydayCycleEngine.formatSar(it, includeCurrency = false).replace(",", "") }.orEmpty())
    }
    var merchant by remember(scan) { mutableStateOf(scan.merchant) }
    var category by remember(scan) { mutableStateOf(scan.category) }
    var note by remember(scan) { mutableStateOf("") }
    var usePrintedDate by remember(scan) { mutableStateOf(scan.timestampMillis != null) }
    var matchWarning by remember(scan) { mutableStateOf<ExpenseEntity?>(null) }
    var showText by remember(scan) { mutableStateOf(false) }
    var saving by remember(scan) { mutableStateOf(false) }

    val amount = BankMessageParser.normalizeDigits(amountText).replace(",", "").trim().toDoubleOrNull()
    val valid = amount != null && amount > 0.0

    fun save(force: Boolean) {
        val value = amount ?: return
        val printed = scan.timestampMillis
        val timestamp = if (usePrintedDate && printed != null) printed else System.currentTimeMillis()
        val hasTime = usePrintedDate && printed != null && scan.hasTime
        saving = true
        scope.launch {
            val match = if (force) null else actions.findMatch(value, timestamp, hasTime)
            if (match != null) {
                matchWarning = match
                saving = false
            } else {
                actions.save(value, category, merchant, note, timestamp, scan.rawText)
                onDone()
            }
        }
    }

    readError?.let { Text(it, color = AmberSecondary, style = MaterialTheme.typography.bodySmall) }
    if (alreadySaved != null) {
        WarningBox(
            "هذه الفاتورة مسجّلة من قبل: ${describe(alreadySaved)}. حفظها مرة ثانية يكرر المصروف.",
            tag = "receipt_already_saved"
        )
    } else if (readError == null && !scan.amountFromTotalLine && scan.amount != null) {
        Text(
            "لم أجد سطر «الإجمالي» بوضوح؛ هذا أكبر مبلغ في الفاتورة. تأكد منه.",
            color = AmberSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }

    OutlinedTextField(
        value = amountText,
        onValueChange = { amountText = BankMessageParser.normalizeDigits(it); matchWarning = null },
        label = { Text("الإجمالي المدفوع (ر.س)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        isError = amountText.isNotBlank() && !valid,
        modifier = Modifier.fillMaxWidth().testTag("receipt_amount_field")
    )
    OutlinedTextField(
        value = merchant,
        onValueChange = { merchant = it.take(40) },
        label = { Text("اسم المحل") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("receipt_merchant_field")
    )
    Text("التصنيف", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpenseCategory.entries.forEach { option ->
            FilterChip(
                selected = category == option,
                onClick = { category = option },
                label = { Text(option.arabicLabel) },
                modifier = Modifier.testTag("receipt_category_${option.name}")
            )
        }
    }
    val printed = scan.timestampMillis
    if (printed != null) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("تاريخ الفاتورة", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                Text(
                    text = if (usePrintedDate) formatReceiptDate(printed, scan.hasTime) else "سيُسجَّل بوقت الآن",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Switch(
                checked = usePrintedDate,
                onCheckedChange = { usePrintedDate = it; matchWarning = null },
                modifier = Modifier.testTag("receipt_use_printed_date")
            )
        }
    } else {
        Text("لا يظهر تاريخ في الفاتورة؛ سيُسجَّل بوقت الآن.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
    OutlinedTextField(
        value = note,
        onValueChange = { note = it.take(80) },
        label = { Text("ملاحظة (اختياري)") },
        placeholder = { Text("مثال: دفعت كاش") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    matchWarning?.let { match ->
        WarningBox(
            "يوجد مصروف بنفس المبلغ في نفس الوقت تقريباً: ${describe(match)}. غالباً هي نفس العملية مسجّلة من رسالة البنك، فلا تحفظها مرة ثانية.",
            tag = "receipt_match_warning"
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onDone, modifier = Modifier.weight(1f).testTag("receipt_skip_duplicate")) {
                Text("لا تسجّلها")
            }
            Button(
                onClick = { save(force = true) },
                colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                modifier = Modifier.weight(1f).testTag("receipt_save_anyway")
            ) {
                Text("عملية مختلفة، سجّلها")
            }
        }
    }

    if (matchWarning == null) {
        Button(
            onClick = { save(force = false) },
            enabled = valid && !saving,
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            modifier = Modifier.fillMaxWidth().testTag("receipt_save_button")
        ) {
            Text("حفظ المصروف")
        }
    }
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        TextButton(onClick = onRescan) { Text("صورة أخرى") }
        if (scan.rawText.isNotBlank()) {
            TextButton(onClick = { showText = !showText }) {
                Text(if (showText) "إخفاء النص المقروء" else "عرض النص المقروء")
            }
        }
    }
    if (showText) {
        SelectionContainer {
            Text(
                text = scan.rawText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianSurfaceElevated)
                    .padding(10.dp)
            )
        }
    }
}

@Composable
private fun WarningBox(text: String, tag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = TextPrimary,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AmberSecondary.copy(alpha = 0.16f))
            .padding(10.dp)
            .testTag(tag)
    )
}

private fun describe(expense: ExpenseEntity): String {
    val name = expense.merchant.ifBlank { ExpenseCategory.fromNameOrLabel(expense.category).arabicLabel }
    val time = SimpleDateFormat("d MMM h:mm a", Locale("ar")).format(Date(expense.timestampMillis))
    return "$name ${PaydayCycleEngine.formatSar(expense.amount)} ($time)"
}

private fun formatReceiptDate(millis: Long, hasTime: Boolean): String =
    SimpleDateFormat(if (hasTime) "EEEE d MMMM yyyy • h:mm a" else "EEEE d MMMM yyyy", Locale("ar")).format(Date(millis))

/** A file in the app's cache for the camera to write the receipt photo into. */
private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    // Keep only the latest few photos; they are only needed until the text is read.
    dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
    val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
