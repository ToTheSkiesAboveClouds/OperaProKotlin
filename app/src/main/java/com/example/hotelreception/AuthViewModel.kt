package com.example.hotelreception

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// =====================================================================
// ViewModel входа. Проверяет поля формы, вызывает репозиторий и хранит состояние формы.
// Экран только рисует: идёт ли запрос (busy) и какая ошибка (error).
// =====================================================================

data class AuthFormState(
    val busy: Boolean = false,
    val error: String? = null
)

class AuthViewModel(
    private val repo: AuthRepository = AuthRepository.instance
) : ViewModel() {

    // Сессия: гость / вошёл / профиль недоступен. Пока Firebase не ответил, показываем Loading.
    val session: StateFlow<SessionState> = repo.session
        .onEach { state ->
            // Права для проверки в репозиториях обновляются при каждой смене сессии
            Access.role = (state as? SessionState.SignedIn)?.profile?.role
            Access.uid = (state as? SessionState.SignedIn)?.profile?.uid
            Access.name = (state as? SessionState.SignedIn)?.profile?.name
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    private val _form = MutableStateFlow(AuthFormState())
    val form: StateFlow<AuthFormState> = _form.asStateFlow()

    fun clearError() {
        if (_form.value.error != null) _form.value = _form.value.copy(error = null)
    }

    fun signIn(email: String, password: String) {
        if (_form.value.busy) return    // повторное нажатие во время запроса игнорируем
        val problem = AuthValidation.email(email) ?: AuthValidation.loginPassword(password)
        if (problem != null) {
            _form.value = AuthFormState(error = problem)
            return
        }
        launchAuth { repo.signIn(email, password) }
    }

    fun signUp(name: String, email: String, password: String, confirm: String) {
        if (_form.value.busy) return
        val problem = AuthValidation.name(name)
            ?: AuthValidation.email(email)
            ?: AuthValidation.password(password)
            ?: AuthValidation.confirm(password, confirm)
        if (problem != null) {
            _form.value = AuthFormState(error = problem)
            return
        }
        launchAuth { repo.signUp(name, email, password) }
    }

    // При успехе ничего больше делать не нужно: сессия сама станет SignedIn и приложение переключит экран
    private fun launchAuth(call: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _form.value = AuthFormState(busy = true)
            _form.value = call().fold(
                onSuccess = { AuthFormState() },
                onFailure = { AuthFormState(error = it.toAuthMessage()) }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch { repo.signOut() }
    }

    fun retryProfile() = repo.retrySync()
}
