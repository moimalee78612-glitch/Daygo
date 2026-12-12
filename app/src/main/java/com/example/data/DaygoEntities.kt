package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class DayTask(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val completed: Boolean = false,
    val priority: String = TaskPriority.NORMAL.name,
    val createdAt: Long = System.currentTimeMillis()
)

enum class TaskPriority(val label: String) {
    HIGH("High"),
    NORMAL("Normal"),
    LOW("Low")
}

@Entity(tableName = "notes")
data class DayNote(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses")
data class DayExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amount: Double,
    val category: String = ExpenseCategory.OTHER.name,
    val date: String,
    val createdAt: Long = System.currentTimeMillis()
)

enum class ExpenseCategory(val label: String) {
    FOOD("Food"),
    TRANSPORT("Travel"),
    BILLS("Bills"),
    SHOPPING("Shopping"),
    HEALTH("Health"),
    OTHER("Other")
}

@Entity(tableName = "events")
data class DayEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String, // YYYY-MM-DD
    val title: String,
    val time: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
