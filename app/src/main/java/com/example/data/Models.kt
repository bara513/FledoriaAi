package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskCategory(val labelAr: String) {
  URGENT("عاجل"),
  DELEGATABLE("تنفيذ آلي"),
  DEFERRED("مؤجل"),
  NORMAL("عادي");

  companion object {
    fun safeValueOf(raw: String?): TaskCategory =
      enumValues<TaskCategory>().firstOrNull { it.name == raw } ?: NORMAL
  }
}

enum class EnergyLevel(val labelAr: String, val shortAr: String) {
  HIGH("طاقة عالية", "عالية"),
  MEDIUM("طاقة متوسطة", "متوسطة"),
  LOW("طاقة منخفضة", "منخفضة");

  companion object {
    fun safeValueOf(raw: String?): EnergyLevel =
      enumValues<EnergyLevel>().firstOrNull { it.name == raw } ?: MEDIUM
  }
}

enum class TaskStatus(val labelAr: String) {
  PENDING("قيد الانتظار"),
  IN_PROGRESS("قيد التنفيذ"),
  COMPLETED("مكتملة"),
  DEFERRED("مؤجلة");

  companion object {
    fun safeValueOf(raw: String?): TaskStatus =
      enumValues<TaskStatus>().firstOrNull { it.name == raw } ?: PENDING
  }
}

enum class ActionChannel(val labelAr: String) {
  GENERAL("خطة عمل"),
  EMAIL("إيميل عبر Gmail"),
  MESSAGE("رسالة فورية / SMS"),
  CALENDAR("التقويم"),
  DEVICE_CONTROL("تحكم بالجهاز");

  companion object {
    fun safeValueOf(raw: String?): ActionChannel =
      enumValues<ActionChannel>().firstOrNull { it.name == raw } ?: GENERAL
  }
}

enum class DeviceActionType(val labelAr: String) {
  NONE("تحديد تلقائي"),
  TORCH_ON("تشغيل الكشاف"),
  TORCH_OFF("إطفاء الكشاف"),
  DND_ON("تفعيل عدم الإزعاج"),
  DND_OFF("إيقاف عدم الإزعاج"),
  SET_MEDIA_VOLUME("ضبط صوت الوسائط"),
  SET_RING_VOLUME("ضبط صوت الرنين"),
  SET_ALARM("ضبط منبه"),
  SET_TIMER("بدء مؤقت تركيز"),
  OPEN_WIFI_PANEL("لوحة تحكم الواي فاي"),
  OPEN_INTERNET_PANEL("لوحة الإنترنت والبيانات"),
  OPEN_VOLUME_PANEL("لوحة الصوت"),
  OPEN_BLUETOOTH_SETTINGS("إعدادات البلوتوث"),
  OPEN_DISPLAY_SETTINGS("إعدادات الشاشة والسطوع"),
  OPEN_BATTERY_SETTINGS("إعدادات البطارية والطاقة"),
  OPEN_LOCATION_SETTINGS("إعدادات الموقع GPS"),
  OPEN_PLAY_PROTECT("فحص جوجل ديفندر (Play Protect)"),
  DIAL_NUMBER("فتح لوحة الاتصال"),
  OPEN_MAPS("بحث/توجيه في الخرائط"),
  WEB_SEARCH("بحث سريع على الويب");

  companion object {
    fun safeValueOf(raw: String?): DeviceActionType =
      enumValues<DeviceActionType>().firstOrNull { it.name == raw } ?: NONE
  }
}

enum class LogActor(val labelAr: String) {
  USER("أنت"),
  AGENT("الوكيل التنفيذي");

  companion object {
    fun safeValueOf(raw: String?): LogActor =
      enumValues<LogActor>().firstOrNull { it.name == raw } ?: AGENT
  }
}

enum class LogActionType(val labelAr: String) {
  TASK_COMPLETED("إنجاز مهمة"),
  BRAIN_DUMP_PARSED("تفريغ الفوضى"),
  AGENT_EXECUTED("تنفيذ ذكي"),
  SMART_RESCHEDULED("إنقاذ اليوم"),
  ASSISTANT_ADVICE("توصية المساعد");

  companion object {
    fun safeValueOf(raw: String?): LogActionType =
      enumValues<LogActionType>().firstOrNull { it.name == raw } ?: AGENT_EXECUTED
  }
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val details: String = "",
  val category: String = TaskCategory.NORMAL.name,
  val energyRequired: String = EnergyLevel.MEDIUM.name,
  val estimatedMinutes: Long = 15L,
  val firstStep: String = "",
  val status: String = TaskStatus.PENDING.name,
  val agentSteps: List<String> = emptyList(),
  val agentDraft: String = "",
  val agentDraftType: String = "",
  val actionChannel: String = ActionChannel.GENERAL.name,
  val recipient: String = "",
  val subject: String = "",
  val deviceActionType: String = DeviceActionType.NONE.name,
  val deviceActionParam: String = "",
  val scheduleOrder: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
  @ServerTimestamp val completedAt: Timestamp? = null,
) {
  fun categoryEnum(): TaskCategory = TaskCategory.safeValueOf(category)
  fun energyEnum(): EnergyLevel = EnergyLevel.safeValueOf(energyRequired)
  fun statusEnum(): TaskStatus = TaskStatus.safeValueOf(status)
  fun channelEnum(): ActionChannel = ActionChannel.safeValueOf(actionChannel)
  fun deviceActionEnum(): DeviceActionType = DeviceActionType.safeValueOf(deviceActionType)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
  @DocumentId val id: String = "",
  val userId: String = "",
  val actor: String = LogActor.AGENT.name,
  val actionType: String = LogActionType.AGENT_EXECUTED.name,
  val title: String = "",
  val summary: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
) {
  fun actorEnum(): LogActor = LogActor.safeValueOf(actor)
  fun actionEnum(): LogActionType = LogActionType.safeValueOf(actionType)
}

@Keep
@IgnoreExtraProperties
data class AssistantMessage(
  @DocumentId val id: String = "",
  val userId: String = "",
  val role: String = "ASSISTANT",
  val text: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)

data class TaskRecommendation(
  val taskId: String,
  val reason: String,
  val starterTip: String,
)

data class AgentExecutionResult(
  val steps: List<String>,
  val draftType: String,
  val draftContent: String,
  val actionChannel: ActionChannel = ActionChannel.GENERAL,
  val recipient: String = "",
  val subject: String = "",
  val deviceActionType: DeviceActionType = DeviceActionType.NONE,
  val deviceActionParam: String = "",
)

sealed interface AssistantIntentRoute {
  data object Chat : AssistantIntentRoute
  data class TaskModeAction(
    val task: TaskItem,
    val assistantBridgeText: String,
  ) : AssistantIntentRoute
}

data class SmartRescuePlan(
  val orderedTaskIds: List<String>,
  val deferredTaskIds: List<String>,
  val adviceSummary: String,
  val apologyMessage: String,
)
