package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY completed ASC, createdAt DESC")
    fun getAllTasks(): Flow<List<DayTask>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DayTask): Long

    @Update
    suspend fun update(task: DayTask)

    @Delete
    suspend fun delete(task: DayTask)

    @Query("DELETE FROM tasks WHERE completed = 1")
    suspend fun deleteCompleted()

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun getAllNotes(): Flow<List<DayNote>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: DayNote): Long

    @Update
    suspend fun update(note: DayNote)

    @Delete
    suspend fun delete(note: DayNote)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    fun getAllExpenses(): Flow<List<DayExpense>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: DayExpense): Long

    @Update
    suspend fun update(expense: DayExpense)

    @Delete
    suspend fun delete(expense: DayExpense)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface EventDao {
    @Query("SELECT * FROM events ORDER BY date ASC, time ASC, createdAt DESC")
    fun getAllEvents(): Flow<List<DayEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: DayEvent): Long

    @Update
    suspend fun update(event: DayEvent)

    @Delete
    suspend fun delete(event: DayEvent)

    @Query("DELETE FROM events")
    suspend fun deleteAll()
}
