package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.ExpenseCategory
import com.example.data.TaskPriority
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private val ALLOWED_CURRENCIES = setOf("₹", "$", "€", "£")
private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

class DaygoCloudRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun tasksCol(uid: String) = userDoc(uid).collection("tasks")
    private fun notesCol(uid: String) = userDoc(uid).collection("notes")
    private fun expensesCol(uid: String) = userDoc(uid).collection("expenses")
    private fun eventsCol(uid: String) = userDoc(uid).collection("events")

    private fun <T> Flow<T>.handleListenerErrors(uid: String, path: String, op: OperationType): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- Real-time Observers ---
    fun observeProfile(): Flow<CloudUserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            userDoc(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        CloudUserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleListenerErrors(uid, path, OperationType.GET)
        )
    }

    fun observeTasks(): Flow<List<CloudTask>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/tasks"
        emitAll(
            tasksCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.completed }
                }
                .handleListenerErrors(uid, path, OperationType.LIST)
        )
    }

    fun observeNotes(): Flow<List<CloudNote>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/notes"
        emitAll(
            notesCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudNote::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleListenerErrors(uid, path, OperationType.LIST)
        )
    }

    fun observeExpenses(): Flow<List<CloudExpense>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/expenses"
        emitAll(
            expensesCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudExpense::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleListenerErrors(uid, path, OperationType.LIST)
        )
    }

    fun observeEvents(): Flow<List<CloudEvent>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/events"
        emitAll(
            eventsCol(uid)
                .orderBy("date", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .handleListenerErrors(uid, path, OperationType.LIST)
        )
    }

    private fun sanitizeMobile(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val digits = trimmed.filter(Char::isDigit)
        if (digits.isEmpty()) return ""
        val hasPlus = trimmed.startsWith("+")
        return if (hasPlus) {
            "+${digits.take(14)}"
        } else {
            digits.take(15)
        }
    }

    // --- Profile Mutations ---
    suspend fun ensureProfileInitialized(
        fallbackName: String,
        pendingMobile: String = ""
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val cleanPendingMobile = sanitizeMobile(pendingMobile)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val cleanName = fallbackName.trim().ifEmpty { "DAYGO User" }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "mobile" to cleanPendingMobile,
                    "currencySymbol" to "₹",
                    "monthlyBudget" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else if (cleanPendingMobile.isNotEmpty()) {
                ref.update(
                    mapOf(
                        "mobile" to cleanPendingMobile,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        mobile: String,
        currencySymbol: String? = null,
        monthlyBudget: Double? = null
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(100)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            val cleanMobile = sanitizeMobile(mobile)
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "mobile" to cleanMobile,
                    "currencySymbol" to (currencySymbol?.takeIf { it in ALLOWED_CURRENCIES } ?: "₹"),
                    "monthlyBudget" to (monthlyBudget?.coerceIn(0.0, 100_000_000.0) ?: 0.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "mobile" to cleanMobile,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                currencySymbol?.takeIf { it in ALLOWED_CURRENCIES }?.let { updates["currencySymbol"] = it }
                monthlyBudget?.let { updates["monthlyBudget"] = it.coerceIn(0.0, 100_000_000.0) }
                ref.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCurrency(currencySymbol: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(currencySymbol in ALLOWED_CURRENCIES) { "Unsupported currency." }
            val ref = userDoc(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "currencySymbol" to currencySymbol,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMonthlyBudget(budget: Double): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeBudget = budget.coerceIn(0.0, 100_000_000.0)
            val ref = userDoc(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "monthlyBudget" to safeBudget,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Tasks ---
    suspend fun addTask(title: String, priority: TaskPriority): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Task title is required." }
            val ref = tasksCol(uid).document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "completed" to false,
                "priority" to priority.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTask(taskId: String, title: String, priority: TaskPriority): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID required." }
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Task title is required." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "priority" to priority.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTask(taskId: String, newCompleted: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID required." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to newCompleted,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "Task ID required." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearCompletedTasks(completedIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            completedIds.filter { it.isNotBlank() }.forEach { id ->
                batch.delete(tasksCol(uid).document(id))
            }
            if (completedIds.isNotEmpty()) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Notes ---
    suspend fun addNote(title: String, content: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().ifEmpty { "Untitled Note" }.take(200)
            val cleanContent = content.trim().take(10_000)
            val ref = notesCol(uid).document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to cleanContent,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateNote(noteId: String, title: String, content: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.isNotBlank()) { "Note ID required." }
            val cleanTitle = title.trim().ifEmpty { "Untitled Note" }.take(200)
            val cleanContent = content.trim().take(10_000)
            val ref = notesCol(uid).document(noteId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notes/$noteId"
        return try {
            val uid = requireUserId()
            require(noteId.isNotBlank()) { "Note ID required." }
            val ref = notesCol(uid).document(noteId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Expenses ---
    suspend fun addExpense(
        title: String,
        amount: Double,
        category: ExpenseCategory,
        date: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Expense title is required." }
            require(amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
            require(ISO_DATE_REGEX.matches(date)) { "Date must be YYYY-MM-DD." }
            val ref = expensesCol(uid).document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "amount" to amount,
                "category" to category.name,
                "date" to date,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        expenseId: String,
        title: String,
        amount: Double,
        category: ExpenseCategory,
        date: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(expenseId.isNotBlank()) { "Expense ID required." }
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Expense title is required." }
            require(amount > 0.0 && amount <= 100_000_000.0) { "Amount must be greater than 0." }
            require(ISO_DATE_REGEX.matches(date)) { "Date must be YYYY-MM-DD." }
            val ref = expensesCol(uid).document(expenseId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to cleanTitle,
                    "amount" to amount,
                    "category" to category.name,
                    "date" to date,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/expenses/$expenseId"
        return try {
            val uid = requireUserId()
            require(expenseId.isNotBlank()) { "Expense ID required." }
            val ref = expensesCol(uid).document(expenseId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Events ---
    suspend fun addEvent(date: String, title: String, time: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/events"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Event title is required." }
            require(ISO_DATE_REGEX.matches(date)) { "Date must be YYYY-MM-DD." }
            val ref = eventsCol(uid).document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "date" to date,
                "title" to cleanTitle,
                "time" to time.trim().take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateEvent(eventId: String, date: String, title: String, time: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/events/$eventId"
        return try {
            val uid = requireUserId()
            require(eventId.isNotBlank()) { "Event ID required." }
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "Event title is required." }
            require(ISO_DATE_REGEX.matches(date)) { "Date must be YYYY-MM-DD." }
            val ref = eventsCol(uid).document(eventId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "date" to date,
                    "title" to cleanTitle,
                    "time" to time.trim().take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/events/$eventId"
        return try {
            val uid = requireUserId()
            require(eventId.isNotBlank()) { "Event ID required." }
            val ref = eventsCol(uid).document(eventId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllUserData(
        taskIds: List<String>,
        noteIds: List<String>,
        expenseIds: List<String>,
        eventIds: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            taskIds.filter { it.isNotBlank() }.forEach { batch.delete(tasksCol(uid).document(it)) }
            noteIds.filter { it.isNotBlank() }.forEach { batch.delete(notesCol(uid).document(it)) }
            expenseIds.filter { it.isNotBlank() }.forEach { batch.delete(expensesCol(uid).document(it)) }
            eventIds.filter { it.isNotBlank() }.forEach { batch.delete(eventsCol(uid).document(it)) }
            batch.update(
                userDoc(uid),
                mapOf(
                    "monthlyBudget" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
