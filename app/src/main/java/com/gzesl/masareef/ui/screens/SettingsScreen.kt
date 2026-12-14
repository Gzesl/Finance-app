package com.gzesl.masareef.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gzesl.masareef.BuildConfig
import com.gzesl.masareef.domain.BankMessageParser
import com.gzesl.masareef.domain.FuelBudgetMode
import com.gzesl.masareef.ui.components.FuelBudgetForm
import com.gzesl.masareef.network.ApkUpdateInstaller
import com.gzesl.masareef.network.UpdateCheckResult
import com.gzesl.masareef.service.BankSmsReceiver
import com.gzesl.masareef.ui.theme.AmberSecondary
import com.gzesl.masareef.ui.theme.EmeraldBright
import com.gzesl.masareef.ui.theme.EmeraldContainer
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
import com.gzesl.masareef.ui.viewmodel.MizanUiState
import com.gzesl.masareef.ui.viewmodel.UpdateUiState
import com.gzesl.masareef.worker.NotificationHelper
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    uiState: MizanUiState,
    onSaveSalaryAndPayday: (defaultSalary: Double, bankName: String, paydayDay: Int, cycleOverride: Double?) -> Unit,
    onUpdateAlertSettings: (daily: Boolean, bills: Boolean, updates: Boolean, autoSave: Boolean) -> Unit,
    onSaveFuelBudget: (Double, FuelBudgetMode) -> Unit,
    onCheckForUpdates: () -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var salaryText by remember(uiState.settings.monthlySalary) {
        mutableStateOf(uiState.settings.monthlySalary.toInt().toString())
    }
    var bankNameText by remember(uiState.settings.bankName) {
        mutableStateOf(uiState.settings.bankName)
    }
    var paydayText by remember(uiState.settings.paydayDay) {
        mutableStateOf(uiState.settings.paydayDay.toString())
    }
    var cycleOverrideText by remember(uiState.hasSalaryOverrideForCycle, uiState.effectiveSalary) {
        mutableStateOf(if (uiState.hasSalaryOverrideForCycle) uiState.effectiveSalary.toInt().toString() else "")
    }
    // -1f = idle, -2f = indeterminate download, 0f..1f = progress
    var downloadProgress by remember { mutableStateOf(-1f) }
    val isDownloading = downloadProgress != -1f

    var smsPermitted by remember {
        mutableStateOf(BankSmsReceiver.hasSmsPermission(context))
    }
    var smsPermissionDenied by remember { mutableStateOf(false) }
    var notificationsPermitted by remember {
        mutableStateOf(NotificationHelper.canPostNotifications(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                smsPermitted = BankSmsReceiver.hasSmsPermission(context)
                notificationsPermitted = NotificationHelper.canPostNotifications(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermitted = granted
        onShowMessage(if (granted) "تم تفعيل إذن الإشعارات" else "تم رفض إذن الإشعارات")
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        smsPermitted = granted
        smsPermissionDenied = !granted
        onShowMessage(if (granted) "تم تفعيل قراءة رسائل البنك" else "لم يتم منح إذن قراءة الرسائل")
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val jsonString = onExportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonString.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    onShowMessage("تم تصدير النسخة الاحتياطية بنجاح")
                }.onFailure {
                    onShowMessage("تعذر حفظ ملف النسخة الاحتياطية")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: ""
                }.onSuccess { raw ->
                    if (raw.isNotBlank()) {
                        onImportBackupJson(raw)
                    }
                }.onFailure {
                    onShowMessage("تعذر قراءة الملف المختار")
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "الإعدادات والنسخ الاحتياطي",
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary
            )
        }

        // Salary & Payday Cycle Config
        item {
            SettingsSectionCard(title = "الراتب ودورة يوم 25") {
                OutlinedTextField(
                    value = salaryText,
                    onValueChange = { salaryText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("الراتب الشهري الافتراضي (ر.س)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = bankNameText,
                        onValueChange = { bankNameText = it },
                        label = { Text("البنك") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = paydayText,
                        onValueChange = { paydayText = BankMessageParser.normalizeDigits(it) },
                        label = { Text("يوم الراتب") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = cycleOverrideText,
                    onValueChange = { cycleOverrideText = BankMessageParser.normalizeDigits(it) },
                    label = { Text("تعديل راتب هذه الدورة فقط (اختياري)") },
                    placeholder = { Text("اتركه فارغاً لاستخدام الافتراضي") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val salary = salaryText.toDoubleOrNull() ?: uiState.settings.monthlySalary
                        val payday = (paydayText.toIntOrNull() ?: 25).coerceIn(1, 28)
                        val override = cycleOverrideText.trim().toDoubleOrNull()
                        onSaveSalaryAndPayday(salary, bankNameText, payday, override)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_salary_settings_button")
                ) {
                    Text("حفظ إعدادات الراتب")
                }
            }
        }

        // Monthly fuel allowance
        item {
            SettingsSectionCard(title = "خانة البنزين الشهرية") {
                Text(
                    text = "كل مصروف بتصنيف «بنزين وسيارة» — يدوي أو من إشعار البنك — يُحتسب هنا تلقائياً، ولا يُخصم من الميزانية أكثر من مرة.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                FuelBudgetForm(
                    initialAmount = uiState.settings.fuelMonthlyBudget,
                    initialMode = FuelBudgetMode.fromName(uiState.settings.fuelBudgetMode),
                    onSave = onSaveFuelBudget
                )
            }
        }

        // Smart Alerts (WorkManager)
        item {
            SettingsSectionCard(title = "التنبيهات الذكية (WorkManager)") {
                if (!notificationsPermitted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        color = AmberSecondary.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, AmberSecondary.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "يلزم السماح بالإشعارات لاستلام التنبيهات",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberSecondary)
                            ) {
                                Text("السماح")
                            }
                        }
                    }
                }

                SettingsSwitchRow(
                    title = "ملخص الصرف اليومي وتنبيه التجاوز",
                    subtitle = "إشعار يومي يوضح المصروف مقابل الحد الآمن",
                    checked = uiState.settings.dailyAlertEnabled,
                    onCheckedChange = {
                        onUpdateAlertSettings(
                            it,
                            uiState.settings.billReminderEnabled,
                            uiState.settings.autoUpdateCheckEnabled,
                            uiState.settings.autoSaveParsedNotifications
                        )
                    }
                )
                SettingsSwitchRow(
                    title = "تذكير الالتزامات غير المدفوعة",
                    subtitle = "تنبيه دوري للبنود الشهرية المتبقية في الدورة",
                    checked = uiState.settings.billReminderEnabled,
                    onCheckedChange = {
                        onUpdateAlertSettings(
                            uiState.settings.dailyAlertEnabled,
                            it,
                            uiState.settings.autoUpdateCheckEnabled,
                            uiState.settings.autoSaveParsedNotifications
                        )
                    }
                )
                SettingsSwitchRow(
                    title = "فحص التحديثات التلقائي",
                    subtitle = "تنبيه عند توفر إصدار جديد على GitHub Releases",
                    checked = uiState.settings.autoUpdateCheckEnabled,
                    onCheckedChange = {
                        onUpdateAlertSettings(
                            uiState.settings.dailyAlertEnabled,
                            uiState.settings.billReminderEnabled,
                            it,
                            uiState.settings.autoSaveParsedNotifications
                        )
                    }
                )
            }
        }

        // Bank SMS reading
        item {
            SettingsSectionCard(title = "قراءة رسائل البنك (SMS)") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                    Text(
                        text = "يقرأ التطبيق رسائل SMS الواردة فقط، ويسجّل عمليات الشراء والخصم المكتملة كمصاريف، والحوالات الواردة كفلوس جاتني (يتعرف على الراتب فلا يضيفه مرتين، وتقدر تنقل أي حوالة إلى الانتدابات بضغطة). يتجاهل الإعلانات والعروض والتذكيرات والعمليات المرفوضة. المعالجة محلية بالكامل على جهازك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Sms,
                            contentDescription = null,
                            tint = if (smsPermitted) EmeraldBright else TextMuted
                        )
                        Text(
                            text = if (smsPermitted) "قراءة الرسائل مفعّلة" else "قراءة الرسائل غير مفعّلة",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (smsPermitted) EmeraldBright else TextSecondary
                        )
                    }
                    if (!smsPermitted) {
                        Button(
                            onClick = { smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS) },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier.testTag("allow_sms_button")
                        ) {
                            Text("السماح")
                        }
                    }
                }

                if (!smsPermitted && smsPermissionDenied) {
                    Text(
                        text = "إذا لم تظهر نافذة الإذن أو كان الإذن «مقيّداً»: افتح معلومات التطبيق، ثم القائمة ⋮ واختر «السماح بالإعدادات المقيدة»، ثم الأذونات ← الرسائل القصيرة ← سماح.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AmberSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Text("معلومات التطبيق")
                    }
                }

                SettingsSwitchRow(
                    title = "حفظ عمليات الشراء من الرسائل تلقائياً",
                    subtitle = "عند الإيقاف، تظهر لك للمراجعة والاعتماد في الرئيسية",
                    checked = uiState.settings.autoSaveParsedNotifications,
                    onCheckedChange = {
                        onUpdateAlertSettings(
                            uiState.settings.dailyAlertEnabled,
                            uiState.settings.billReminderEnabled,
                            uiState.settings.autoUpdateCheckEnabled,
                            it
                        )
                    }
                )
            }
        }

        // JSON Backup Export & Import
        item {
            SettingsSectionCard(title = "النسخ الاحتياطي المحلي (JSON)") {
                Text(
                    text = "احفظ نسخة كاملة من مصاريفك والتزاماتك وديونك في ملف JSON على جهازك أو استعدها في أي وقت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val filename = "masareef_backup_${uiState.cycleInfo.cycleKey}.json"
                            exportLauncher.launch(filename)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianSurfaceElevated),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_json_button")
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, tint = EmeraldBright, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصدير JSON", color = TextPrimary)
                    }

                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_json_button")
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("استيراد JSON")
                    }
                }
            }
        }

        // App updates from the public GitHub Releases feed
        item {
            SettingsSectionCard(title = "تحديثات التطبيق") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("الإصدار الحالي", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Surface(
                        color = ObsidianSurfaceElevated,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SkyTertiary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Button(
                    onClick = onCheckForUpdates,
                    enabled = uiState.updateState !is UpdateUiState.Checking && !isDownloading,
                    colors = ButtonDefaults.buttonColors(containerColor = SkyTertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("check_update_button")
                ) {
                    if (uiState.updateState is UpdateUiState.Checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ObsidianSurface
                        )
                    } else {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("البحث عن تحديث", fontWeight = FontWeight.SemiBold)
                }

                if (uiState.updateState is UpdateUiState.Result) {
                    when (val res = uiState.updateState.result) {
                        is UpdateCheckResult.UpToDate -> {
                            Surface(
                                color = EmeraldContainer.copy(alpha = 0.4f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldBright)
                                    Text(
                                        text = "أنت على أحدث إصدار (v${res.currentVersion})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }

                        is UpdateCheckResult.UpdateAvailable -> {
                            Surface(
                                color = SkyContainer.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, SkyTertiary.copy(alpha = 0.4f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "يتوفر إصدار جديد: ${res.latestVersion}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = SkyTertiary
                                    )
                                    Text(
                                        text = res.releaseNotes.take(240),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    if (isDownloading) {
                                        if (downloadProgress >= 0f) {
                                            LinearProgressIndicator(
                                                progress = { downloadProgress },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = EmeraldPrimary
                                            )
                                            Text(
                                                text = "جارٍ التنزيل… ${(downloadProgress * 100).toInt()}٪",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                modifier = Modifier.fillMaxWidth(),
                                                color = EmeraldPrimary
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            when {
                                                !res.isDirectApk -> {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(res.releasePageUrl))
                                                    runCatching { context.startActivity(intent) }
                                                }
                                                !ApkUpdateInstaller.canInstallPackages(context) -> {
                                                    onShowMessage("اسمح للتطبيق بتثبيت التحديثات ثم اضغط مرة أخرى")
                                                    ApkUpdateInstaller.openInstallPermissionSettings(context)
                                                }
                                                else -> {
                                                    downloadProgress = 0f
                                                    scope.launch {
                                                        val file = ApkUpdateInstaller.download(context, res.downloadUrl) { p ->
                                                            downloadProgress = if (p < 0f) -2f else p
                                                        }
                                                        downloadProgress = -1f
                                                        file.onSuccess { apk ->
                                                            if (!ApkUpdateInstaller.install(context, apk)) {
                                                                onShowMessage("تعذر فتح مثبّت الحزم")
                                                            }
                                                        }.onFailure {
                                                            onShowMessage("فشل تنزيل التحديث، تحقق من الاتصال وحاول مجدداً")
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        enabled = !isDownloading,
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("install_update_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (res.isDirectApk) "تنزيل التحديث وتثبيته" else "فتح صفحة الإصدار")
                                    }
                                }
                            }
                        }

                        is UpdateCheckResult.Error -> {
                            Text(
                                text = res.messageArabic,
                                style = MaterialTheme.typography.bodySmall,
                                color = RoseError
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
