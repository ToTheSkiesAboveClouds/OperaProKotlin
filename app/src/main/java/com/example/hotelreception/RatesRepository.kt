package com.example.hotelreception

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// =====================================================================
// РЕПОЗИТОРИЙ курсов валют (слой Data). Единственное место, откуда ViewModel получает курсы.
//  - сеть: вызывает Retrofit (ExchangeRatesApi) и проверяет ответ
//  - база: Room (таблица rates) главный источник данных. Экран читает только базу через Flow,
//    а сеть лишь обновляет её. Поэтому курсы видны и без интернета
//  - три слоя моделей: ExchangeRatesResponse (DTO, сеть) -> RateEntity (Entity, база) -> RatesSnapshot (домен, экран)
//  - сервер просит не чаще 1 запроса в час: пока данные свежие, повторное открытие экрана сеть не трогает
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
    val fetchedAtMillis: Long     // когда приложение получило данные с сервера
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

// DTO -> Entity. Чистая функция: легко проверить тестом.
// table[code] = сколько единиц валюты даёт 1 тенге. Нам нужно наоборот: сколько тенге стоит валюта.
fun ExchangeRatesResponse.toEntities(fetchedAtMillis: Long): List<RateEntity> {
    val table = rates
    if (result != "success" || table == null) {
        throw RatesApiException("Сервер не вернул курсы валют")
    }
    val list = CURRENCIES.mapNotNull { spec ->
        val perKzt = table[spec.code]
        if (perKzt == null || perKzt <= 0.0) null
        else RateEntity(spec.code, spec.name, spec.unit, spec.unit / perKzt, lastUpdateUtc, fetchedAtMillis)
    }
    if (list.isEmpty()) throw RatesApiException("Сервер не вернул курсы валют")
    return list
}

// Entity -> домен. Пустая таблица = курсов ещё не загружали (null).
fun List<RateEntity>.toSnapshot(zone: ZoneId = ZoneId.systemDefault()): RatesSnapshot? {
    if (isEmpty()) return null
    return RatesSnapshot(
        rates = map { CurrencyRate(it.code, it.name, it.unit, it.kztPerUnit) },
        updatedAt = formatUpdateTime(first().serverUpdatedUtc, zone),
        fetchedAtMillis = maxOf { it.fetchedAtMillis }
    )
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
    private val dao: RatesDao,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    // Курсы из базы. Flow присылает новый список после каждой записи в таблицу.
    // null значит, что курсы ещё ни разу не загружались.
    val snapshot: Flow<RatesSnapshot?> = dao.observeAll().map { it.toSnapshot() }

    // Текущие курсы из базы одним списком (нужны фоновой задаче, чтобы сравнить «до» и «после»)
    suspend fun latestRates(): List<CurrencyRate> = snapshot.first()?.rates.orEmpty()

    // Обновляет базу из сети. force = true: пользователь нажал «Обновить», но чаще раза в минуту
    // сервер всё равно не опрашиваем. При ошибке в базе остаются старые курсы.
    suspend fun refresh(force: Boolean = false): Result<Unit> {
        val lastFetch = dao.lastFetchedAt()
        if (lastFetch != null) {
            val age = clock() - lastFetch
            val limit = if (force) MIN_REFRESH_MILLIS else CACHE_MILLIS
            if (age < limit) return Result.success(Unit)
        }
        return try {
            dao.replaceAll(api.latest("KZT").toEntities(clock()))
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e   // отмену корутины пробрасываем, это не ошибка
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val CACHE_MILLIS = 60 * 60 * 1000L   // 1 час
        private const val MIN_REFRESH_MILLIS = 60 * 1000L  // 1 минута

        @Volatile
        private var _instance: RatesRepository? = null

        // Один общий репозиторий на приложение. Создаётся в HotelApp.onCreate.
        val instance: RatesRepository
            get() = checkNotNull(_instance) { "RatesRepository не создан: проверьте HotelApp в манифесте" }

        fun init(dao: RatesDao) {
            if (_instance == null) _instance = RatesRepository(RatesApiProvider.api, dao)
        }
    }
}
