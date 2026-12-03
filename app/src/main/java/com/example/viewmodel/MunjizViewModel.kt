package com.example.viewmodel

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.CalendarEventSummary
import com.example.actions.ContactMatch
import com.example.actions.DeviceControlManager
import com.example.actions.GmailAndActionExecutor
import com.example.actions.GmailSendOutcome
import com.example.actions.GoogleWorkspaceOutcome
import com.example.ai.GeminiTtsPlayer
import com.example.ai.MunjizAiService
import com.example.ai.TtsUiState
import com.example.data.ActionChannel
import com.example.data.ActivityLog
import com.example.data.AgentExecutionResult
import com.example.data.AssistantIntentRoute
import com.example.data.AssistantMessage
import com.example.data.DeviceActionType
import com.example.data.EnergyLevel
import com.example.data.LogActionType
import com.example.data.LogActor
import com.example.data.MunjizRepository
import com.example.data.SmartRescuePlan
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.data.TaskRecommendation
import com.example.data.TaskStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
  data object Loading : DataUiState<Nothing>
  data class Success<T>(val data: T) : DataUiState<T>
  data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AiTaskState<out T> {
  data object Idle : AiTaskState<Nothing>
  data object Loading : AiTaskState<Nothing>
  data class Success<T>(val data: T) : AiTaskState<T>
  data class Error(val message: String) : AiTaskState<Nothing>
}

sealed interface EmailDispatchState {
  data object Idle : EmailDispatchState
  data object Sending : EmailDispatchState
  data object Sent : EmailDispatchState
  data class Error(val message: String) : EmailDispatchState
}

class MunjizViewModel(
  private val repository: MunjizRepository,
  private val aiService: MunjizAiService,
  private val ttsPlayer: GeminiTtsPlayer,
  private val currentUserId: String,
) : ViewModel() {

  val tasksState: StateFlow<DataUiState<List<TaskItem>>> =
    repository
      .observeTasks(currentUserId)
      .map<List<TaskItem>, DataUiState<List<TaskItem>>> { DataUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing tasks", rootError)
        emit(DataUiState.Error(rootError.localizedMessage ?: "تعذر تحميل المهام."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DataUiState.Loading,
      )

  val logsState: StateFlow<DataUiState<List<ActivityLog>>> =
    repository
      .observeActivityLogs(currentUserId)
      .map<List<ActivityLog>, DataUiState<List<ActivityLog>>> { DataUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing activity logs", rootError)
        emit(DataUiState.Error(rootError.localizedMessage ?: "تعذر تحميل سجل الإنجاز."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DataUiState.Loading,
      )

  val messagesState: StateFlow<DataUiState<List<AssistantMessage>>> =
    repository
      .observeAssistantMessages(currentUserId)
      .map<List<AssistantMessage>, DataUiState<List<AssistantMessage>>> { DataUiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing messages", rootError)
        emit(DataUiState.Error(rootError.localizedMessage ?: "تعذر تحميل المحادثة."))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DataUiState.Loading,
      )

  val ttsState: StateFlow<TtsUiState> = ttsPlayer.state

  private val _selectedEnergy = MutableStateFlow(EnergyLevel.MEDIUM)
  val selectedEnergy: StateFlow<EnergyLevel> = _selectedEnergy.asStateFlow()

  private val _selectedMinutes = MutableStateFlow(30)
  val selectedMinutes: StateFlow<Int> = _selectedMinutes.asStateFlow()

  private val _recommendationState =
    MutableStateFlow<AiTaskState<TaskRecommendation>>(AiTaskState.Idle)
  val recommendationState: StateFlow<AiTaskState<TaskRecommendation>> =
    _recommendationState.asStateFlow()

  private val _brainDumpState = MutableStateFlow<AiTaskState<Int>>(AiTaskState.Idle)
  val brainDumpState: StateFlow<AiTaskState<Int>> = _brainDumpState.asStateFlow()

  private val _agentExecutionState =
    MutableStateFlow<AiTaskState<AgentExecutionResult>>(AiTaskState.Idle)
  val agentExecutionState: StateFlow<AiTaskState<AgentExecutionResult>> =
    _agentExecutionState.asStateFlow()

  private val _smartRescueState = MutableStateFlow<AiTaskState<SmartRescuePlan>>(AiTaskState.Idle)
  val smartRescueState: StateFlow<AiTaskState<SmartRescuePlan>> = _smartRescueState.asStateFlow()

  private val _streamingAssistantText = MutableStateFlow<String?>(null)
  val streamingAssistantText: StateFlow<String?> = _streamingAssistantText.asStateFlow()

  private val _chatError = MutableStateFlow<String?>(null)
  val chatError: StateFlow<String?> = _chatError.asStateFlow()

  private val _actionFeedback = MutableStateFlow<String?>(null)
  val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

  private val _autoOpenTaskId = MutableStateFlow<String?>(null)
  val autoOpenTaskId: StateFlow<String?> = _autoOpenTaskId.asStateFlow()

  private val _emailDispatchState = MutableStateFlow<EmailDispatchState>(EmailDispatchState.Idle)
  val emailDispatchState: StateFlow<EmailDispatchState> = _emailDispatchState.asStateFlow()

  private val _contactMatches = MutableStateFlow<List<ContactMatch>>(emptyList())
  val contactMatches: StateFlow<List<ContactMatch>> = _contactMatches.asStateFlow()

  private val _upcomingCalendarEvents = MutableStateFlow<List<CalendarEventSummary>>(emptyList())
  val upcomingCalendarEvents: StateFlow<List<CalendarEventSummary>> =
    _upcomingCalendarEvents.asStateFlow()

  fun setEnergy(level: EnergyLevel) {
    _selectedEnergy.value = level
  }

  fun setMinutes(minutes: Int) {
    _selectedMinutes.value = minutes
  }

  fun clearFeedback() {
    _actionFeedback.value = null
  }

  fun showFeedback(msg: String) {
    _actionFeedback.value = msg
  }

  fun clearAutoOpenTask() {
    _autoOpenTaskId.value = null
  }

  fun resetBrainDumpState() {
    _brainDumpState.value = AiTaskState.Idle
  }

  fun resetSmartRescueState() {
    _smartRescueState.value = AiTaskState.Idle
  }

  fun resetAgentExecutionState() {
    _agentExecutionState.value = AiTaskState.Idle
    _emailDispatchState.value = EmailDispatchState.Idle
  }

  fun refreshContacts(context: Context, query: String = "") {
    viewModelScope.launch {
      _contactMatches.value = GmailAndActionExecutor.loadQuickContacts(context, query)
    }
  }

  fun refreshCalendarEvents(activity: Activity?, existingGoogleToken: String? = null) {
    viewModelScope.launch {
      val appContext = activity ?: return@launch
      val deviceEvents = GmailAndActionExecutor.readUpcomingDeviceEvents(appContext)
      val googleEvents =
        when (
          val res =
            GmailAndActionExecutor.fetchUpcomingGoogleEvents(activity, existingGoogleToken)
        ) {
          is GoogleWorkspaceOutcome.Success -> res.data
          else -> emptyList()
        }
      _upcomingCalendarEvents.value = (googleEvents + deviceEvents).take(12)
    }
  }

  fun recommendTaskNow() {
    val currentTasks = (tasksState.value as? DataUiState.Success)?.data.orEmpty()
    if (currentTasks.none { it.statusEnum() != TaskStatus.COMPLETED }) {
      _recommendationState.value =
        AiTaskState.Error("أضف مهمة واحدة على الأقل أو فرّغ أفكارك أولاً.")
      return
    }
    viewModelScope.launch {
      _recommendationState.value = AiTaskState.Loading
      try {
        val result =
          aiService.recommendTask(
            tasks = currentTasks,
            energy = _selectedEnergy.value,
            availableMinutes = _selectedMinutes.value,
          )
        _recommendationState.value = AiTaskState.Success(result)
        val matched = currentTasks.firstOrNull { it.id == result.taskId }
        if (matched != null) {
          repository.addActivityLog(
            userId = currentUserId,
            actor = LogActor.AGENT,
            actionType = LogActionType.ASSISTANT_ADVICE,
            title = "ترشيح مهمة: ${matched.title}",
            summary = result.reason,
          )
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Recommendation timed out", e)
        _recommendationState.value = AiTaskState.Error("انتهت مهلة الطلب. حاول مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Recommendation failed", e)
        _recommendationState.value =
          AiTaskState.Error(e.localizedMessage ?: "تعذر ترشيح مهمة الآن.")
      }
    }
  }

  fun processBrainDump(rawText: String, onSuccessClose: () -> Unit) {
    val clean = rawText.trim()
    if (clean.isEmpty()) {
      _brainDumpState.value = AiTaskState.Error("اكتب أفكارك ومهامك أولاً.")
      return
    }
    val existingCount = (tasksState.value as? DataUiState.Success)?.data?.size ?: 0
    viewModelScope.launch {
      _brainDumpState.value = AiTaskState.Loading
      try {
        val parsedTasks = aiService.parseBrainDump(clean, existingCount)
        if (parsedTasks.isEmpty()) {
          _brainDumpState.value = AiTaskState.Error("لم يتم استخراج مهام واضحة. جرّب صياغة أخرى.")
          return@launch
        }
        repository
          .addTasksBatch(currentUserId, parsedTasks)
          .onSuccess { count ->
            repository.addActivityLog(
              userId = currentUserId,
              actor = LogActor.AGENT,
              actionType = LogActionType.BRAIN_DUMP_PARSED,
              title = "تم فرز $count مهام من الفوضى",
              summary = "صنّف الوكيل أفكارك واقترح خطوة البداية لكل مهمة.",
            )
            _brainDumpState.value = AiTaskState.Success(count)
            _actionFeedback.value = "تم تحويل الفوضى إلى $count مهام مرتبة"
            onSuccessClose()
          }
          .onFailure { err ->
            _brainDumpState.value =
              AiTaskState.Error(err.localizedMessage ?: "تعذر حفظ المهام المستخرجة.")
          }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Brain dump timed out", e)
        _brainDumpState.value = AiTaskState.Error("انتهت مهلة التحليل. حاول مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Brain dump failed", e)
        _brainDumpState.value =
          AiTaskState.Error(e.localizedMessage ?: "تعذر تحليل النص بالذكاء الاصطناعي.")
      }
    }
  }

  fun addManualTask(
    title: String,
    details: String,
    category: TaskCategory,
    energy: EnergyLevel,
    minutes: Int,
  ) {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) {
      _actionFeedback.value = "يرجى كتابة عنوان المهمة."
      return
    }
    val existingCount = (tasksState.value as? DataUiState.Success)?.data?.size ?: 0
    viewModelScope.launch {
      val task =
        TaskItem(
          title = cleanTitle.take(200),
          details = details.trim().take(1000),
          category = category.name,
          energyRequired = energy.name,
          estimatedMinutes = minutes.toLong().coerceIn(5L, 480L),
          firstStep = "افتح المهمة واضغط نفّذ معي لتجهيز خطوة البداية",
          status = TaskStatus.PENDING.name,
          scheduleOrder = existingCount.toLong(),
        )
      repository
        .addTask(currentUserId, task)
        .onSuccess { _actionFeedback.value = "تمت إضافة المهمة بنجاح" }
        .onFailure { _actionFeedback.value = it.localizedMessage ?: "تعذر إضافة المهمة" }
    }
  }

  fun executeTaskWithAgent(task: TaskItem) {
    viewModelScope.launch {
      _agentExecutionState.value = AiTaskState.Loading
      try {
        val result = aiService.executeTaskWithAgent(task)
        repository
          .saveAgentWorkspace(
            userId = currentUserId,
            taskId = task.id,
            steps = result.steps,
            draftType = result.draftType,
            draftContent = result.draftContent,
            actionChannel = result.actionChannel,
            recipient = result.recipient,
            subject = result.subject,
            deviceActionType = result.deviceActionType,
            deviceActionParam = result.deviceActionParam,
            status = TaskStatus.IN_PROGRESS,
          )
          .onSuccess {
            repository.addActivityLog(
              userId = currentUserId,
              actor = LogActor.AGENT,
              actionType = LogActionType.AGENT_EXECUTED,
              title = "نفّذ الوكيل: ${task.title}",
              summary = "تم إنشاء ${result.draftType} و ${result.steps.size} خطوات عمل.",
            )
            _agentExecutionState.value = AiTaskState.Success(result)
          }
          .onFailure { err ->
            _agentExecutionState.value =
              AiTaskState.Error(err.localizedMessage ?: "تعذر حفظ مخرجات الوكيل.")
          }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Agent execution timed out", e)
        _agentExecutionState.value = AiTaskState.Error("انتهت مهلة التنفيذ. حاول مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Agent execution failed", e)
        _agentExecutionState.value =
          AiTaskState.Error(e.localizedMessage ?: "تعذر تنفيذ المهمة عبر الوكيل.")
      }
    }
  }

  fun saveEditedWorkspace(
    task: TaskItem,
    editedDraft: String,
    channel: ActionChannel,
    recipient: String,
    subject: String,
    deviceActionType: DeviceActionType,
    deviceActionParam: String,
  ) {
    viewModelScope.launch {
      repository
        .saveAgentWorkspace(
          userId = currentUserId,
          taskId = task.id,
          steps = task.agentSteps,
          draftType = task.agentDraftType.ifBlank { "مخرج تنفيذي" },
          draftContent = editedDraft,
          actionChannel = channel,
          recipient = recipient,
          subject = subject,
          deviceActionType = deviceActionType,
          deviceActionParam = deviceActionParam,
          status = task.statusEnum(),
        )
        .onSuccess { _actionFeedback.value = "تم حفظ التعديلات" }
        .onFailure { _actionFeedback.value = it.localizedMessage ?: "تعذر حفظ التعديلات" }
    }
  }

  fun sendEmailViaGmail(
    activity: Activity,
    task: TaskItem,
    recipient: String,
    subject: String,
    body: String,
    existingAccessToken: String? = null,
    onNeedsConsent: (PendingIntent) -> Unit,
    onSentClose: () -> Unit,
  ) {
    viewModelScope.launch {
      _emailDispatchState.value = EmailDispatchState.Sending
      when (
        val outcome =
          GmailAndActionExecutor.authorizeAndSendEmail(
            activity = activity,
            toEmail = recipient,
            subject = subject,
            body = body,
            existingAccessToken = existingAccessToken,
          )
      ) {
        is GmailSendOutcome.NeedsConsent -> {
          _emailDispatchState.value = EmailDispatchState.Idle
          onNeedsConsent(outcome.pendingIntent)
        }
        is GmailSendOutcome.Sent -> {
          repository.saveAgentWorkspace(
            userId = currentUserId,
            taskId = task.id,
            steps = task.agentSteps,
            draftType = "إيميل مُرسَل عبر Gmail",
            draftContent = body,
            actionChannel = ActionChannel.EMAIL,
            recipient = recipient,
            subject = subject,
            deviceActionType = task.deviceActionEnum(),
            deviceActionParam = task.deviceActionParam,
            status = TaskStatus.COMPLETED,
          )
          repository.updateTaskStatus(currentUserId, task.id, TaskStatus.COMPLETED)
          repository.addActivityLog(
            userId = currentUserId,
            actor = LogActor.AGENT,
            actionType = LogActionType.AGENT_EXECUTED,
            title = "أرسل الوكيل إيميلاً إلى $recipient",
            summary = "الموضوع: $subject",
          )
          _emailDispatchState.value = EmailDispatchState.Sent
          _actionFeedback.value = "تم إرسال الإيميل عبر Gmail بنجاح"
          onSentClose()
        }
        is GmailSendOutcome.Error -> {
          _emailDispatchState.value = EmailDispatchState.Error(outcome.message)
        }
      }
    }
  }

  fun createGoogleCalendarEvent(
    activity: Activity,
    task: TaskItem,
    title: String,
    description: String,
    existingAccessToken: String? = null,
    onNeedsConsent: (PendingIntent) -> Unit,
    onDoneClose: () -> Unit,
  ) {
    viewModelScope.launch {
      _emailDispatchState.value = EmailDispatchState.Sending
      when (
        val outcome =
          GmailAndActionExecutor.authorizeAndCreateGoogleCalendarEvent(
            activity = activity,
            title = title,
            description = description,
            durationMinutes = task.estimatedMinutes,
            existingAccessToken = existingAccessToken,
          )
      ) {
        is GoogleWorkspaceOutcome.NeedsConsent -> {
          _emailDispatchState.value = EmailDispatchState.Idle
          onNeedsConsent(outcome.pendingIntent)
        }
        is GoogleWorkspaceOutcome.Success -> {
          repository.saveAgentWorkspace(
            userId = currentUserId,
            taskId = task.id,
            steps = task.agentSteps,
            draftType = "موعد مُضاف لتقويم Google",
            draftContent = description,
            actionChannel = ActionChannel.CALENDAR,
            recipient = task.recipient,
            subject = title,
            status = TaskStatus.COMPLETED,
          )
          repository.updateTaskStatus(currentUserId, task.id, TaskStatus.COMPLETED)
          repository.addActivityLog(
            userId = currentUserId,
            actor = LogActor.AGENT,
            actionType = LogActionType.AGENT_EXECUTED,
            title = "أضاف الوكيل موعداً لتقويم Google",
            summary = title,
          )
          _emailDispatchState.value = EmailDispatchState.Sent
          _actionFeedback.value = outcome.data
          onDoneClose()
        }
        is GoogleWorkspaceOutcome.Error -> {
          _emailDispatchState.value = EmailDispatchState.Error(outcome.message)
        }
      }
    }
  }

  fun executeDeviceTaskAction(
    context: Context,
    task: TaskItem,
    actionType: DeviceActionType,
    param: String,
    draftBody: String,
    onDoneClose: () -> Unit,
  ) {
    viewModelScope.launch {
      val outcome =
        DeviceControlManager.executeDeviceAction(
          context = context,
          actionType = actionType,
          param = param,
          fallbackTitle = task.title,
        )
      _actionFeedback.value = outcome.messageAr
      if (outcome.success) {
        repository.saveAgentWorkspace(
          userId = currentUserId,
          taskId = task.id,
          steps = task.agentSteps,
          draftType = actionType.labelAr,
          draftContent = draftBody,
          actionChannel = ActionChannel.DEVICE_CONTROL,
          recipient = task.recipient,
          subject = task.subject,
          deviceActionType = actionType,
          deviceActionParam = param,
          status = TaskStatus.COMPLETED,
        )
        repository.updateTaskStatus(currentUserId, task.id, TaskStatus.COMPLETED)
        repository.addActivityLog(
          userId = currentUserId,
          actor = LogActor.AGENT,
          actionType = LogActionType.AGENT_EXECUTED,
          title = "تحكم بالجهاز: ${actionType.labelAr}",
          summary = outcome.messageAr,
        )
        onDoneClose()
      }
    }
  }

  fun logQuickDeviceControl(title: String, summary: String) {
    viewModelScope.launch {
      repository.addActivityLog(
        userId = currentUserId,
        actor = LogActor.AGENT,
        actionType = LogActionType.AGENT_EXECUTED,
        title = title,
        summary = summary,
      )
    }
  }

  fun markExternalActionCompleted(
    task: TaskItem,
    channel: ActionChannel,
    recipient: String,
    subject: String,
    body: String,
    summaryText: String,
  ) {
    viewModelScope.launch {
      repository.saveAgentWorkspace(
        userId = currentUserId,
        taskId = task.id,
        steps = task.agentSteps,
        draftType = task.agentDraftType.ifBlank { channel.labelAr },
        draftContent = body,
        actionChannel = channel,
        recipient = recipient,
        subject = subject,
        deviceActionType = task.deviceActionEnum(),
        deviceActionParam = task.deviceActionParam,
        status = TaskStatus.COMPLETED,
      )
      repository.updateTaskStatus(currentUserId, task.id, TaskStatus.COMPLETED)
      repository.addActivityLog(
        userId = currentUserId,
        actor = LogActor.AGENT,
        actionType = LogActionType.AGENT_EXECUTED,
        title = "نفّذ الوكيل: ${task.title}",
        summary = summaryText,
      )
      _actionFeedback.value = "تم تنفيذ الإجراء وتوثيقه في سجل الإنجاز"
    }
  }

  fun toggleTaskCompleted(task: TaskItem) {
    val isCurrentlyCompleted = task.statusEnum() == TaskStatus.COMPLETED
    val targetStatus = if (isCurrentlyCompleted) TaskStatus.PENDING else TaskStatus.COMPLETED
    viewModelScope.launch {
      repository
        .updateTaskStatus(currentUserId, task.id, targetStatus)
        .onSuccess {
          if (targetStatus == TaskStatus.COMPLETED) {
            repository.addActivityLog(
              userId = currentUserId,
              actor = LogActor.USER,
              actionType = LogActionType.TASK_COMPLETED,
              title = "أنجزت: ${task.title}",
              summary = "تم إتمام المهمة (${task.estimatedMinutes} دقيقة).",
            )
            _actionFeedback.value = "أحسنت! تم تسجيل إنجاز المهمة"
          }
        }
        .onFailure { _actionFeedback.value = it.localizedMessage ?: "تعذر تحديث حالة المهمة" }
    }
  }

  fun deleteTask(task: TaskItem) {
    viewModelScope.launch {
      repository
        .deleteTask(currentUserId, task.id)
        .onSuccess { _actionFeedback.value = "تم حذف المهمة" }
        .onFailure { _actionFeedback.value = it.localizedMessage ?: "تعذر حذف المهمة" }
    }
  }

  fun generateSmartRescuePlan() {
    val currentTasks = (tasksState.value as? DataUiState.Success)?.data.orEmpty()
    if (currentTasks.none { it.statusEnum() != TaskStatus.COMPLETED }) {
      _smartRescueState.value = AiTaskState.Error("لا توجد مهام متراكمة لإعادة جدولتها.")
      return
    }
    viewModelScope.launch {
      _smartRescueState.value = AiTaskState.Loading
      try {
        val plan =
          aiService.rescueDay(
            tasks = currentTasks,
            availableMinutes = _selectedMinutes.value,
            energy = _selectedEnergy.value,
          )
        _smartRescueState.value = AiTaskState.Success(plan)
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Smart rescue timed out", e)
        _smartRescueState.value = AiTaskState.Error("انتهت مهلة الخطة. حاول مجدداً.")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Smart rescue failed", e)
        _smartRescueState.value =
          AiTaskState.Error(e.localizedMessage ?: "تعذر إنشاء خطة إنقاذ اليوم.")
      }
    }
  }

  fun applySmartRescuePlan(plan: SmartRescuePlan, onApplied: () -> Unit) {
    viewModelScope.launch {
      repository
        .applySmartReschedule(
          userId = currentUserId,
          orderedTaskIds = plan.orderedTaskIds,
          deferredTaskIds = plan.deferredTaskIds,
        )
        .onSuccess {
          repository.addActivityLog(
            userId = currentUserId,
            actor = LogActor.AGENT,
            actionType = LogActionType.SMART_RESCHEDULED,
            title = "أنقذ الوكيل جدول اليوم",
            summary =
              "أعاد ترتيب ${plan.orderedTaskIds.size} مهام واقترح تأجيل ${plan.deferredTaskIds.size} مهام.",
          )
          _actionFeedback.value = "تم تطبيق الجدول الواقعي الجديد"
          onApplied()
        }
        .onFailure { _actionFeedback.value = it.localizedMessage ?: "تعذر تطبيق الجدول الجديد" }
    }
  }

  fun sendAssistantMessage(rawQuestion: String) {
    val question = rawQuestion.trim()
    if (question.isEmpty() || _streamingAssistantText.value != null) return

    val currentTasks = (tasksState.value as? DataUiState.Success)?.data.orEmpty()
    val history =
      (messagesState.value as? DataUiState.Success)
        ?.data
        ?.map { it.role to it.text }
        .orEmpty()

    _chatError.value = null
    viewModelScope.launch {
      repository.addAssistantMessage(currentUserId, "USER", question)
      _streamingAssistantText.value = ""
      try {
        when (val route = aiService.routeAssistantIntent(question, currentTasks.size)) {
          is AssistantIntentRoute.TaskModeAction -> {
            repository
              .addTask(currentUserId, route.task)
              .onSuccess { newTaskId ->
                repository.addAssistantMessage(
                  currentUserId,
                  "ASSISTANT",
                  route.assistantBridgeText,
                )
                repository.addActivityLog(
                  userId = currentUserId,
                  actor = LogActor.AGENT,
                  actionType = LogActionType.AGENT_EXECUTED,
                  title = "تحويل تلقائي لوضع مهمة: ${route.task.title}",
                  summary = "جهّز الوكيل ${route.task.agentDraftType} للتنفيذ الفوري.",
                )
                _actionFeedback.value = "تم التحويل تلقائياً إلى وضع «مهمة»"
                _autoOpenTaskId.value = newTaskId
              }
              .onFailure { err ->
                _chatError.value = err.localizedMessage ?: "تعذر إنشاء المهمة."
              }
          }
          is AssistantIntentRoute.Chat -> {
            val accumulated = StringBuilder()
            aiService
              .streamAssistantReply(
                userQuestion = question,
                tasks = currentTasks,
                energy = _selectedEnergy.value,
                availableMinutes = _selectedMinutes.value,
                recentHistory = history,
              )
              .collect { chunk ->
                accumulated.append(chunk)
                _streamingAssistantText.value = accumulated.toString()
              }
            val finalReply = accumulated.toString().trim()
            if (finalReply.isNotEmpty()) {
              repository.addAssistantMessage(currentUserId, "ASSISTANT", finalReply)
            } else {
              _chatError.value = "لم يصل رد من المساعد."
            }
          }
        }
      } catch (e: TimeoutCancellationException) {
        Log.e(TAG, "Assistant chat timed out", e)
        _chatError.value = "انتهت مهلة المحادثة. حاول مرة أخرى."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Assistant chat failed", e)
        _chatError.value = e.localizedMessage ?: "حدث خطأ أثناء الاتصال بالمساعد."
      } finally {
        _streamingAssistantText.value = null
      }
    }
  }

  fun clearAssistantChat() {
    val ids = (messagesState.value as? DataUiState.Success)?.data?.map { it.id }.orEmpty()
    if (ids.isEmpty()) return
    viewModelScope.launch { repository.clearAssistantMessages(currentUserId, ids) }
  }

  fun toggleSpeakText(key: String, text: String) {
    viewModelScope.launch { ttsPlayer.speak(key, text) }
  }

  fun stopSpeaking() {
    ttsPlayer.stop()
  }

  override fun onCleared() {
    super.onCleared()
    ttsPlayer.stop()
  }

  private companion object {
    const val TAG = "MunjizViewModel"
  }
}
