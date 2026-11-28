package com.example.hotelreception

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

// =====================================================================
// Три состояния экрана курсов: загрузка, успех, ошибка.
// sealed interface: других вариантов нет, поэтому when в экране проверяется компилятором.
// =====================================================================
sealed interface RatesUiState {
    data object Loading : RatesUiState
    data class Success(val snapshot: RatesSnapshot) : RatesUiState
    data class Error(val message: String) : RatesUiState
}

class RatesViewModel(
    private val repo: RatesRepository = RatesRepository.instance
) : ViewModel() {

    private val _state = MutableStateFlow<RatesUiState>(RatesUiState.Loading)
    val state: StateFlow<RatesUiState> = _state.asStateFlow()

    private var loadJob: Job? = null

    init {
        load(force = false)
    }

    // Кнопки «Обновить» и «Повторить»
    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        if (loadJob?.isActive == true) return   // запрос уже идёт, второй не нужен
        loadJob = viewModelScope.launch {
            _state.value = RatesUiState.Loading
            repo.getRates(force).fold(
                onSuccess = { _state.value = RatesUiState.Success(it) },
                onFailure = { _state.value = RatesUiState.Error(it.toUserMessage()) }
            )
        }
    }
}

// Понятный текст ошибки вместо технического сообщения
fun Throwable.toUserMessage(): String = when (this) {
    is HttpException -> when (code()) {
        429 -> "Слишком много запросов. Подождите несколько минут и повторите"
        else -> "Ошибка сервера (код ${code()})"
    }
    is RatesApiException -> message ?: "Сервер не вернул курсы валют"
    // IOException: нет сети, нет соединения, тайм-аут
    is IOException -> "Нет связи с сервером. Проверьте интернет и повторите"
    else -> "Не удалось загрузить курсы валют"
}
