package com.example.hotelreception

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// Всё, что нужно экрану "Профиль": кто работает и в каком состоянии кассовая смена.
// Пока в приложении нет входа в аккаунт, имя берётся из константы CURRENT_USER.
data class ProfileUiState(
    val userName: String,
    val shift: Shift?        // открытая смена (с живыми итогами) или null
)

private fun HotelData.toProfileState() = ProfileUiState(
    userName = CURRENT_USER,
    shift = openShift()?.let { withLiveTotals(it) }
)

class ProfileViewModel(
    repo: HotelRepository = HotelRepository.instance
) : HotelViewModel() {

    val state: StateFlow<ProfileUiState> = repo.data
        .map { it.toProfileState() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = repo.data.value.toProfileState()
        )
}
