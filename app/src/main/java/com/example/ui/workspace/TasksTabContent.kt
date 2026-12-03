package com.example.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.TtsUiState
import com.example.data.EnergyLevel
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.data.TaskRecommendation
import com.example.data.TaskStatus
import com.example.ui.components.CategoryBadge
import com.example.ui.components.CompletedBadge
import com.example.ui.components.TtsSpeakButton
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.DataUiState

enum class TaskFilter(val labelAr: String) {
  ALL("الكل"),
  URGENT("عاجل"),
  DELEGATABLE("تنفيذ آلي"),
  DEFERRED("مؤجل"),
  COMPLETED("مكتمل"),
}

@Composable
fun TasksTabContent(
  tasksState: DataUiState<List<TaskItem>>,
  selectedEnergy: EnergyLevel,
  selectedMinutes: Int,
  recommendationState: AiTaskState<TaskRecommendation>,
  ttsState: TtsUiState,
  onSelectEnergy: (EnergyLevel) -> Unit,
  onSelectMinutes: (Int) -> Unit,
  onRecommendNow: () -> Unit,
  onOpenBrainDump: () -> Unit,
  onOpenSmartRescue: () -> Unit,
  onOpenAddTask: () -> Unit,
  onOpenDeviceControl: () -> Unit,
  onOpenAgentWorkspace: (TaskItem) -> Unit,
  onToggleTaskCompleted: (TaskItem) -> Unit,
  onDeleteTask: (TaskItem) -> Unit,
  onToggleSpeak: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var activeFilter by remember { mutableStateOf(TaskFilter.ALL) }

  val allTasks = (tasksState as? DataUiState.Success)?.data.orEmpty()
  val filteredTasks =
    remember(allTasks, activeFilter) {
      when (activeFilter) {
        TaskFilter.ALL -> allTasks.filter { it.statusEnum() != TaskStatus.COMPLETED }
        TaskFilter.URGENT ->
          allTasks.filter {
            it.statusEnum() != TaskStatus.COMPLETED && it.categoryEnum() == TaskCategory.URGENT
          }
        TaskFilter.DELEGATABLE ->
          allTasks.filter {
            it.statusEnum() != TaskStatus.COMPLETED && it.categoryEnum() == TaskCategory.DELEGATABLE
          }
        TaskFilter.DEFERRED ->
          allTasks.filter {
            it.statusEnum() != TaskStatus.COMPLETED &&
              (it.categoryEnum() == TaskCategory.DEFERRED ||
                it.statusEnum() == TaskStatus.DEFERRED)
          }
        TaskFilter.COMPLETED -> allTasks.filter { it.statusEnum() == TaskStatus.COMPLETED }
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Energy & Time Selector + Single Focus Recommendation Card
    item(key = "energy_time_card") {
      EnergyAndTimeCard(
        selectedEnergy = selectedEnergy,
        selectedMinutes = selectedMinutes,
        recommendationState = recommendationState,
        allTasks = allTasks,
        ttsState = ttsState,
        onSelectEnergy = onSelectEnergy,
        onSelectMinutes = onSelectMinutes,
        onRecommendNow = onRecommendNow,
        onOpenAgentWorkspace = onOpenAgentWorkspace,
        onToggleSpeak = onToggleSpeak,
      )
    }

    // 2. Quick Actions Row: Brain Dump + Smart Rescue + Manual Add
    item(key = "quick_actions") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onOpenBrainDump,
            modifier =
              Modifier.weight(1f).heightIn(min = 52.dp).testTag("brain_dump_button"),
            shape = RoundedCornerShape(16.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Psychology,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "تفريغ الفوضى", style = MaterialTheme.typography.labelLarge)
          }

          FilledTonalButton(
            onClick = onOpenSmartRescue,
            modifier =
              Modifier.weight(1f).heightIn(min = 52.dp).testTag("smart_rescue_button"),
            shape = RoundedCornerShape(16.dp),
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.MedicalServices,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "أنقذ يومي", style = MaterialTheme.typography.labelLarge)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onOpenAddTask,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_task_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "إضافة مهمة", style = MaterialTheme.typography.labelLarge)
          }

          OutlinedButton(
            onClick = onOpenDeviceControl,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_device_hub_button"),
            shape = RoundedCornerShape(14.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Tune,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "الجهاز والأمان", style = MaterialTheme.typography.labelLarge)
          }
        }
      }
    }

    // 3. Filter Chips
    item(key = "filter_chips") {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TaskFilter.entries.forEach { filter ->
          FilterChip(
            selected = activeFilter == filter,
            onClick = { activeFilter = filter },
            label = { Text(filter.labelAr, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("filter_${filter.name}"),
          )
        }
      }
    }

    // 4. Tasks List / Loading / Error / Empty
    when (tasksState) {
      is DataUiState.Loading -> {
        item(key = "loading_tasks") {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator()
          }
        }
      }
      is DataUiState.Error -> {
        item(key = "error_tasks") {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = tasksState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
      is DataUiState.Success -> {
        if (filteredTasks.isEmpty()) {
          item(key = "empty_tasks") {
            EmptyTasksCard(
              isCompletedTab = activeFilter == TaskFilter.COMPLETED,
              onOpenBrainDump = onOpenBrainDump,
            )
          }
        } else {
          items(items = filteredTasks, key = { it.id }) { task ->
            TaskItemCard(
              task = task,
              onOpenAgentWorkspace = { onOpenAgentWorkspace(task) },
              onToggleCompleted = { onToggleTaskCompleted(task) },
              onDelete = { onDeleteTask(task) },
            )
          }
        }
      }
    }

    item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
  }
}

@Composable
private fun EnergyAndTimeCard(
  selectedEnergy: EnergyLevel,
  selectedMinutes: Int,
  recommendationState: AiTaskState<TaskRecommendation>,
  allTasks: List<TaskItem>,
  ttsState: TtsUiState,
  onSelectEnergy: (EnergyLevel) -> Unit,
  onSelectMinutes: (Int) -> Unit,
  onRecommendNow: () -> Unit,
  onOpenAgentWorkspace: (TaskItem) -> Unit,
  onToggleSpeak: (String, String) -> Unit,
) {
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(24.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Bolt,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Text(
          text = "مؤشر الطاقة والوقت",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }

      // Energy selector
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        EnergyLevel.entries.forEach { level ->
          val isSelected = selectedEnergy == level
          FilterChip(
            selected = isSelected,
            onClick = { onSelectEnergy(level) },
            label = {
              Text(
                text = level.shortAr,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
              )
            },
            modifier =
              Modifier.weight(1f).heightIn(min = 48.dp).testTag("energy_${level.name}"),
          )
        }
      }

      // Time selector (15, 30, 60 min)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(15, 30, 60).forEach { mins ->
          val isSelected = selectedMinutes == mins
          FilterChip(
            selected = isSelected,
            onClick = { onSelectMinutes(mins) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            },
            label = { Text(text = "$mins دقيقة", style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("time_$mins"),
          )
        }
      }

      Button(
        onClick = onRecommendNow,
        enabled = recommendationState !is AiTaskState.Loading,
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("recommend_task_button"),
        shape = RoundedCornerShape(16.dp),
      ) {
        if (recommendationState is AiTaskState.Loading) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("يختار المساعد أنسب مهمة الآن...")
        } else {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("رشّح لي مهمة واحدة الآن", style = MaterialTheme.typography.labelLarge)
        }
      }

      AnimatedVisibility(
        visible = recommendationState is AiTaskState.Success || recommendationState is AiTaskState.Error,
        enter = fadeIn(animationSpec = spring()),
        exit = fadeOut(),
      ) {
        when (recommendationState) {
          is AiTaskState.Success -> {
            val rec = recommendationState.data
            val matchedTask = allTasks.firstOrNull { it.id == rec.taskId }
            if (matchedTask != null) {
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text(
                    text = "تركيزك الآن: ${matchedTask.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Text(
                    text = "${rec.reason}\n💡 البداية: ${rec.starterTip}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Button(
                      onClick = { onOpenAgentWorkspace(matchedTask) },
                      modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                      shape = RoundedCornerShape(14.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.SmartToy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("نفّذ معي", style = MaterialTheme.typography.labelMedium)
                    }

                    TtsSpeakButton(
                      ttsKey = "rec_${matchedTask.id}",
                      ttsState = ttsState,
                      onToggleSpeak = {
                        onToggleSpeak(
                          "rec_${matchedTask.id}",
                          "المهمة المرشحة لك الآن هي: ${matchedTask.title}. ${rec.reason}. ${rec.starterTip}",
                        )
                      },
                      compact = true,
                    )
                  }
                }
              }
            }
          }
          is AiTaskState.Error -> {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = recommendationState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
          else -> Unit
        }
      }
    }
  }
}

@Composable
private fun TaskItemCard(
  task: TaskItem,
  onOpenAgentWorkspace: () -> Unit,
  onToggleCompleted: () -> Unit,
  onDelete: () -> Unit,
) {
  val isDone = task.statusEnum() == TaskStatus.COMPLETED

  Card(
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (isDone) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
          else MaterialTheme.colorScheme.surfaceContainer
      ),
    shape = RoundedCornerShape(20.dp),
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onOpenAgentWorkspace)
        .testTag("task_card_${task.id}"),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        IconButton(
          onClick = onToggleCompleted,
          modifier = Modifier.size(48.dp).testTag("toggle_task_${task.id}"),
        ) {
          Icon(
            imageVector =
              if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (isDone) "إعادة فتح المهمة" else "تحديد المهمة كمكتملة",
            tint =
              if (isDone) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = task.title,
            style = MaterialTheme.typography.titleMedium,
            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
            color =
              if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
              else MaterialTheme.colorScheme.onSurface,
          )
          if (task.details.isNotBlank()) {
            Text(
              text = task.details,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        IconButton(
          onClick = onDelete,
          modifier = Modifier.size(48.dp).testTag("delete_task_${task.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "حذف المهمة",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        if (isDone) {
          CompletedBadge()
        } else {
          CategoryBadge(task.categoryEnum())
        }

        Text(
          text = "• ${task.estimatedMinutes} د",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = "• ${task.energyEnum().shortAr}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (task.firstStep.isNotBlank() && !isDone) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = "خطوة البدء: ${task.firstStep}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        FilledTonalButton(
          onClick = onOpenAgentWorkspace,
          modifier = Modifier.heightIn(min = 48.dp).testTag("execute_with_agent_${task.id}"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.SmartToy,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = if (task.agentDraft.isNotBlank()) "عرض مخرج الوكيل" else "نفّذ معي",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun EmptyTasksCard(isCompletedTab: Boolean, onOpenBrainDump: () -> Unit) {
  Card(
    colors =
      CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    shape = RoundedCornerShape(24.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Image(
        painter = painterResource(id = R.drawable.img_empty_tasks_1796055603095),
        contentDescription = "صفحة مهام هادئة",
        modifier = Modifier.size(140.dp).clip(RoundedCornerShape(20.dp)),
        contentScale = ContentScale.Crop,
      )
      Text(
        text = if (isCompletedTab) "لم تنجز مهام بعد اليوم" else "ذهنك صافٍ الآن",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text =
          if (isCompletedTab) "أكمل مهمة واحدة لتظهر هنا في سجل نجاحاتك."
          else "اضغط على \"تفريغ الفوضى\" واكتب كل ما يدور في بالك ليرتبه الوكيل لك.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (!isCompletedTab) {
        Button(
          onClick = onOpenBrainDump,
          modifier = Modifier.heightIn(min = 48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("ابدأ تفريغ الفوضى", style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}
