package com.example.hotelreception

import kotlin.math.abs

// =====================================================================
// ПОИСК ИЗМЕНЕНИЯ КУРСА. Чистая функция без Android: её проверяет обычный тест.
// Фоновая задача сравнивает курсы до и после обновления и решает, нужно ли уведомление.
// =====================================================================

data class RateChange(val code: String, val oldRate: Double, val newRate: Double) {
    // Изменение в процентах: +1.2 значит, что валюта подорожала на 1,2%
    val percent: Double get() = (newRate - oldRate) / oldRate * 100.0
}

// Валюты, о которых уведомляем (остальные в уведомления не попадают, чтобы не спамить)
val WATCHED_CODES = setOf("USD", "EUR", "RUB")

// Порог: изменения меньше 0,5% считаем шумом
const val CHANGE_THRESHOLD_PERCENT = 0.5

fun detectRateChanges(
    old: List<CurrencyRate>,
    new: List<CurrencyRate>,
    watched: Set<String> = WATCHED_CODES,
    thresholdPercent: Double = CHANGE_THRESHOLD_PERCENT
): List<RateChange> {
    val oldByCode = old.associateBy { it.code }
    return new.mapNotNull { rate ->
        val before = oldByCode[rate.code] ?: return@mapNotNull null   // раньше курса не было: сравнивать не с чем
        if (rate.code !in watched || before.kztPerUnit <= 0.0) return@mapNotNull null
        RateChange(rate.code, before.kztPerUnit, rate.kztPerUnit)
    }.filter { abs(it.percent) >= thresholdPercent }
}
