package com.example.hotelreception

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

// =====================================================================
// DAO курсов валют. observeAll() возвращает Flow: когда репозиторий записывает новые курсы,
// Room сам присылает свежий список, и экран обновляется без ручной перезагрузки.
// =====================================================================
@Dao
abstract class RatesDao {

    @Query("SELECT * FROM rates ORDER BY rowid")
    abstract fun observeAll(): Flow<List<RateEntity>>

    // Когда курсы получали в последний раз (null, если таблица пуста)
    @Query("SELECT MAX(fetchedAtMillis) FROM rates")
    abstract suspend fun lastFetchedAt(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(items: List<RateEntity>)

    @Query("DELETE FROM rates")
    abstract suspend fun deleteAll()

    // Заменяем весь список разом: если запись упадёт посередине, останутся старые курсы.
    // (Тело у @Transaction-метода Room допускает в абстрактном классе)
    @Transaction
    open suspend fun replaceAll(items: List<RateEntity>) {
        deleteAll()
        insertAll(items)
    }
}
