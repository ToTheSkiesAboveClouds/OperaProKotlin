package com.example.hotelreception

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.WorkInfo
import androidx.work.WorkManager

// =====================================================================
// НАСТРОЙКА УВЕДОМЛЕНИЙ О КУРСАХ (в профиле).
//  Выключатель: включает или отменяет периодическую задачу WorkManager.
//  Разрешение: на Android 13+ запрашивается при включении. Если отказали, объясняем и даём кнопку в настройки.
//  «Проверить сейчас»: разовый запуск той же задачи; статус задачи приходит из WorkManager потоком (Flow).
// =====================================================================
@Composable
fun NotificationSettingsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(NotificationPrefs.isEnabled(context)) }
    var denied by remember { mutableStateOf(false) }

    fun turnOn() {
        NotificationPrefs.setEnabled(context, true)
        RatesWork.schedule(context)
        enabled = true
        denied = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) turnOn() else { enabled = false; denied = true }
    }

    // Статус разовой проверки: ждёт сети / идёт / готово / ошибка
    val workInfos by WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkFlow(RatesWork.NOW_NAME)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val checkStatus = when (workInfos.firstOrNull()?.state) {
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> "Проверка ждёт подключения к сети"
        WorkInfo.State.RUNNING -> "Проверка идёт…"
        WorkInfo.State.SUCCEEDED -> "Проверка завершена"
        WorkInfo.State.FAILED -> "Проверка не удалась"
        else -> null
    }
    val lastCheck = NotificationPrefs.lastCheckMillis(context)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Уведомления о курсах", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Раз в 6 часов при наличии сети. Сообщим, если доллар, евро или рубль изменились больше чем на 0,5%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { wantOn ->
                        if (!wantOn) {
                            NotificationPrefs.setEnabled(context, false)
                            RatesWork.cancel(context)
                            enabled = false
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            turnOn()
                        }
                    }
                )
            }

            if (denied) {
                Text(
                    "Разрешение на уведомления не выдано, поэтому они выключены.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                TextButton(onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }) { Text("Открыть настройки уведомлений") }
            }

            OutlinedButton(onClick = { RatesWork.runNow(context) }, modifier = Modifier.fillMaxWidth()) {
                Text("Проверить курсы сейчас")
            }
            if (checkStatus != null) {
                Text(checkStatus, style = MaterialTheme.typography.bodySmall)
            }
            if (lastCheck > 0L) {
                Text(
                    "Последняя проверка: ${formatClock(lastCheck)} · ${NotificationPrefs.lastStatus(context)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
