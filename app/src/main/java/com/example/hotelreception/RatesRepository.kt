package com.example.hotelreception

import kotlinx.coroutines.CancellationException
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// =====================================================================
// РЕПОЗИТОРИЙ курсов валют (слой Data). Единственное место, откуда ViewModel получает курсы.
//  - вызывает Retrofit (ExchangeRatesApi) и проверяет ответ
//  - превращает ответ сервера (DTO) в удобные для экрана CurrencyRate
//  - хранит последний удачный ответ в памяти: сервер просит не чаще 1 запроса в час,
//    поэтому повторное открытие экрана не делает лишний запрос
// =====================================================================

// Одна валюта в списке. kztPerUnit: сколько тенге стоит unit единиц валюты.
// Для слабых валют (воны, иены, сумы) показываем 100 или 1000 единиц, чтобы число было читаемым.
data class CurrencyRate(
    val code: String,
    val name: String,
    val unit: Int,
    val kztPerUnit: Double
)

data class RatesSnapshot(
    val rates: List<CurrencyRate>,
    val updatedAt: String,        // время обновления на сервере, уже в часовом поясе телефона
    val fetchedAtMillis: Long     // когда мы получили данные (нужно для кеша)
)

// Ошибка, когда сервер ответил 200, но курсов в ответе нет
class RatesApiException(message: String) : Exception(message)

// Какие валюты показываем: код, название, размер единицы
private data class Spec(val code: String, val name: String, val unit: Int = 1)

private val CURRENCIES = listOf(
    Spec("USD", "Доллар США"),
    Spec("EUR", "Евро"),
    Spec("RUB", "Российский рубль"),
    Spec("CNY", "Китайский юань"),
    Spec("GBP", "Фунт стерлингов"),
    Spec("TRY", "Турецкая лира"),
    Spec("AED", "Дирхам ОАЭ"),
    Spec("KGS", "Киргизский сом"),
    Spec("UZS", "Узбекский сум", unit = 1000),
    Spec("KRW", "Южнокорейская вона", unit = 100),
    Spec("JPY", "Японская иена", unit = 100),
    Spec("CHF", "Швейцарский франк")
)

// Превращает ответ сервера в список для экрана. Чистая функция: легко проверить тестом.
fun ExchangeRatesResponse.toSnapshot(fetchedAtMillis: Long, zone: ZoneId = ZoneId.systemDefault()): RatesSnapshot {
    val table = rates
    if (result != "success" || table == null) {
        throw RatesApiException("Сервер не вернул курсы валют")
    }
    // table[code] = сколько единиц валюты даёт 1 тенге. Нам нужно наоборот: сколько тенге стоит валюта.
    val list = CURRENCIES.mapNotNull { spec ->
        val perKzt = table[spec.code]
        if (perKzt == null || perKzt <= 0.0) null
        else CurrencyRate(spec.code, spec.name, spec.unit, spec.unit / perKzt)
    }
    if (list.isEmpty()) throw RatesApiException("Сервер не вернул курсы валют")
    return RatesSnapshot(list, formatUpdateTime(lastUpdateUtc, zone), fetchedAtMillis)
}

private val SERVER_TIME = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss Z", Locale.ENGLISH)

// "Fri, 02 Apr 2020 00:06:37 +0000" -> "02.04.2020 05:06" (время телефона). Если формат неожиданный, показываем как есть.
private fun formatUpdateTime(raw: String?, zone: ZoneId): String {
    if (raw.isNullOrBlank()) return "—"
    return try {
        // День недели ("Fri, ") отбрасываем: его проверка только мешает, дата и время нужны сами
        ZonedDateTime.parse(raw.substringAfter(", "), SERVER_TIME)
            .withZoneSameInstant(zone)
            .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.US))
    } catch (e: Exception) {
        raw
    }
}

class RatesRepository(
    private val api: ExchangeRatesApi,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var cache: RatesSnapshot? = null

    // force = true: пользователь нажал «Обновить». Но чаще раза в минуту сервер всё равно не опрашиваем.
    suspend fun getRates(force: Boolean = false): Result<RatesSnapshot> {
        val cached = cache
        if (cached != null) {
            val age = clock() - cached.fetchedAtMillis
            val limit = if (force) MIN_REFRESH_MILLIS else CACHE_MILLIS
            if (age < limit) return Result.success(cached)
        }
        return try {
            val snapshot = api.latest("KZT").toSnapshot(clock())
            cache = snapshot
            Result.success(snapshot)
        } catch (e: CancellationException) {
            throw e   // отмену корутины пробрасываем, это не ошибка
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val CACHE_MILLIS = 60 * 60 * 1000L   // 1 час
        private const val MIN_REFRESH_MILLIS = 60 * 1000L  // 1 минута

        // Один общий репозиторий на приложение (как HotelRepository)
        val instance: RatesRepository by lazy { RatesRepository(RatesApiProvider.api) }
    }
}
