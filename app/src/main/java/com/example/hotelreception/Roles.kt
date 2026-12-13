package com.example.hotelreception

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// =====================================================================
// РОЛИ И ПРАВА, а также три слоя моделей профиля пользователя:
//   UserDto (Firestore, облако)  ->  UserProfileEntity (Room, кэш на телефоне)  ->  UserProfile (домен, экраны)
// Гость это не роль в базе, а состояние «не вошёл» (SessionState.Guest).
// =====================================================================

// Отдельные права. Экраны и ViewModel спрашивают не «ты админ?», а «можно ли тебе это действие?»
enum class Permission {
    VIEW_HOTEL,          // смотреть брони, номера, запросы, смены
    EDIT_RESERVATIONS,   // создавать и менять брони, запросы
    ACCEPT_PAYMENTS,     // принимать оплаты и возвраты в биллинге
    MANAGE_SHIFT,        // открывать и закрывать кассовую смену
    DELETE_RESERVATION,  // удалять брони
    DELETE_SHIFT,        // удалять смены из истории
    MANAGE_ROOMS,        // добавлять и удалять номера
    MANAGE_CONTACTS,     // менять справочник внутренних телефонов
    MANAGE_USERS         // менять роли других пользователей
}

private val STAFF_PERMISSIONS = setOf(
    Permission.VIEW_HOTEL,
    Permission.EDIT_RESERVATIONS,
    Permission.ACCEPT_PAYMENTS,
    Permission.MANAGE_SHIFT
)

private val ADMIN_PERMISSIONS = STAFF_PERMISSIONS + setOf(
    Permission.DELETE_RESERVATION,
    Permission.DELETE_SHIFT,
    Permission.MANAGE_ROOMS,
    Permission.MANAGE_CONTACTS
)

// IT-менеджер управляет пользователями, но не работает с деньгами гостей (разделение обязанностей):
// брони и запросы он может только смотреть.
private val IT_PERMISSIONS = setOf(
    Permission.VIEW_HOTEL,
    Permission.MANAGE_USERS
)

enum class Role(val title: String, val permissions: Set<Permission>) {
    // Только что зарегистрировался: аккаунт есть, прав нет, пока IT-менеджер не одобрит заявку
    PENDING("Ожидает одобрения", emptySet()),
    STAFF("Сотрудник ресепшена", STAFF_PERMISSIONS),
    ADMIN("Администратор", ADMIN_PERMISSIONS),
    IT_MANAGER("IT-менеджер", IT_PERMISSIONS);

    fun can(permission: Permission): Boolean = permission in permissions

    companion object {
        // Неизвестная или пустая роль из облака получает наименьшие права (PENDING: доступа нет),
        // а не права сотрудника или администратора
        fun fromCode(code: String?): Role = entries.firstOrNull { it.name == code } ?: PENDING
    }
}

// ---------- Домен: то, с чем работают экраны ----------
data class UserProfile(
    val uid: String,
    val email: String,
    val name: String,
    val role: Role
)

// ---------- DTO: как профиль лежит в Firestore (users/{uid}) ----------
data class UserDto(
    val name: String,
    val email: String,
    val role: String
)

// ---------- Entity: кэш профиля в Room, чтобы после запуска без сети человек оставался в системе ----------
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val email: String,
    val name: String,
    val role: String,
    val updatedAtMillis: Long
)

fun UserDto.toEntity(uid: String, nowMillis: Long): UserProfileEntity =
    UserProfileEntity(uid = uid, email = email, name = name, role = role, updatedAtMillis = nowMillis)

fun UserProfileEntity.toDomain(): UserProfile =
    UserProfile(uid = uid, email = email, name = name, role = Role.fromCode(role))

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE uid = :uid")
    fun observe(uid: String): Flow<UserProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: UserProfileEntity)

    @Query("DELETE FROM user_profile")
    suspend fun deleteAll()
}
