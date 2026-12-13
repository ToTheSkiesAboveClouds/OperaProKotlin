package com.example.hotelreception

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

// =====================================================================
// УВЕДОМЛЕНИЯ: канал, проверка разрешения и показ.
//  - Канал "rates" создаётся при запуске приложения (с Android 8 уведомление без канала не показывается).
//  - С Android 13 нужно разрешение POST_NOTIFICATIONS: его запрашивает экран профиля (NotificationSettingsCard).
//    Перед показом мы проверяем его ещё раз: пользователь мог отозвать его в настройках телефона.
// =====================================================================
object NotificationHelper {
    const val CHANNEL_RATES = "rates"
    private const val NOTIFICATION_ID_RATES = 1001

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_RATES,
            "Курсы валют",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Изменения курса доллара, евро и рубля к тенге" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    // Можно ли сейчас показать уведомление: есть разрешение и уведомления не выключены в настройках
    fun canNotify(context: Context): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permitted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    // Уведомление об изменении курсов. Нажатие открывает приложение.
    @SuppressLint("MissingPermission")   // разрешение проверяет canNotify() выше по вызову
    fun showRateChanges(context: Context, changes: List<RateChange>, title: String = "Курс валют изменился") {
        if (changes.isEmpty() || !canNotify(context)) return
        val lines = changes.map { change ->
            // Без процента, если курс не менялся (итог ручной проверки)
            val percent = if (change.oldRate == change.newRate) "" else " (${String.format(Locale.US, "%+.1f", change.percent)}%)"
            "${change.code}: ${formatMoney(change.newRate)} ₸$percent"
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val style = NotificationCompat.InboxStyle().also { box -> lines.forEach { box.addLine(it) } }
        val notification = NotificationCompat.Builder(context, CHANNEL_RATES)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_RATES, notification)
    }
}
