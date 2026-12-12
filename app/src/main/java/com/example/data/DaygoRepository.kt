package com.example.data

import kotlinx.coroutines.flow.Flow

class DaygoRepository(
    private val taskDao: TaskDao,
    private val noteDao: NoteDao,
    private val expenseDao: ExpenseDao,
    private val eventDao: EventDao
) {
    val tasks: Flow<List<DayTask>> = taskDao.getAllTasks()
    val notes: Flow<List<DayNote>> = noteDao.getAllNotes()
    val expenses: Flow<List<DayExpense>> = expenseDao.getAllExpenses()
    val events: Flow<List<DayEvent>> = eventDao.getAllEvents()

    suspend fun addTask(title: String, priority: TaskPriority = TaskPriority.NORMAL) {
        taskDao.insert(DayTask(title = title.trim(), priority = priority.name))
    }

    suspend fun updateTask(task: DayTask) {
        taskDao.update(task)
    }

    suspend fun toggleTask(task: DayTask) {
        taskDao.update(task.copy(completed = !task.completed))
    }

    suspend fun deleteTask(task: DayTask) {
        taskDao.delete(task)
    }

    suspend fun clearCompletedTasks() {
        taskDao.deleteCompleted()
    }

    suspend fun addNote(title: String, content: String) {
        noteDao.insert(
            DayNote(
                title = title.trim(),
                content = content.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateNote(note: DayNote, title: String, content: String) {
        noteDao.update(
            note.copy(
                title = title.trim(),
                content = content.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteNote(note: DayNote) {
        noteDao.delete(note)
    }

    suspend fun addExpense(
        title: String,
        amount: Double,
        category: ExpenseCategory,
        date: String
    ) {
        expenseDao.insert(
            DayExpense(
                title = title.trim(),
                amount = amount,
                category = category.name,
                date = date
            )
        )
    }

    suspend fun updateExpense(expense: DayExpense) {
        expenseDao.update(expense)
    }

    suspend fun deleteExpense(expense: DayExpense) {
        expenseDao.delete(expense)
    }

    suspend fun addEvent(date: String, title: String, time: String) {
        eventDao.insert(
            DayEvent(
                date = date.trim(),
                title = title.trim(),
                time = time.trim()
            )
        )
    }

    suspend fun updateEvent(event: DayEvent) {
        eventDao.update(event)
    }

    suspend fun deleteEvent(event: DayEvent) {
        eventDao.delete(event)
    }

    suspend fun clearAllData() {
        taskDao.deleteAll()
        noteDao.deleteAll()
        expenseDao.deleteAll()
        eventDao.deleteAll()
    }
}
