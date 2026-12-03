package com.example.ui.home

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.TtsUiState
import com.example.auth.signOut
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.ui.sheets.AddTaskSheet
import com.example.ui.sheets.AgentActionWorkspaceContent
import com.example.ui.sheets.AgentActionWorkspaceSheet
import com.example.ui.sheets.BrainDumpSheet
import com.example.ui.sheets.DeviceControlCenterSheet
import com.example.ui.sheets.SmartRescueSheet
import com.example.ui.theme.ThemePreference
import com.example.ui.workspace.ActivityLogTab
import com.example.ui.workspace.AssistantChatTab
import com.example.ui.workspace.TasksTabContent
import com.example.viewmodel.DataUiState
import com.example.viewmodel.MunjizViewModel
import kotlinx.coroutines.launch

enum class WorkspaceTab(
  val titleAr: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  TASKS("مهمة", Icons.Rounded.CheckCircle, Icons.Outlined.CheckCircle),
  ASSISTANT("المساعد", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
  LOG("الإنجاز", Icons.Rounded.Timeline, Icons.Outlined.Timeline),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MunjizHomeScreen(
  viewModel: MunjizViewModel,
  userDisplayName: String?,
  themePreference: ThemePreference,
  onChangeTheme: (ThemePreference) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember { CredentialManager.create(context) }

  val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
  val logsState by viewModel.logsState.collectAsStateWithLifecycle()
  val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
  val selectedEnergy by viewModel.selectedEnergy.collectAsStateWithLifecycle()
  val selectedMinutes by viewModel.selectedMinutes.collectAsStateWithLifecycle()
  val recommendationState by viewModel.recommendationState.collectAsStateWithLifecycle()
  val brainDumpState by viewModel.brainDumpState.collectAsStateWithLifecycle()
  val agentExecutionState by viewModel.agentExecutionState.collectAsStateWithLifecycle()
  val emailDispatchState by viewModel.emailDispatchState.collectAsStateWithLifecycle()
  val smartRescueState by viewModel.smartRescueState.collectAsStateWithLifecycle()
  val streamingAssistantText by viewModel.streamingAssistantText.collectAsStateWithLifecycle()
  val chatError by viewModel.chatError.collectAsStateWithLifecycle()
  val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
  val actionFeedback by viewModel.actionFeedback.collectAsStateWithLifecycle()
  val autoOpenTaskId by viewModel.autoOpenTaskId.collectAsStateWithLifecycle()
  val contactMatches by viewModel.contactMatches.collectAsStateWithLifecycle()
  val upcomingEvents by viewModel.upcomingCalendarEvents.collectAsStateWithLifecycle()

  var activeTab by remember { mutableStateOf(WorkspaceTab.TASKS) }
  var showBrainDumpSheet by remember { mutableStateOf(false) }
  var showSmartRescueSheet by remember { mutableStateOf(false) }
  var showAddTaskSheet by remember { mutableStateOf(false) }
  var showDeviceControlSheet by remember { mutableStateOf(false) }
  var selectedTaskId by remember { mutableStateOf<String?>(null) }
  var showThemeMenu by remember { mutableStateOf(false) }

  val snackbarHostState = remember { SnackbarHostState() }

  val allTasks = (tasksState as? DataUiState.Success)?.data.orEmpty()
  val activeTask: TaskItem? =
    remember(allTasks, selectedTaskId) {
      selectedTaskId?.let { id -> allTasks.firstOrNull { it.id == id } }
    }

  LaunchedEffect(autoOpenTaskId, allTasks) {
    val targetId = autoOpenTaskId
    if (targetId != null && allTasks.any { it.id == targetId }) {
      activeTab = WorkspaceTab.TASKS
      viewModel.resetAgentExecutionState()
      selectedTaskId = targetId
      viewModel.clearAutoOpenTask()
    }
  }

  LaunchedEffect(actionFeedback) {
    val msg = actionFeedback
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearFeedback()
    }
  }

  LaunchedEffect(ttsState) {
    val err = ttsState as? TtsUiState.Error
    if (err != null) {
      snackbarHostState.showSnackbar(err.message)
    }
  }

  BackHandler(enabled = activeTab != WorkspaceTab.TASKS) {
    activeTab = WorkspaceTab.TASKS
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 840.dp
    val isMediumOrWider = maxWidth >= 600.dp

    val pendingCount = allTasks.count { it.statusEnum() != TaskStatus.COMPLETED }

    Scaffold(
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(text = "مُنجِز", style = MaterialTheme.typography.titleLarge)
              Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = "$pendingCount متبقية",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          },
          actions = {
            IconButton(
              onClick = { showDeviceControlSheet = true },
              modifier = Modifier.size(48.dp).testTag("device_control_topbar_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = "التحكم بالجهاز والأمان",
                tint = MaterialTheme.colorScheme.primary,
              )
            }

            IconButton(
              onClick = { showThemeMenu = true },
              modifier = Modifier.size(48.dp).testTag("theme_menu_button"),
            ) {
              Icon(
                imageVector =
                  if (themePreference == ThemePreference.DARK) Icons.Rounded.DarkMode
                  else Icons.Rounded.LightMode,
                contentDescription = "تغيير مظهر التطبيق",
              )
            }
            DropdownMenu(
              expanded = showThemeMenu,
              onDismissRequest = { showThemeMenu = false },
            ) {
              ThemePreference.entries.forEach { pref ->
                DropdownMenuItem(
                  text = { Text("المظهر: ${pref.labelAr}") },
                  onClick = {
                    onChangeTheme(pref)
                    showThemeMenu = false
                  },
                )
              }
            }

            IconButton(
              onClick = {
                viewModel.stopSpeaking()
                signOut(credentialManager, scope)
              },
              modifier = Modifier.size(48.dp).testTag("sign_out_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = "تسجيل الخروج",
              )
            }
          },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.background
            ),
        )
      },
      bottomBar = {
        if (!isMediumOrWider) {
          NavigationBar {
            WorkspaceTab.entries.forEach { tab ->
              val selected = activeTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = { activeTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.titleAr,
                  )
                },
                label = { Text(tab.titleAr, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("nav_tab_${tab.name}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (isMediumOrWider) {
          NavigationRail {
            WorkspaceTab.entries.forEach { tab ->
              val selected = activeTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { activeTab = tab },
                icon = {
                  Icon(
                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                    contentDescription = tab.titleAr,
                  )
                },
                label = { Text(tab.titleAr, style = MaterialTheme.typography.labelMedium) },
                modifier = Modifier.testTag("rail_tab_${tab.name}"),
              )
            }
          }
          VerticalDivider()
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (!userDisplayName.isNullOrBlank()) {
              Text(
                text = "أهلاً $userDisplayName — لننجز الأهم بهدوء",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              WorkspaceTab.entries.forEachIndexed { index, tab ->
                SegmentedButton(
                  selected = activeTab == tab,
                  onClick = { activeTab = tab },
                  shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                  modifier = Modifier.testTag("segmented_tab_${tab.name}"),
                ) {
                  Text(tab.titleAr, style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }

          Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Crossfade(
              targetState = activeTab,
              modifier = Modifier.weight(1f).fillMaxHeight(),
              label = "workspace_tab",
            ) { tab ->
              when (tab) {
                WorkspaceTab.TASKS ->
                  TasksTabContent(
                    tasksState = tasksState,
                    selectedEnergy = selectedEnergy,
                    selectedMinutes = selectedMinutes,
                    recommendationState = recommendationState,
                    ttsState = ttsState,
                    onSelectEnergy = viewModel::setEnergy,
                    onSelectMinutes = viewModel::setMinutes,
                    onRecommendNow = viewModel::recommendTaskNow,
                    onOpenBrainDump = {
                      viewModel.resetBrainDumpState()
                      showBrainDumpSheet = true
                    },
                    onOpenSmartRescue = {
                      viewModel.resetSmartRescueState()
                      showSmartRescueSheet = true
                    },
                    onOpenAddTask = { showAddTaskSheet = true },
                    onOpenDeviceControl = { showDeviceControlSheet = true },
                    onOpenAgentWorkspace = { task ->
                      viewModel.resetAgentExecutionState()
                      selectedTaskId = task.id
                    },
                    onToggleTaskCompleted = viewModel::toggleTaskCompleted,
                    onDeleteTask = viewModel::deleteTask,
                    onToggleSpeak = viewModel::toggleSpeakText,
                  )
                WorkspaceTab.ASSISTANT ->
                  AssistantChatTab(
                    messagesState = messagesState,
                    streamingText = streamingAssistantText,
                    chatError = chatError,
                    ttsState = ttsState,
                    onSendMessage = viewModel::sendAssistantMessage,
                    onClearChat = viewModel::clearAssistantChat,
                    onToggleSpeak = viewModel::toggleSpeakText,
                    onShowFeedback = { msg ->
                      scope.launch { snackbarHostState.showSnackbar(msg) }
                    },
                  )
                WorkspaceTab.LOG ->
                  ActivityLogTab(
                    tasksState = tasksState,
                    logsState = logsState,
                  )
              }
            }

            if (isExpanded && activeTask != null) {
              VerticalDivider()
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.width(400.dp).fillMaxHeight(),
              ) {
                AgentActionWorkspaceContent(
                  task = activeTask,
                  agentState = agentExecutionState,
                  emailDispatchState = emailDispatchState,
                  ttsState = ttsState,
                  contacts = contactMatches,
                  onSearchContacts = { q -> viewModel.refreshContacts(context, q) },
                  onExecuteAgent = { viewModel.executeTaskWithAgent(activeTask) },
                  onSaveWorkspace = { edited, ch, to, subj, devType, devParam ->
                    viewModel.saveEditedWorkspace(
                      activeTask,
                      edited,
                      ch,
                      to,
                      subj,
                      devType,
                      devParam,
                    )
                  },
                  onSendGmail = { activity, to, subj, body, token, onConsent ->
                    viewModel.sendEmailViaGmail(
                      activity = activity,
                      task = activeTask,
                      recipient = to,
                      subject = subj,
                      body = body,
                      existingAccessToken = token,
                      onNeedsConsent = onConsent,
                      onSentClose = { selectedTaskId = null },
                    )
                  },
                  onCreateGoogleCalendar = { activity, title, desc, token, onConsent ->
                    viewModel.createGoogleCalendarEvent(
                      activity = activity,
                      task = activeTask,
                      title = title,
                      description = desc,
                      existingAccessToken = token,
                      onNeedsConsent = onConsent,
                      onDoneClose = { selectedTaskId = null },
                    )
                  },
                  onExecuteDeviceAction = { devType, devParam, draft ->
                    viewModel.executeDeviceTaskAction(
                      context = context,
                      task = activeTask,
                      actionType = devType,
                      param = devParam,
                      draftBody = draft,
                      onDoneClose = { selectedTaskId = null },
                    )
                  },
                  onExternalActionSent = { ch, to, subj, body, summary ->
                    viewModel.markExternalActionCompleted(activeTask, ch, to, subj, body, summary)
                    selectedTaskId = null
                  },
                  onToggleComplete = { viewModel.toggleTaskCompleted(activeTask) },
                  onToggleSpeak = viewModel::toggleSpeakText,
                  onShowFeedback = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                  },
                  modifier = Modifier.padding(16.dp),
                )
              }
            }
          }
        }
      }
    }

    if (showBrainDumpSheet) {
      BrainDumpSheet(
        brainDumpState = brainDumpState,
        onSubmit = { raw -> viewModel.processBrainDump(raw) { showBrainDumpSheet = false } },
        onDismiss = { showBrainDumpSheet = false },
      )
    }

    if (showSmartRescueSheet) {
      SmartRescueSheet(
        tasks = allTasks,
        rescueState = smartRescueState,
        ttsState = ttsState,
        onGenerateRescue = viewModel::generateSmartRescuePlan,
        onApplyRescue = { plan ->
          viewModel.applySmartRescuePlan(plan) { showSmartRescueSheet = false }
        },
        onToggleSpeak = viewModel::toggleSpeakText,
        onShowFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
        onDismiss = { showSmartRescueSheet = false },
      )
    }

    if (showAddTaskSheet) {
      AddTaskSheet(
        onAddTask = viewModel::addManualTask,
        onDismiss = { showAddTaskSheet = false },
      )
    }

    if (showDeviceControlSheet) {
      DeviceControlCenterSheet(
        upcomingEvents = upcomingEvents,
        onRefreshEvents = { act: Activity?, token: String? ->
          viewModel.refreshCalendarEvents(act, token)
        },
        onLogControlAction = viewModel::logQuickDeviceControl,
        onShowFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
        onDismiss = { showDeviceControlSheet = false },
      )
    }

    if (!isExpanded && activeTask != null) {
      AgentActionWorkspaceSheet(
        task = activeTask,
        agentState = agentExecutionState,
        emailDispatchState = emailDispatchState,
        ttsState = ttsState,
        contacts = contactMatches,
        onSearchContacts = { q -> viewModel.refreshContacts(context, q) },
        onExecuteAgent = { viewModel.executeTaskWithAgent(activeTask) },
        onSaveWorkspace = { edited, ch, to, subj, devType, devParam ->
          viewModel.saveEditedWorkspace(
            activeTask,
            edited,
            ch,
            to,
            subj,
            devType,
            devParam,
          )
        },
        onSendGmail = { activity, to, subj, body, token, onConsent, onClose ->
          viewModel.sendEmailViaGmail(
            activity = activity,
            task = activeTask,
            recipient = to,
            subject = subj,
            body = body,
            existingAccessToken = token,
            onNeedsConsent = onConsent,
            onSentClose = onClose,
          )
        },
        onCreateGoogleCalendar = { activity, title, desc, token, onConsent, onClose ->
          viewModel.createGoogleCalendarEvent(
            activity = activity,
            task = activeTask,
            title = title,
            description = desc,
            existingAccessToken = token,
            onNeedsConsent = onConsent,
            onDoneClose = onClose,
          )
        },
        onExecuteDeviceAction = { devType, devParam, draft, onClose ->
          viewModel.executeDeviceTaskAction(
            context = context,
            task = activeTask,
            actionType = devType,
            param = devParam,
            draftBody = draft,
            onDoneClose = onClose,
          )
        },
        onExternalActionSent = { ch, to, subj, body, summary ->
          viewModel.markExternalActionCompleted(activeTask, ch, to, subj, body, summary)
        },
        onToggleComplete = { viewModel.toggleTaskCompleted(activeTask) },
        onToggleSpeak = viewModel::toggleSpeakText,
        onShowFeedback = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
        onDismiss = { selectedTaskId = null },
      )
    }
  }
}
