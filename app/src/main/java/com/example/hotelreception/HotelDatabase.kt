package com.example.hotelreception

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// =====================================================================
// БАЗА ДАННЫХ Room. Файл базы "hotel.db" лежит в памяти приложения и сохраняется
// между запусками. Все таблицы перечислены в entities, запросы — в HotelDao и RatesDao.
//
// Версии схемы:
//  1: комнаты, брони, счета, запросы, смены
//  2: добавлена таблица rates (кэш курсов валют)
//  3: добавлена таблица user_profile (кэш профиля вошедшего пользователя)
//  4: добавлена таблица contacts (справочник внутренних телефонов)
// Схема каждой версии экспортируется в папку app/schemas (exportSchema = true),
// чтобы изменения базы можно было проверять и хранить в git.
// =====================================================================
@Database(
    entities = [
        RoomEntity::class,
        ReservationEntity::class,
        FolioEntity::class,
        RequestEntity::class,
        ShiftEntity::class,
        RateEntity::class,
        UserProfileEntity::class,
        ContactEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class HotelDatabase : RoomDatabase() {

    abstract fun dao(): HotelDao
    abstract fun ratesDao(): RatesDao
    abstract fun userProfileDao(): UserProfileDao
    abstract fun contactsDao(): ContactsDao

    companion object {
        // Миграция 1 -> 2: только добавляем новую таблицу. Старые данные (брони, счета) не трогаем.
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `rates` (" +
                        "`code` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`unit` INTEGER NOT NULL, " +
                        "`kztPerUnit` REAL NOT NULL, " +
                        "`serverUpdatedUtc` TEXT, " +
                        "`fetchedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`code`))"
                )
            }
        }

        // Миграция 2 -> 3: ещё одна новая таблица, данные отеля не трогаем
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `user_profile` (" +
                        "`uid` TEXT NOT NULL, " +
                        "`email` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`role` TEXT NOT NULL, " +
                        "`updatedAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`uid`))"
                )
            }
        }

        // Миграция 3 -> 4: таблица справочника телефонов. Остальные таблицы не трогаем.
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `contacts` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`groupName` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`ext` TEXT NOT NULL)"
                )
            }
        }

        @Volatile
        private var instance: HotelDatabase? = null

        // Одна база на всё приложение: её используют и HotelRepository, и RatesRepository
        fun getInstance(context: Context): HotelDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, HotelDatabase::class.java, "hotel.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
    }
}
