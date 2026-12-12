package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DayTask
import com.example.data.TaskPriority
import com.example.ui.DateFormatUtils
import com.example.ui.components.DaygoEmptyState
import com.example.ui.components.PriorityBadge
import com.example.ui.theme.DaygoGreen

private enum class TaskFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Done")
}

@Composable
fun TasksScreen(
    tasks: List<DayTask>,
    onToggle: (DayTask) -> Unit,
    onEdit: (DayTask) -> Unit,
    onDelete: (DayTask) -> Unit,
    onAddClick: () -> Unit
) {
    var filter by remember { mutableStateOf(TaskFilter.ALL) }
    val completedCount = tasks.count { it.completed }
    val progress = if (tasks.isEmpty()) 0f else completedCount.toFloat() / tasks.size.toFloat()

    val visibleTasks = remember(tasks, filter) {
        when (filter) {
            TaskFilter.ALL -> tasks
            TaskFilter.PENDING -> tasks.filterNot { it.completed }
            TaskFilter.COMPLETED -> tasks.filter { it.completed }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Progress Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Task Progress",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "$completedCount of ${tasks.size} completed",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (progress == 1f && tasks.isNotEmpty()) DaygoGreen else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (progress == 1f && tasks.isNotEmpty()) DaygoGreen else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
            }
        }

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TaskFilter.entries.forEach { item ->
                val count = when (item) {
                    TaskFilter.ALL -> tasks.size
                    TaskFilter.PENDING -> tasks.count { !it.completed }
                    TaskFilter.COMPLETED -> completedCount
                }
                FilterChip(
                    selected = filter == item,
                    onClick = { filter = item },
                    label = { Text("${item.label} ($count)") },
                    modifier = Modifier.testTag("task_filter_${item.name.lowercase()}")
                )
            }
        }

        if (visibleTasks.isEmpty()) {
            DaygoEmptyState(
                icon = Icons.Rounded.TaskAlt,
                title = when (filter) {
                    TaskFilter.ALL -> "No tasks yet"
                    TaskFilter.PENDING -> "All tasks completed!"
                    TaskFilter.COMPLETED -> "No completed tasks yet"
                },
                subtitle = when (filter) {
                    TaskFilter.ALL -> "Break your day into focused, achievable tasks."
                    TaskFilter.PENDING -> "Great work — take a breather or add a new goal."
                    TaskFilter.COMPLETED -> "Check off tasks to build your daily momentum."
                },
                actionLabel = if (filter == TaskFilter.COMPLETED) null else "Add Task",
                onAction = if (filter == TaskFilter.COMPLETED) null else onAddClick
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleTasks, key = { it.id }) { task ->
                    val priority = runCatching { TaskPriority.valueOf(task.priority) }
                        .getOrDefault(TaskPriority.NORMAL)
                    val cardColor by animateColorAsState(
                        targetValue = if (task.completed) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        label = "task_card_color"
                    )

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        elevation = CardDefaults.cardElevation(defaultElevation = if (task.completed) 0.dp else 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onToggle(task) }
                            .testTag("task_item_${task.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onToggle(task) }) {
                                Icon(
                                    imageVector = if (task.completed) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = if (task.completed) "Completed" else "Mark complete",
                                    tint = if (task.completed) DaygoGreen else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (task.completed) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    textDecoration = if (task.completed) {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PriorityBadge(priority = priority)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = DateFormatUtils.displayTimestamp(task.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { onEdit(task) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit task",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(onClick = { onDelete(task) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
