package com.example.hotelreception

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// =====================================================================
// СПРАВОЧНИК ВНУТРЕННИХ ТЕЛЕФОНОВ в базе Room (таблица contacts).
// Раньше номера были написаны в коде. Теперь справочник пустой, а администратор заполняет его в приложении.
// Читают все сотрудники, менять может только роль с правом MANAGE_CONTACTS.
// =====================================================================

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val groupName: String,
    val label: String,
    val ext: String
)

@Dao
interface ContactsDao {
    @Query("SELECT * FROM contacts ORDER BY groupName COLLATE NOCASE, label COLLATE NOCASE")
    fun observeAll(): Flow<List<ContactEntity>>

    @Insert
    suspend fun insert(item: ContactEntity)

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun delete(id: Int)
}

// Entity -> домен: строки таблицы собираются в отделы (группы) с их номерами
fun List<ContactEntity>.toGroups(): List<ContactGroup> =
    groupBy { it.groupName }.map { (name, items) ->
        ContactGroup(name, items.map { ContactEntry(label = it.label, ext = it.ext, id = it.id) })
    }

class ContactsRepository(private val dao: ContactsDao) {

    val groups: Flow<List<ContactGroup>> = dao.observeAll().map { it.toGroups() }

    suspend fun add(group: String, label: String, ext: String): Outcome {
        if (!Access.can(Permission.MANAGE_CONTACTS)) return Outcome.Failure(Access.DENIED)
        validateContact(group, label, ext)?.let { return Outcome.Failure(it) }
        dao.insert(ContactEntity(groupName = group.trim(), label = label.trim(), ext = ext.trim()))
        return Outcome.Success("Контакт добавлен: ${label.trim()} · ${ext.trim()}")
    }

    suspend fun delete(id: Int): Outcome {
        if (!Access.can(Permission.MANAGE_CONTACTS)) return Outcome.Failure(Access.DENIED)
        dao.delete(id)
        return Outcome.Success("Контакт удалён")
    }

    companion object {
        @Volatile
        private var _instance: ContactsRepository? = null

        val instance: ContactsRepository
            get() = checkNotNull(_instance) { "ContactsRepository не создан: проверьте HotelApp" }

        fun init(dao: ContactsDao) {
            if (_instance == null) _instance = ContactsRepository(dao)
        }
    }
}

// Проверка полей формы. Возвращает текст ошибки или null.
fun validateContact(group: String, label: String, ext: String): String? = when {
    group.isBlank() -> "Укажите отдел"
    group.trim().length > 40 -> "Название отдела длиннее 40 символов"
    label.isBlank() -> "Укажите имя или должность"
    label.trim().length > 40 -> "Имя длиннее 40 символов"
    ext.isBlank() -> "Укажите внутренний номер"
    ext.trim().length > 12 || ext.trim().any { !(it.isDigit() || it in "+- ") } -> "Номер: только цифры, до 12 символов"
    else -> null
}
