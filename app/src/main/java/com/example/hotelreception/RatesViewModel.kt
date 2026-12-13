package com.example.hotelreception

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

// =====================================================================
// Состояния экрана курсов.
//  Loading: в базе ещё нет курсов и идёт первая загрузка
//  Success: курсы есть (из базы). isRefreshing: идёт обновление из сети.
//           warning: последнее обновление не удалось, но показаны сохранённые курсы (офлайн)
//  Error:   курсов в базе нет и загрузить их не удалось
// sealed interface: других вариантов нет, поэтому when в экране проверяется компилятором.
// =====================================================================
sealed interface RatesUiState {
    data object Loading : RatesUiState
    data class Success(
        val snapshot: RatesSnapshot,
        val isRefreshing: Boolean = false,
        val warning: String? = null
    ) : RatesUiState
    data class Error(val message: String) : RatesUiState
}

// Что сейчас происходит с сетью (отдельно от данных, которые лежат в базе)
private sealed interface RefreshStatus {
    data object Idle : RefreshStatus
    data object Running : RefreshStatus
    data class Failed(val message: String) : RefreshStatus
}

class RatesViewModel(
    private val repo: RatesRepository = RatesRepository.instance
) : ViewModel() {

    private val refreshStatus = MutableStateFlow<RefreshStatus>(RefreshStatus.Idle)
    private var refreshJob: Job? = null

    // Состояние экрана = данные из базы (Flow) + состояние сети. Меняется само при записи в базу.
    val state: StateFlow<RatesUiState> = combine(repo.snapshot, refreshStatus) { snapshot, status ->
        when {
            snapshot != null -> RatesUiState.Success(
                snapshot = snapshot,
                isRefreshing = status is RefreshStatus.Running,
                warning = (status as? RefreshStatus.Failed)?.message
            )
            status is RefreshStatus.Failed -> RatesUiState.Error(status.message)
            else -> RatesUiState.Loading
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RatesUiState.Loading)

    init {
        refresh(force = false)   // автообновление при открытии экрана (если данные не свежие)
    }

    // Кнопки «Обновить» (force = true) и «Повторить»
    fun refresh(force: Boolean = true) {
        if (refreshJob?.isActive == true) return   // запрос уже идёт, второй не нужен
        refreshJob = viewModelScope.launch {
            refreshStatus.value = RefreshStatus.Running
            refreshStatus.value = repo.refresh(force).fold(
                onSuccess = { RefreshStatus.Idle },
                onFailure = { RefreshStatus.Failed(it.toUserMessage()) }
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
