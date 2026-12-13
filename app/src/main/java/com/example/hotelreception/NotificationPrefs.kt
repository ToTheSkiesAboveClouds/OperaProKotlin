package com.example.hotelreception

import android.content.Context
import androidx.core.content.edit

// Маленькие настройки уведомлений (SharedPreferences): включены ли, когда была последняя проверка и чем закончилась.
// Это не пользовательские данные, а настройка устройства, поэтому Room для неё не нужен.
object NotificationPrefs {
    private const val FILE = "notification_prefs"
    private const val KEY_ENABLED = "rates_enabled"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_LAST_STATUS = "last_status"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, value: Boolean) = prefs(context).edit { putBoolean(KEY_ENABLED, value) }

    fun lastCheckMillis(context: Context): Long = prefs(context).getLong(KEY_LAST_CHECK, 0L)

    fun lastStatus(context: Context): String = prefs(context).getString(KEY_LAST_STATUS, "").orEmpty()

    fun saveCheck(context: Context, millis: Long, status: String) = prefs(context).edit {
        putLong(KEY_LAST_CHECK, millis)
        putString(KEY_LAST_STATUS, status)
    }
}
