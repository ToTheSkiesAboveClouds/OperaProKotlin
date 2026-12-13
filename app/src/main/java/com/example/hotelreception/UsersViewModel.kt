package com.example.hotelreception

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// =====================================================================
// ЭКРАН «ПОЛЬЗОВАТЕЛИ» (для IT-менеджера): заявки на одобрение и роли.
// Состояние: загрузка / список / ошибка. Список приходит из Firestore в реальном времени.
// =====================================================================
sealed interface UsersUiState {
    data object Loading : UsersUiState
    data class Success(
        val pending: List<UserProfile>,   // ждут одобрения
        val active: List<UserProfile>     // уже с ролью
    ) : UsersUiState
    data class Error(val message: String) : UsersUiState
}

// Чистая функция: делит список на заявки и активных (легко проверить тестом)
fun splitUsers(users: List<UserProfile>): UsersUiState.Success {
    val (pending, active) = users.partition { it.role == Role.PENDING }
    return UsersUiState.Success(
        pending = pending.sortedBy { it.name.lowercase() },
        active = active.sortedWith(compareBy({ it.role.ordinal }, { it.name.lowercase() }))
    )
}

class UsersViewModel(
    private val repo: AuthRepository = AuthRepository.instance
) : HotelViewModel() {

    val state: StateFlow<UsersUiState> = repo.observeUsers()
        .map<List<UserProfile>, UsersUiState> { splitUsers(it) }
        .catch { emit(UsersUiState.Error(it.toUsersMessage())) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UsersUiState.Loading)

    fun setRole(user: UserProfile, role: Role) {
        viewModelScope.launch {
            repo.setRole(user.uid, role).fold(
                onSuccess = { showMessage("Роль изменена: ${user.name} · ${role.title}") },
                onFailure = { showMessage(it.toAuthMessage()) }
            )
        }
    }
}

private fun Throwable.toUsersMessage(): String = when (this) {
    is com.google.firebase.firestore.FirebaseFirestoreException ->
        if (code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Нет доступа к списку пользователей"
        } else {
            "Не удалось загрузить список. Проверьте интернет"
        }
    else -> "Не удалось загрузить список пользователей"
}
