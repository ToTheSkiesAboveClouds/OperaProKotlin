package com.example.hotelreception

import android.app.Application
import com.google.firebase.FirebaseApp

// Класс Application создаётся один раз при запуске процесса, раньше любой Activity.
// Здесь открывается база данных Room и создаются репозитории (отель, курсы валют, вход).
class HotelApp : Application() {
    override fun onCreate() {
        super.onCreate()
        HotelRepository.init(this)
        val database = HotelDatabase.getInstance(this)
        RatesRepository.init(database.ratesDao())
        NotificationHelper.createChannels(this)
        ContactsRepository.init(database.contactsDao())
        // Без личного google-services.json Firebase не запускается: приложение покажет подсказку из README
        if (FirebaseApp.getApps(this).isNotEmpty()) {
            AuthRepository.init(database.userProfileDao())
        }
    }
}
