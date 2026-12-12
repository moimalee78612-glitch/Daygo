package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.DaygoAssistantViewModel
import com.example.ai.DaygoContextSnapshot
import com.example.ai.configureAppCheck
import com.example.data.DayEvent
import com.example.data.DayExpense
import com.example.data.DayNote
import com.example.data.DayTask
import com.example.data.ThemeMode
import com.example.ui.DateFormatUtils
import com.example.ui.DaygoPage
import com.example.ui.DaygoViewModel
import com.example.ui.dialogs.BudgetDialog
import com.example.ui.dialogs.EventEditorDialog
import com.example.ui.dialogs.ExpenseEditorDialog
import com.example.ui.dialogs.NoteEditorDialog
import com.example.ui.dialogs.TaskEditorDialog
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.DaygoTheme
import kotlinx.coroutines.launch

private data class NavDestination(
    val page: DaygoPage,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryDestinations = listOf(
    NavDestination(DaygoPage.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    NavDestination(DaygoPage.TASKS, "Tasks", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle),
    NavDestination(DaygoPage.NOTES, "Notes", Icons.Rounded.Description, Icons.Outlined.Description),
    NavDestination(DaygoPage.EXPENSES, "Expenses", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavDestination(DaygoPage.PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.Person)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or AI calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            DaygoApp()
        }
    }
}

@Composable
fun DaygoApp() {
    val context = LocalContext.current
    val viewModel: DaygoViewModel = viewModel(factory = DaygoViewModel.provideFactory(context))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (state.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    DaygoTheme(darkTheme = darkTheme) {
        Crossfade(targetState = state.isLoggedIn, label = "auth_crossfade") { loggedIn ->
            if (!loggedIn) {
                LoginScreen(
                    initialName = state.userName,
                    initialMobile = state.mobile,
                    onLogin = { name, mobile ->
                        viewModel.login(name, mobile)
                    }
                )
            } else {
                DaygoDashboard(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaygoDashboard(
    viewModel: DaygoViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val assistantViewModel: DaygoAssistantViewModel = viewModel()
    val assistantState by assistantViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val contextSnapshot = remember(state) {
        DaygoContextSnapshot(
            userName = state.userName,
            currencySymbol = state.currencySymbol,
            monthlyBudget = state.monthlyBudget,
            tasks = state.tasks,
            notes = state.notes,
            expenses = state.expenses,
            events = state.events
        )
    }

    // Dialog states
    var showTaskDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<DayTask?>(null) }

    var showNoteDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<DayNote?>(null) }

    var showExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<DayExpense?>(null) }

    var showEventDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<DayEvent?>(null) }

    var showBudgetDialog by remember { mutableStateOf(false) }

    val page = state.currentPage
    val isSecondaryPage = page == DaygoPage.CALENDAR || page == DaygoPage.SETTINGS || page == DaygoPage.ASSISTANT

    BackHandler(enabled = page != DaygoPage.HOME) {
        when (page) {
            DaygoPage.SETTINGS -> viewModel.navigateTo(DaygoPage.PROFILE)
            DaygoPage.CALENDAR -> viewModel.navigateTo(DaygoPage.HOME)
            DaygoPage.ASSISTANT -> viewModel.navigateTo(DaygoPage.HOME)
            else -> viewModel.navigateTo(DaygoPage.HOME)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val pageTitle = when (page) {
            DaygoPage.HOME -> "DAYGO"
            DaygoPage.TASKS -> stringResource(R.string.nav_tasks)
            DaygoPage.NOTES -> stringResource(R.string.nav_notes)
            DaygoPage.EXPENSES -> stringResource(R.string.nav_expenses)
            DaygoPage.CALENDAR -> stringResource(R.string.nav_calendar)
            DaygoPage.ASSISTANT -> stringResource(R.string.nav_assistant)
            DaygoPage.PROFILE -> stringResource(R.string.nav_profile)
            DaygoPage.SETTINGS -> stringResource(R.string.nav_settings)
        }

        val pageSubtitle = when (page) {
            DaygoPage.HOME -> stringResource(R.string.tagline)
            DaygoPage.TASKS -> "${state.tasks.count { !it.completed }} pending"
            DaygoPage.NOTES -> "${state.notes.size} saved"
            DaygoPage.EXPENSES -> "${state.expenses.size} entries"
            DaygoPage.CALENDAR -> "${state.events.size} events"
            DaygoPage.ASSISTANT -> "Powered by Gemini"
            DaygoPage.PROFILE -> DateFormatUtils.formatMobile(state.mobile)
            DaygoPage.SETTINGS -> "Preferences & device data"
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (isExpanded) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.padding(top = 20.dp))
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = stringResource(R.string.cd_daygo_logo),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.padding(top = 20.dp))
                    primaryDestinations.forEach { dest ->
                        val selected = page == dest.page ||
                            (page == DaygoPage.SETTINGS && dest.page == DaygoPage.PROFILE)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.navigateTo(dest.page) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) },
                            modifier = Modifier.testTag("nav_rail_${dest.page.name.lowercase()}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        ),
                        navigationIcon = {
                            if (isSecondaryPage) {
                                IconButton(
                                    onClick = {
                                        if (page == DaygoPage.SETTINGS) {
                                            viewModel.navigateTo(DaygoPage.PROFILE)
                                        } else {
                                            viewModel.navigateTo(DaygoPage.HOME)
                                        }
                                    },
                                    modifier = Modifier.testTag("topbar_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back)
                                    )
                                }
                            }
                        },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (page == DaygoPage.HOME) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bolt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                }
                                Column {
                                    Text(
                                        text = pageTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (page == DaygoPage.HOME) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onBackground
                                        }
                                    )
                                    Text(
                                        text = pageSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            if (!isSecondaryPage) {
                                IconButton(
                                    onClick = { viewModel.navigateTo(DaygoPage.ASSISTANT) },
                                    modifier = Modifier.testTag("topbar_assistant_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = stringResource(R.string.cd_open_assistant),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.navigateTo(DaygoPage.CALENDAR) },
                                    modifier = Modifier.testTag("topbar_calendar_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = stringResource(R.string.cd_open_calendar),
                                        tint = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isExpanded && !isSecondaryPage) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            primaryDestinations.forEach { dest ->
                                val selected = page == dest.page
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest.page) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_bar_${dest.page.name.lowercase()}")
                                )
                            }
                        }
                    }
                },
                floatingActionButton = {
                    when (page) {
                        DaygoPage.TASKS -> FloatingActionButton(
                            onClick = {
                                editingTask = null
                                showTaskDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("fab_add_task")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add task")
                        }

                        DaygoPage.NOTES -> FloatingActionButton(
                            onClick = {
                                editingNote = null
                                showNoteDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("fab_add_note")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add note")
                        }

                        DaygoPage.EXPENSES -> FloatingActionButton(
                            onClick = {
                                editingExpense = null
                                showExpenseDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("fab_add_expense")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add expense")
                        }

                        DaygoPage.CALENDAR -> FloatingActionButton(
                            onClick = {
                                editingEvent = null
                                showEventDialog = true
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("fab_add_event")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add event")
                        }

                        else -> Unit
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 16.dp)
                    ) {
                        when (page) {
                            DaygoPage.HOME -> HomeScreen(
                                userName = state.userName,
                                currencySymbol = state.currencySymbol,
                                monthlyBudget = state.monthlyBudget,
                                tasks = state.tasks,
                                notes = state.notes,
                                expenses = state.expenses,
                                events = state.events,
                                onOpenTasks = { viewModel.navigateTo(DaygoPage.TASKS) },
                                onOpenNotes = { viewModel.navigateTo(DaygoPage.NOTES) },
                                onOpenExpenses = { viewModel.navigateTo(DaygoPage.EXPENSES) },
                                onOpenCalendar = { viewModel.navigateTo(DaygoPage.CALENDAR) },
                                onOpenAssistant = { viewModel.navigateTo(DaygoPage.ASSISTANT) },
                                onQuickAddTask = {
                                    editingTask = null
                                    showTaskDialog = true
                                },
                                onQuickAddNote = {
                                    editingNote = null
                                    showNoteDialog = true
                                },
                                onQuickAddExpense = {
                                    editingExpense = null
                                    showExpenseDialog = true
                                },
                                onToggleTask = { viewModel.toggleTask(it) }
                            )

                            DaygoPage.TASKS -> TasksScreen(
                                tasks = state.tasks,
                                onToggle = { viewModel.toggleTask(it) },
                                onEdit = {
                                    editingTask = it
                                    showTaskDialog = true
                                },
                                onDelete = { task ->
                                    viewModel.deleteTask(task)
                                    scope.launch { snackbarHostState.showSnackbar("Task deleted") }
                                },
                                onAddClick = {
                                    editingTask = null
                                    showTaskDialog = true
                                }
                            )

                            DaygoPage.NOTES -> NotesScreen(
                                notes = state.notes,
                                onEdit = {
                                    editingNote = it
                                    showNoteDialog = true
                                },
                                onDelete = { note ->
                                    viewModel.deleteNote(note)
                                    scope.launch { snackbarHostState.showSnackbar("Note deleted") }
                                },
                                onAddClick = {
                                    editingNote = null
                                    showNoteDialog = true
                                }
                            )

                            DaygoPage.EXPENSES -> ExpensesScreen(
                                expenses = state.expenses,
                                currencySymbol = state.currencySymbol,
                                monthlyBudget = state.monthlyBudget,
                                onEdit = {
                                    editingExpense = it
                                    showExpenseDialog = true
                                },
                                onDelete = { expense ->
                                    viewModel.deleteExpense(expense)
                                    scope.launch { snackbarHostState.showSnackbar("Expense deleted") }
                                },
                                onSetBudget = { showBudgetDialog = true },
                                onAddClick = {
                                    editingExpense = null
                                    showExpenseDialog = true
                                }
                            )

                            DaygoPage.CALENDAR -> CalendarScreen(
                                events = state.events,
                                selectedDate = state.selectedDate,
                                showAllEvents = state.showAllEvents,
                                onDateChange = { viewModel.selectDate(it) },
                                onToggleShowAll = { viewModel.setShowAllEvents(it) },
                                onEdit = {
                                    editingEvent = it
                                    showEventDialog = true
                                },
                                onDelete = { event ->
                                    viewModel.deleteEvent(event)
                                    scope.launch { snackbarHostState.showSnackbar("Event deleted") }
                                },
                                onAddClick = {
                                    editingEvent = null
                                    showEventDialog = true
                                }
                            )

                            DaygoPage.ASSISTANT -> AiAssistantScreen(
                                uiState = assistantState,
                                onSendMessage = { message ->
                                    assistantViewModel.sendMessage(message, contextSnapshot)
                                },
                                onGenerateDailyPlan = {
                                    assistantViewModel.generateDailyPlan(contextSnapshot)
                                },
                                onClearChat = { assistantViewModel.clearChat() },
                                onDismissError = { assistantViewModel.dismissError() },
                                onBack = { viewModel.navigateTo(DaygoPage.HOME) }
                            )

                            DaygoPage.PROFILE -> ProfileScreen(
                                userName = state.userName,
                                mobile = state.mobile,
                                completedTasks = state.tasks.count { it.completed },
                                totalNotes = state.notes.size,
                                totalEvents = state.events.size,
                                totalExpenses = state.expenses.sumOf { it.amount },
                                currencySymbol = state.currencySymbol,
                                onSave = { name, number ->
                                    viewModel.updateProfile(name, number)
                                    scope.launch { snackbarHostState.showSnackbar("Profile updated") }
                                },
                                onOpenCalendar = { viewModel.navigateTo(DaygoPage.CALENDAR) },
                                onOpenSettings = { viewModel.navigateTo(DaygoPage.SETTINGS) },
                                onLogout = { viewModel.logout() }
                            )

                            DaygoPage.SETTINGS -> SettingsScreen(
                                themeMode = state.themeMode,
                                currencySymbol = state.currencySymbol,
                                monthlyBudget = state.monthlyBudget,
                                completedTasksCount = state.tasks.count { it.completed },
                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                onCurrencyChange = { symbol ->
                                    viewModel.setCurrencySymbol(symbol)
                                    scope.launch { snackbarHostState.showSnackbar("Currency set to $symbol") }
                                },
                                onEditBudget = { showBudgetDialog = true },
                                onClearCompletedTasks = {
                                    viewModel.clearCompletedTasks()
                                    scope.launch { snackbarHostState.showSnackbar("Completed tasks cleared") }
                                },
                                onClearAllData = {
                                    viewModel.clearAllData()
                                    scope.launch { snackbarHostState.showSnackbar("All local data cleared") }
                                },
                                onBack = { viewModel.navigateTo(DaygoPage.PROFILE) },
                                onLogout = { viewModel.logout() }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Editor Dialogs ---
    if (showTaskDialog) {
        TaskEditorDialog(
            existing = editingTask,
            onDismiss = {
                showTaskDialog = false
                editingTask = null
            },
            onSave = { title, priority ->
                val current = editingTask
                if (current == null) {
                    viewModel.addTask(title, priority)
                } else {
                    viewModel.updateTask(current, title, priority)
                }
                showTaskDialog = false
                editingTask = null
            }
        )
    }

    if (showNoteDialog) {
        NoteEditorDialog(
            existing = editingNote,
            onDismiss = {
                showNoteDialog = false
                editingNote = null
            },
            onSave = { title, content ->
                val current = editingNote
                if (current == null) {
                    viewModel.addNote(title, content)
                } else {
                    viewModel.updateNote(current, title, content)
                }
                showNoteDialog = false
                editingNote = null
            }
        )
    }

    if (showExpenseDialog) {
        ExpenseEditorDialog(
            currencySymbol = state.currencySymbol,
            existing = editingExpense,
            onDismiss = {
                showExpenseDialog = false
                editingExpense = null
            },
            onSave = { title, amount, category, date ->
                val current = editingExpense
                if (current == null) {
                    viewModel.addExpense(title, amount, category, date)
                } else {
                    viewModel.updateExpense(current, title, amount, category, date)
                }
                showExpenseDialog = false
                editingExpense = null
            }
        )
    }

    if (showEventDialog) {
        EventEditorDialog(
            defaultDate = state.selectedDate,
            existing = editingEvent,
            onDismiss = {
                showEventDialog = false
                editingEvent = null
            },
            onSave = { date, title, time ->
                val current = editingEvent
                if (current == null) {
                    viewModel.addEvent(date, title, time)
                } else {
                    viewModel.updateEvent(current, date, title, time)
                }
                viewModel.selectDate(date)
                showEventDialog = false
                editingEvent = null
            }
        )
    }

    if (showBudgetDialog) {
        BudgetDialog(
            currencySymbol = state.currencySymbol,
            currentBudget = state.monthlyBudget,
            onDismiss = { showBudgetDialog = false },
            onSave = { budget ->
                viewModel.setMonthlyBudget(budget)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        if (budget > 0.0) "Monthly budget updated" else "Monthly budget cleared"
                    )
                }
                showBudgetDialog = false
            }
        )
    }
}
