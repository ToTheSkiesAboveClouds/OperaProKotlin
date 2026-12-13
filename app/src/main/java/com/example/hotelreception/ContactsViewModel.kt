package com.example.hotelreception

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ContactsUiState(
    val query: String,
    val groups: List<ContactGroup>,
    val isEmpty: Boolean          // справочник пуст совсем (не из-за поиска)
)

// Чистая функция: поиск по отделу, имени и номеру
fun filterContacts(all: List<ContactGroup>, query: String): List<ContactGroup> {
    val q = query.trim()
    if (q.isEmpty()) return all
    return all.mapNotNull { group ->
        if (group.name.contains(q, ignoreCase = true)) {
            group
        } else {
            val found = group.entries.filter { it.label.contains(q, ignoreCase = true) || it.ext.contains(q) }
            if (found.isEmpty()) null else group.copy(entries = found)
        }
    }
}

// Справочник внутренних телефонов. Данные приходят из Room (Flow), поэтому после добавления
// или удаления контакта список обновляется сам.
class ContactsViewModel(
    private val repo: ContactsRepository = ContactsRepository.instance
) : HotelViewModel() {

    private val query = MutableStateFlow("")

    val state: StateFlow<ContactsUiState> = combine(repo.groups, query) { all, q ->
        ContactsUiState(query = q, groups = filterContacts(all, q), isEmpty = all.isEmpty())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ContactsUiState(query = "", groups = emptyList(), isEmpty = true)
    )

    fun onQueryChange(value: String) {
        query.value = value
    }

    fun add(group: String, label: String, ext: String, onDone: (Outcome) -> Unit = {}) =
        launchReport(onDone) { repo.add(group, label, ext) }

    fun delete(id: Int) = launchReport { repo.delete(id) }
}
