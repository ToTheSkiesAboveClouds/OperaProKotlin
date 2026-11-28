package com.example.hotelreception

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

// =====================================================================
// СЛОЙ API (Retrofit). Здесь только описание запроса и классы ответа сервера.
// Экраны и ViewModel сюда не обращаются: они работают через RatesRepository.
//
// Используем бесплатный API курсов валют https://open.er-api.com (ключ не нужен).
// Запрос:  GET https://open.er-api.com/v6/latest/KZT
// Ответ:   { "result": "success", "time_last_update_utc": "...", "base_code": "KZT",
//            "rates": { "USD": 0.0019, "EUR": 0.0016, ... } }
// Это значит: 1 тенге = 0.0019 доллара.
// =====================================================================

// Классы данных под JSON ответа. @SerializedName связывает имя поля в JSON с именем в Kotlin.
// Поля сделаны nullable (?): Gson не знает про null-безопасность Kotlin, и если сервер
// пришлёт неполный ответ, приложение не упадёт, а покажет ошибку.
data class ExchangeRatesResponse(
    @SerializedName("result") val result: String?,
    @SerializedName("base_code") val baseCode: String?,
    @SerializedName("time_last_update_utc") val lastUpdateUtc: String?,
    @SerializedName("rates") val rates: Map<String, Double>?
)

// Описание запроса. suspend означает, что вызов выполняется в корутине:
// Retrofit сам делает сетевой запрос в фоне и не блокирует главный поток.
interface ExchangeRatesApi {
    @GET("v6/latest/{base}")
    suspend fun latest(@Path("base") base: String): ExchangeRatesResponse
}

// Создание Retrofit в одном месте. by lazy: объект создаётся при первом обращении и дальше переиспользуется.
object RatesApiProvider {
    private const val BASE_URL = "https://open.er-api.com/"

    val api: ExchangeRatesApi by lazy {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ExchangeRatesApi::class.java)
    }
}
