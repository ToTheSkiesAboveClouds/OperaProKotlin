package com.example.hotelreception

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

// =====================================================================
// ПРОВЕРКА ПРАВ В ОДНОМ МЕСТЕ.
// Два уровня защиты:
//  1) Экран прячет кнопки, на которые у роли нет прав (удобство).
//  2) Репозиторий проверяет право перед записью в базу (настоящая защита).
// Кнопку можно показать по ошибке или вызвать действие другим путём, поэтому главная проверка на втором уровне.
// Access.role обновляет AuthViewModel при каждой смене сессии (вход, выход, смена роли).
// =====================================================================
object Access {
    @Volatile
    var role: Role? = null

    @Volatile
    var uid: String? = null

    // Имя вошедшего: подставляется как «кассир» смены и «автор» запроса
    @Volatile
    var name: String? = null

    val displayName: String get() = name ?: CURRENT_USER

    fun can(permission: Permission): Boolean = role?.can(permission) == true

    const val DENIED = "Недостаточно прав для этого действия"
}

// Роль для экранов (кладётся в AppRoot). null = роли нет.
val LocalRole = staticCompositionLocalOf<Role?> { null }

@Composable
fun hasPermission(permission: Permission): Boolean = LocalRole.current?.can(permission) == true
