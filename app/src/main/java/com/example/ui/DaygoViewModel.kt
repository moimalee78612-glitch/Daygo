package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.DayEvent
import com.example.data.DayExpense
import com.example.data.DayNote
import com.example.data.DayTask
import com.example.data.DaygoDatabase
import com.example.data.DaygoPreferences
import com.example.data.DaygoRepository
import com.example.data.ExpenseCategory
import com.example.data.TaskPriority
import com.example.data.ThemeMode
import com.example.data.UserPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DaygoPage {
    HOME,
    TASKS,
    NOTES,
    EXPENSES,
    CALENDAR,
    ASSISTANT,
    PROFILE,
    SETTINGS
}

data class DaygoUiState(
    val isLoggedIn: Boolean = false,
    val userName: String = "",
    val mobile: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val currencySymbol: String = "₹",
    val monthlyBudget: Double = 0.0,
    val currentPage: DaygoPage = DaygoPage.HOME,
    val tasks: List<DayTask> = emptyList(),
    val notes: List<DayNote> = emptyList(),
    val expenses: List<DayExpense> = emptyList(),
    val events: List<DayEvent> = emptyList(),
    val selectedDate: String = DateFormatUtils.todayIso(),
    val showAllEvents: Boolean = false
)

class DaygoViewModel(
    private val repository: DaygoRepository,
    private val preferences: DaygoPreferences
) : ViewModel() {

    private val _prefs = MutableStateFlow(preferences.load())
    private val _currentPage = MutableStateFlow(DaygoPage.HOME)
    private val _selectedDate = MutableStateFlow(DateFormatUtils.todayIso())
    private val _showAllEvents = MutableStateFlow(false)

    val uiState: StateFlow<DaygoUiState> = combine(
        _prefs,
        _currentPage,
        _selectedDate,
        _showAllEvents,
        repository.tasks,
        repository.notes,
        repository.expenses,
        repository.events
    ) { values ->
        val prefs = values[0] as UserPrefs
        val page = values[1] as DaygoPage
        val selectedDate = values[2] as String
        val showAll = values[3] as Boolean
        @Suppress("UNCHECKED_CAST")
        val tasks = values[4] as List<DayTask>
        @Suppress("UNCHECKED_CAST")
        val notes = values[5] as List<DayNote>
        @Suppress("UNCHECKED_CAST")
        val expenses = values[6] as List<DayExpense>
        @Suppress("UNCHECKED_CAST")
        val events = values[7] as List<DayEvent>

        DaygoUiState(
            isLoggedIn = prefs.loggedIn,
            userName = prefs.userName,
            mobile = prefs.mobile,
            themeMode = prefs.themeMode,
            currencySymbol = prefs.currencySymbol,
            monthlyBudget = prefs.monthlyBudget,
            currentPage = page,
            tasks = tasks,
            notes = notes,
            expenses = expenses,
            events = events,
            selectedDate = selectedDate,
            showAllEvents = showAll
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DaygoUiState(
            isLoggedIn = _prefs.value.loggedIn,
            userName = _prefs.value.userName,
            mobile = _prefs.value.mobile,
            themeMode = _prefs.value.themeMode,
            currencySymbol = _prefs.value.currencySymbol,
            monthlyBudget = _prefs.value.monthlyBudget
        )
    )

    private fun refreshPrefs() {
        _prefs.value = preferences.load()
    }

    // --- Session & Profile ---
    fun login(name: String, mobile: String) {
        preferences.setSession(loggedIn = true, userName = name, mobile = mobile)
        _currentPage.value = DaygoPage.HOME
        refreshPrefs()
    }

    fun logout() {
        preferences.setLoggedIn(false)
        _currentPage.value = DaygoPage.HOME
        refreshPrefs()
    }

    fun updateProfile(name: String, mobile: String) {
        preferences.setProfile(userName = name, mobile = mobile)
        refreshPrefs()
    }

    // --- Navigation ---
    fun navigateTo(page: DaygoPage) {
        _currentPage.value = page
    }

    // --- Preferences ---
    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
        refreshPrefs()
    }

    fun setCurrencySymbol(symbol: String) {
        preferences.setCurrencySymbol(symbol)
        refreshPrefs()
    }

    fun setMonthlyBudget(amount: Double) {
        preferences.setMonthlyBudget(amount.coerceAtLeast(0.0))
        refreshPrefs()
    }

    // --- Tasks ---
    fun addTask(title: String, priority: TaskPriority) {
        viewModelScope.launch { repository.addTask(title, priority) }
    }

    fun updateTask(task: DayTask, title: String, priority: TaskPriority) {
        viewModelScope.launch {
            repository.updateTask(task.copy(title = title.trim(), priority = priority.name))
        }
    }

    fun toggleTask(task: DayTask) {
        viewModelScope.launch { repository.toggleTask(task) }
    }

    fun deleteTask(task: DayTask) {
        viewModelScope.launch { repository.deleteTask(task) }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch { repository.clearCompletedTasks() }
    }

    // --- Notes ---
    fun addNote(title: String, content: String) {
        viewModelScope.launch { repository.addNote(title, content) }
    }

    fun updateNote(note: DayNote, title: String, content: String) {
        viewModelScope.launch { repository.updateNote(note, title, content) }
    }

    fun deleteNote(note: DayNote) {
        viewModelScope.launch { repository.deleteNote(note) }
    }

    // --- Expenses ---
    fun addExpense(title: String, amount: Double, category: ExpenseCategory, date: String) {
        viewModelScope.launch { repository.addExpense(title, amount, category, date) }
    }

    fun updateExpense(
        expense: DayExpense,
        title: String,
        amount: Double,
        category: ExpenseCategory,
        date: String
    ) {
        viewModelScope.launch {
            repository.updateExpense(
                expense.copy(
                    title = title.trim(),
                    amount = amount,
                    category = category.name,
                    date = date
                )
            )
        }
    }

    fun deleteExpense(expense: DayExpense) {
        viewModelScope.launch { repository.deleteExpense(expense) }
    }

    // --- Events ---
    fun selectDate(isoDate: String) {
        _selectedDate.value = isoDate
        _showAllEvents.value = false
    }

    fun setShowAllEvents(showAll: Boolean) {
        _showAllEvents.value = showAll
    }

    fun addEvent(date: String, title: String, time: String) {
        viewModelScope.launch { repository.addEvent(date, title, time) }
    }

    fun updateEvent(event: DayEvent, date: String, title: String, time: String) {
        viewModelScope.launch {
            repository.updateEvent(event.copy(date = date, title = title.trim(), time = time.trim()))
        }
    }

    fun deleteEvent(event: DayEvent) {
        viewModelScope.launch { repository.deleteEvent(event) }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            preferences.setMonthlyBudget(0.0)
            refreshPrefs()
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val appContext = context.applicationContext
                    val db = DaygoDatabase.getDatabase(appContext)
                    val repo = DaygoRepository(
                        taskDao = db.taskDao(),
                        noteDao = db.noteDao(),
                        expenseDao = db.expenseDao(),
                        eventDao = db.eventDao()
                    )
                    val prefs = DaygoPreferences(appContext)
                    return DaygoViewModel(repo, prefs) as T
                }
            }
    }
}
