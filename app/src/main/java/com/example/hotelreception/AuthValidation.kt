package com.example.hotelreception

// =====================================================================
// ПРОВЕРКА ПОЛЕЙ ФОРМЫ ВХОДА. Чистые функции без Android: легко проверить обычным тестом.
// Каждая возвращает текст ошибки или null, если всё хорошо.
// =====================================================================
object AuthValidation {

    private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun name(value: String): String? = when {
        value.isBlank() -> "Введите имя"
        value.trim().length < 2 -> "Имя слишком короткое"
        value.trim().length > 50 -> "Имя слишком длинное"
        else -> null
    }

    fun email(value: String): String? = when {
        value.isBlank() -> "Введите email"
        !EMAIL.matches(value.trim()) -> "Неверный формат email"
        else -> null
    }

    // Правило пароля: от 8 символов, есть буква и цифра
    fun password(value: String): String? = when {
        value.isEmpty() -> "Введите пароль"
        value.length < 8 -> "Пароль короче 8 символов"
        value.none { it.isLetter() } || value.none { it.isDigit() } -> "В пароле нужны буквы и цифры"
        else -> null
    }

    fun confirm(password: String, confirm: String): String? =
        if (password != confirm) "Пароли не совпадают" else null

    // При входе формат пароля не проверяем (правила могли быть другими при регистрации), только что он не пустой
    fun loginPassword(value: String): String? = if (value.isEmpty()) "Введите пароль" else null
}
