package com.example.hotelreception

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.TimeUnit

// =====================================================================
// ФОНОВАЯ ЗАДАЧА (WorkManager): раз в 6 часов обновляет курсы валют и сообщает, если они заметно изменились.
//  - Constraint: задача запускается только при наличии сети (NetworkType.CONNECTED).
//  - Сбои: нет связи или ошибка сервера (5xx, 429) -> Result.retry() с нарастающей паузой, до 3 попыток за раз.
//    Остальные ошибки -> Result.failure(): повторять бессмысленно. Периодическая задача всё равно сработает в следующий раз.
//  - Данные пишутся в Room через тот же RatesRepository, что и экран курсов: после фоновой проверки
//    экран «Курсы» сразу показывает свежие данные (в том числе офлайн).
// =====================================================================
class RatesWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = RatesRepository.instance
        val manual = inputData.getBoolean(KEY_MANUAL, false)
        val before = repo.latestRates()

        return repo.refresh(force = manual).fold(
            onSuccess = {
                val after = repo.latestRates()
                val changes = detectRateChanges(before, after)
                if (manual) {
                    // Ручная проверка из профиля: показываем итог всегда, чтобы работу задачи было видно
                    val summary = after.filter { it.code in WATCHED_CODES }
                        .map { RateChange(it.code, it.kztPerUnit, it.kztPerUnit) }
                    NotificationHelper.showRateChanges(
                        applicationContext, changes.ifEmpty { summary }, title = "Курсы проверены"
                    )
                } else {
                    NotificationHelper.showRateChanges(applicationContext, changes)
                }
                NotificationPrefs.saveCheck(
                    applicationContext, System.currentTimeMillis(),
                    if (changes.isEmpty()) "Курсы без заметных изменений" else "Изменились: ${changes.joinToString { it.code }}"
                )
                Result.success()
            },
            onFailure = { error ->
                if (error.isRetryable() && runAttemptCount < MAX_ATTEMPTS) {
                    Result.retry()
                } else {
                    NotificationPrefs.saveCheck(applicationContext, System.currentTimeMillis(), error.toUserMessage())
                    Result.failure()
                }
            }
        )
    }

    companion object {
        const val KEY_MANUAL = "manual"
        const val MAX_ATTEMPTS = 3
    }
}

// Какие ошибки стоит повторить: нет сети и временные сбои сервера
fun Throwable.isRetryable(): Boolean = when (this) {
    is IOException -> true
    is HttpException -> code() == 429 || code() >= 500
    else -> false
}

// Расписание: включить, выключить, запустить сейчас
object RatesWork {
    const val PERIODIC_NAME = "rates_refresh"
    const val NOW_NAME = "rates_refresh_now"

    private val needNetwork = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<RatesWorker>(6, TimeUnit.HOURS)
            .setConstraints(needNetwork)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        // KEEP: если задача уже стоит в расписании, не создаём вторую
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
    }

    // Разовая проверка по кнопке (для проверки работы задачи без ожидания 6 часов)
    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<RatesWorker>()
            .setConstraints(needNetwork)
            .setInputData(Data.Builder().putBoolean(RatesWorker.KEY_MANUAL, true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}
