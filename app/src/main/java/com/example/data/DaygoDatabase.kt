package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DayTask::class,
        DayNote::class,
        DayExpense::class,
        DayEvent::class
    ],
    version = 1,
    exportSchema = false
)
abstract class DaygoDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun noteDao(): NoteDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var INSTANCE: DaygoDatabase? = null

        fun getDatabase(context: Context): DaygoDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    DaygoDatabase::class.java,
                    "daygo_database"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
