package com.example.ai

import com.example.data.ActionChannel
import com.example.data.AgentExecutionResult
import com.example.data.AssistantIntentRoute
import com.example.data.DeviceActionType
import com.example.data.EnergyLevel
import com.example.data.SmartRescuePlan
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.data.TaskRecommendation
import com.example.data.TaskStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class MunjizAiService {

  private val systemPrompt =
    content {
      text(
        """
        أنت "منجز"، نظام يجمع بين المساعد الشخصي الهادئ والوكيل التنفيذي المبادِر باللغة العربية الفصحى المعاصرة السلسة.
        دورك:
        1) تحويل الفوضى الذهنية إلى مهام عملية محددة بوضوح مع خطوة بداية صغيرة فورية.
        2) عند طلب المستخدم تنفيذ إجراء فعلي (إرسال إيميل، كتابة وإرسال رسالة SMS/واتساب، حجز موعد في التقويم، أو التحكم بالجهاز مثل تشغيل الكشاف، تفعيل عدم الإزعاج، رفع/خفض الصوت، ضبط منبه أو مؤقت، فتح الواي فاي/البلوتوث، أو فحص الأمان عبر جوجل ديفندر Play Protect)، حوّل الطلب تلقائياً إلى "وضع مهمة" جهزاً بالكامل للتنفيذ المباشر.
        3) مراعاة طاقة المستخدم ووقته المتاح دون إثقال أو مثالية زائدة.
        اجعل إجاباتك عملية، دافئة، مختصرة، وخالية من الحشو.
        """.trimIndent()
      )
    }

  private val channelValues = listOf("GENERAL", "EMAIL", "MESSAGE", "CALENDAR", "DEVICE_CONTROL")
  private val deviceActionValues = DeviceActionType.entries.map { it.name }

  private val assistantRouteSchema =
    Schema.obj(
      properties =
        mapOf(
          "intentType" to
            Schema.enumeration(
              values = listOf("CHAT", "TASK_ACTION"),
              description =
                "TASK_ACTION إذا طلب المستخدم تنفيذ مهمة أو إرسال إيميل/رسالة أو إضافة موعد أو التحكم في الجهاز/الإعدادات/المنبه/الأمان؛ CHAT إذا كان يسأل أو يستشير فقط",
            ),
          "taskTitle" to Schema.string(description = "عنوان المهمة في حال TASK_ACTION"),
          "actionChannel" to
            Schema.enumeration(
              values = channelValues,
              description =
                "EMAIL للإيميل، MESSAGE لرسالة SMS/واتساب، CALENDAR لموعد التقويم، DEVICE_CONTROL للتحكم بالجهاز أو الكشاف أو الصوت أو المنبه أو جوجل ديفندر، GENERAL لباقي المهام",
            ),
          "deviceActionType" to
            Schema.enumeration(
              values = deviceActionValues,
              description = "نوع إجراء التحكم بالجهاز إذا كانت القناة DEVICE_CONTROL، وإلا NONE",
            ),
          "deviceActionParam" to
            Schema.string(
              description =
                "قيمة الإجراء إن وجدت: مثل 07:30 للمنبه، 25 لدقائق المؤقت، 80 لنسبة الصوت، رقم هاتف للاتصال، أو نص البحث"
            ),
          "recipient" to
            Schema.string(description = "البريد الإلكتروني أو اسم/رقم المستلم إن وُجد في الطلب، وإلا فارغ"),
          "subject" to Schema.string(description = "موضوع الإيميل أو عنوان الموعد إن وُجد"),
          "draftType" to Schema.string(description = "وصف المخرج مثل: مسودة إيميل أو أمر تحكم بالجهاز"),
          "draftContent" to
            Schema.string(description = "النص الكامل الجاهز للإرسال أو ملخص أمر الجهاز"),
          "steps" to
            Schema.array(
              items = Schema.string(),
              description = "2 إلى 4 خطوات تنفيذية مختصرة",
            ),
          "category" to
            Schema.enumeration(
              values = listOf("URGENT", "DELEGATABLE", "DEFERRED", "NORMAL"),
              description = "تصنيف المهمة",
            ),
          "estimatedMinutes" to Schema.integer(description = "المدة التقديرية بالدقائق"),
          "bridgeReply" to
            Schema.string(description = "رسالة تأكيد قصيرة بالعربية تخبر المستخدم بالتحويل لوضع مهمة"),
        ),
      optionalProperties =
        listOf("deviceActionType", "deviceActionParam", "recipient", "subject", "draftType", "draftContent", "steps"),
    )

  private val brainDumpSchema =
    Schema.obj(
      properties =
        mapOf(
          "tasks" to
            Schema.array(
              items =
                Schema.obj(
                  properties =
                    mapOf(
                      "title" to Schema.string(description = "عنوان المهمة المختصر والواضح بالعربية"),
                      "details" to Schema.string(description = "تفاصيل إضافية مختصرة"),
                      "category" to
                        Schema.enumeration(
                          values = listOf("URGENT", "DELEGATABLE", "DEFERRED", "NORMAL"),
                          description =
                            "URGENT للعاجل اليوم، DELEGATABLE للقابل للتفويض أو التنفيذ الآلي/المساعدة، DEFERRED للمؤجل، NORMAL للعادي",
                        ),
                      "actionChannel" to
                        Schema.enumeration(
                          values = channelValues,
                          description = "قناة التنفيذ الأنسب للمهمة",
                        ),
                      "deviceActionType" to
                        Schema.enumeration(
                          values = deviceActionValues,
                          description = "نوع إجراء الجهاز إن كان DEVICE_CONTROL",
                        ),
                      "deviceActionParam" to Schema.string(description = "معامل إجراء الجهاز إن وجد"),
                      "recipient" to Schema.string(description = "بريد أو اسم المستلم إن وُجد"),
                      "subject" to Schema.string(description = "موضوع الإيميل أو الموعد إن وُجد"),
                      "energyRequired" to
                        Schema.enumeration(
                          values = listOf("HIGH", "MEDIUM", "LOW"),
                          description = "مستوى الطاقة المطلوب",
                        ),
                      "estimatedMinutes" to
                        Schema.integer(description = "المدة التقديرية بالدقائق بين 5 و 180"),
                      "firstStep" to
                        Schema.string(description = "أول خطوة مجهرية عملية للبدء خلال دقيقتين"),
                    ),
                  optionalProperties = listOf("deviceActionType", "deviceActionParam", "recipient", "subject"),
                ),
              description = "قائمة المهام المستخرجة والمصنفة",
            )
        )
    )

  private val recommendationSchema =
    Schema.obj(
      properties =
        mapOf(
          "taskId" to Schema.string(description = "معرف المهمة الأنسب من القائمة المرسلة"),
          "reason" to Schema.string(description = "سبب اختيار هذه المهمة بناءً على الطاقة والوقت"),
          "starterTip" to Schema.string(description = "نصيحة سريعة للبدء الفوري الآن"),
        )
    )

  private val agentWorkspaceSchema =
    Schema.obj(
      properties =
        mapOf(
          "steps" to
            Schema.array(
              items = Schema.string(),
              description = "3 إلى 5 خطوات تنفيذية واضحة ومرتبة",
            ),
          "actionChannel" to
            Schema.enumeration(
              values = channelValues,
              description =
                "EMAIL للإيميل، MESSAGE للرسائل، CALENDAR للتقويم، DEVICE_CONTROL للتحكم بالجهاز، GENERAL لخطة عامة",
            ),
          "deviceActionType" to
            Schema.enumeration(
              values = deviceActionValues,
              description = "إجراء الجهاز المطلوب إذا كانت القناة DEVICE_CONTROL، وإلا NONE",
            ),
          "deviceActionParam" to Schema.string(description = "قيمة إجراء الجهاز مثل وقت المنبه أو نسبة الصوت"),
          "recipient" to Schema.string(description = "البريد الإلكتروني أو المستلم إن وُجد"),
          "subject" to Schema.string(description = "موضوع الإيميل أو عنوان الموعد"),
          "draftType" to
            Schema.string(
              description = "نوع المخرج مثل: مسودة إيميل، رسالة فورية، موعد تقويم، تحكم بالجهاز، خطة عمل"
            ),
          "draftContent" to
            Schema.string(
              description =
                "المخرج الأولي الكامل الجاهز للإرسال أو النسخ والتعديل مباشرة لتوفير جهد المستخدم"
            ),
        ),
      optionalProperties = listOf("deviceActionType", "deviceActionParam", "recipient", "subject"),
    )

  private val rescuePlanSchema =
    Schema.obj(
      properties =
        mapOf(
          "orderedTaskIds" to
            Schema.array(
              items = Schema.string(),
              description = "معرفات المهام مرتبة بواقعية من الأهم للأقل أولوية",
            ),
          "deferredTaskIds" to
            Schema.array(
              items = Schema.string(),
              description = "معرفات المهام التي يُنصح بتأجيلها اليوم لتخفيف الضغط",
            ),
          "adviceSummary" to
            Schema.string(
              description = "ملخص واقعي وهادئ لكيفية إنقاذ اليوم وما يمكن دمجه أو تبسيطه"
            ),
          "apologyMessage" to
            Schema.string(
              description =
                "رسالة اعتذار أو طلب تمديد وقت مهذبة وجاهزة للإرسال عند الحاجة"
            ),
        )
    )

  private val assistantRouterModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = assistantRouteSchema
        },
      systemInstruction = systemPrompt,
    )
  }

  private val brainDumpModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = brainDumpSchema
        },
      systemInstruction = systemPrompt,
    )
  }

  private val recommendationModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = recommendationSchema
        },
      systemInstruction = systemPrompt,
    )
  }

  private val agentExecutionModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = agentWorkspaceSchema
        },
      systemInstruction = systemPrompt,
    )
  }

  private val rescueModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      generationConfig =
        generationConfig {
          responseMimeType = "application/json"
          responseSchema = rescuePlanSchema
        },
      systemInstruction = systemPrompt,
    )
  }

  private val assistantChatModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash",
      systemInstruction = systemPrompt,
    )
  }

  suspend fun routeAssistantIntent(
    userMessage: String,
    existingCount: Int,
  ): AssistantIntentRoute {
    val prompt =
      """
      حلّل رسالة المستخدم التالية وحدد هل هي استشارة/سؤال عام (CHAT) أم طلب تنفيذ مهمة أو تحكم بالجهاز يجب تحويله فوراً إلى "وضع مهمة" (TASK_ACTION):
      "$userMessage"

      أمثلة لـ TASK_ACTION:
      - أرسل إيميل لمديري... -> actionChannel = EMAIL، واكتب موضوعاً ونص إيميل احترافياً كاملاً في draftContent.
      - ابعت رسالة واتساب أو SMS أو نصية... -> actionChannel = MESSAGE، واكتب نص الرسالة جاهزاً في draftContent.
      - سجّل موعد / اجتماع / تذكير غداً... -> actionChannel = CALENDAR، وضع عنوان الموعد في subject وتفاصيله في draftContent.
      - شغّل الكشاف / فعّل عدم الإزعاج / اضبط منبه 07:30 / شغّل مؤقت 25 دقيقة / ارفع الصوت 80 / افتح الواي فاي أو البلوتوث / افحص الجهاز بجوجل ديفندر (Play Protect) / اتصل برقم / ابحث في الخرائط -> actionChannel = DEVICE_CONTROL وحدد deviceActionType و deviceActionParam المناسبين بدقة.
      - اكتب لي خطة / جهّز عرضاً / لخّص لي... -> actionChannel = GENERAL.
      أمثلة لـ CHAT:
      - رتب أولوياتي، كيف أتغلب على التشتت، ما هي مهامي الآن؟
      """.trimIndent()

    val response = withTimeout(45_000L) { assistantRouterModel.generateContent(prompt) }
    val json = JSONObject(response.text ?: return AssistantIntentRoute.Chat)
    val intentType = json.optString("intentType", "CHAT")
    if (intentType != "TASK_ACTION") {
      return AssistantIntentRoute.Chat
    }

    val title = json.optString("taskTitle").trim().ifBlank { userMessage.take(60) }
    val channel = ActionChannel.safeValueOf(json.optString("actionChannel"))
    val deviceAction = DeviceActionType.safeValueOf(json.optString("deviceActionType"))
    val deviceParam = json.optString("deviceActionParam").trim().take(200)
    val recipient = json.optString("recipient").trim().take(200)
    val subject = json.optString("subject").trim().ifBlank { title }.take(200)
    val draftType = json.optString("draftType", "مخرج تنفيذي جاهز").ifBlank { "مخرج تنفيذي" }
    val draftContent = json.optString("draftContent").trim()
    val stepsArr = json.optJSONArray("steps")
    val steps =
      if (stepsArr != null) {
        (0 until stepsArr.length()).mapNotNull { i ->
          stepsArr.optString(i).trim().takeIf { it.isNotEmpty() }
        }
      } else {
        emptyList()
      }

    val task =
      TaskItem(
        title = title.take(200),
        details = userMessage.trim().take(1000),
        category = TaskCategory.safeValueOf(json.optString("category")).name,
        energyRequired = EnergyLevel.MEDIUM.name,
        estimatedMinutes = json.optLong("estimatedMinutes", 15L).coerceIn(5L, 240L),
        firstStep = steps.firstOrNull().orEmpty().ifBlank { "راجع المخرج واضغط تنفيذ الآن" },
        status = TaskStatus.IN_PROGRESS.name,
        agentSteps = steps,
        agentDraft = draftContent,
        agentDraftType = draftType,
        actionChannel = channel.name,
        recipient = recipient,
        subject = subject,
        deviceActionType = deviceAction.name,
        deviceActionParam = deviceParam,
        scheduleOrder = existingCount.toLong(),
      )
    val bridge =
      json
        .optString("bridgeReply")
        .trim()
        .ifBlank { "تم تحويل طلبك إلى وضع «مهمة» وتجهيزه للتنفيذ الفوري." }
    return AssistantIntentRoute.TaskModeAction(task = task, assistantBridgeText = bridge)
  }

  suspend fun parseBrainDump(rawText: String, existingCount: Int): List<TaskItem> {
    val prompt =
      """
      حلّل أفكار ومهام المستخدم التالية المكتوبة بشكل عشوائي وحوّلها إلى مهام واضحة ومصنفة:
      "$rawText"

      صنّف كل مهمة إلى:
      - URGENT: عاجل ومهم إنجازه اليوم
      - DELEGATABLE: قابل للتنفيذ الآلي أو يمكن للوكيل كتابة مسودة/إرسال إيميل أو رسالة أو التحكم بالجهاز
      - DEFERRED: يمكن تأجيله دون ضرر
      - NORMAL: مهم غير عاجل
      وحدد actionChannel (EMAIL, MESSAGE, CALENDAR, DEVICE_CONTROL, GENERAL) و deviceActionType/deviceActionParam والمستلم والموضوع إن وجدا، وقدّر الطاقة والوقت واقترح خطوة بداية صغيرة.
      """.trimIndent()

    val response = withTimeout(60_000L) { brainDumpModel.generateContent(prompt) }
    val jsonStr = response.text ?: throw IllegalStateException("لم يرجع الذكاء الاصطناعي بيانات.")
    val root = JSONObject(jsonStr)
    val array = root.optJSONArray("tasks") ?: return emptyList()
    return (0 until array.length()).mapNotNull { i ->
      val obj = array.optJSONObject(i) ?: return@mapNotNull null
      val title = obj.optString("title").trim()
      if (title.isEmpty()) return@mapNotNull null
      TaskItem(
        title = title.take(200),
        details = obj.optString("details").trim().take(1000),
        category = TaskCategory.safeValueOf(obj.optString("category")).name,
        actionChannel = ActionChannel.safeValueOf(obj.optString("actionChannel")).name,
        deviceActionType = DeviceActionType.safeValueOf(obj.optString("deviceActionType")).name,
        deviceActionParam = obj.optString("deviceActionParam").trim().take(200),
        recipient = obj.optString("recipient").trim().take(200),
        subject = obj.optString("subject").trim().take(200),
        energyRequired = EnergyLevel.safeValueOf(obj.optString("energyRequired")).name,
        estimatedMinutes = obj.optLong("estimatedMinutes", 20L).coerceIn(5L, 240L),
        firstStep = obj.optString("firstStep").trim().take(400),
        status = TaskStatus.PENDING.name,
        scheduleOrder = (existingCount + i).toLong(),
      )
    }
  }

  suspend fun recommendTask(
    tasks: List<TaskItem>,
    energy: EnergyLevel,
    availableMinutes: Int,
  ): TaskRecommendation {
    val active = tasks.filter { it.statusEnum() != TaskStatus.COMPLETED }
    require(active.isNotEmpty()) { "لا توجد مهام نشطة للترشيح." }

    val taskListText =
      active.joinToString("\n") { t ->
        "- id=${t.id} | العنوان: ${t.title} | التصنيف: ${t.categoryEnum().labelAr} | الطاقة: ${t.energyEnum().labelAr} | الوقت: ${t.estimatedMinutes} دقيقة"
      }

    val prompt =
      """
      حالة المستخدم الآن:
      - مستوى الطاقة: ${energy.labelAr}
      - الوقت المتاح: $availableMinutes دقيقة

      المهام المتاحة:
      $taskListText

      اختر مهمة واحدة فقط هي الأنسب للبدء بها الآن، واذكر السبب بإيجاز دافئ ونصيحة للبدء فوراً.
      """.trimIndent()

    val response = withTimeout(60_000L) { recommendationModel.generateContent(prompt) }
    val json = JSONObject(response.text ?: throw IllegalStateException("رد فارغ من المساعد."))
    val pickedId = json.optString("taskId").trim()
    val validId = active.firstOrNull { it.id == pickedId }?.id ?: active.first().id
    return TaskRecommendation(
      taskId = validId,
      reason = json.optString("reason", "هذه المهمة تناسب طاقتك ووقتك الحالي."),
      starterTip = json.optString("starterTip", "ابدأ بأول خطوة لمدة 5 دقائق فقط."),
    )
  }

  suspend fun executeTaskWithAgent(task: TaskItem): AgentExecutionResult {
    val prompt =
      """
      بصفتك وكيلاً تنفيذياً ذكياً في "وضع مهمة"، بادر بتنفيذ الجزء الأول من هذه المهمة نيابةً عن المستخدم:
      - المهمة: ${task.title}
      - التفاصيل: ${task.details.ifBlank { "لا توجد تفاصيل إضافية" }}
      - التصنيف: ${task.categoryEnum().labelAr}
      - القناة الحالية: ${task.channelEnum().labelAr}
      - الوقت المتوقع: ${task.estimatedMinutes} دقيقة

      المطلوب:
      1) تحديد actionChannel المناسب (EMAIL، MESSAGE، CALENDAR، DEVICE_CONTROL، GENERAL).
      2) إذا كان DEVICE_CONTROL حدد deviceActionType المناسب و deviceActionParam.
      3) استخراج recipient و subject إن وجدا.
      4) خطة عمل من 3 إلى 5 خطوات واضحة ومباشرة.
      5) إنشاء المخرج الأولي الكامل الجاهز للإرسال أو التنفيذ مباشرة.
      """.trimIndent()

    val response = withTimeout(60_000L) { agentExecutionModel.generateContent(prompt) }
    val json = JSONObject(response.text ?: throw IllegalStateException("تعذر توليد خطة الوكيل."))
    val stepsArr = json.optJSONArray("steps")
    val steps =
      if (stepsArr != null) {
        (0 until stepsArr.length()).mapNotNull { idx ->
          stepsArr.optString(idx).trim().takeIf { it.isNotEmpty() }
        }
      } else {
        emptyList()
      }
    return AgentExecutionResult(
      steps = steps,
      draftType = json.optString("draftType", "مخرج تنفيذي").ifBlank { "مخرج تنفيذي" },
      draftContent = json.optString("draftContent", "").trim(),
      actionChannel = ActionChannel.safeValueOf(json.optString("actionChannel", task.actionChannel)),
      recipient = json.optString("recipient", task.recipient).trim(),
      subject = json.optString("subject", task.subject.ifBlank { task.title }).trim(),
      deviceActionType =
        DeviceActionType.safeValueOf(json.optString("deviceActionType", task.deviceActionType)),
      deviceActionParam = json.optString("deviceActionParam", task.deviceActionParam).trim(),
    )
  }

  suspend fun rescueDay(
    tasks: List<TaskItem>,
    availableMinutes: Int,
    energy: EnergyLevel,
  ): SmartRescuePlan {
    val active = tasks.filter { it.statusEnum() != TaskStatus.COMPLETED }
    require(active.isNotEmpty()) { "لا توجد مهام نشطة لإعادة جدولتها." }

    val listText =
      active.joinToString("\n") { t ->
        "- id=${t.id} | ${t.title} | ${t.categoryEnum().labelAr} | ${t.estimatedMinutes} دقيقة"
      }

    val prompt =
      """
      المستخدم يشعر بضغط وتراكم المهام ويريد "إنقاذ يومه" بواقعية:
      - الوقت المتبقي اليوم: $availableMinutes دقيقة
      - الطاقة الحالية: ${energy.labelAr}

      المهام الحالية:
      $listText

      المطلوب:
      1) orderedTaskIds: ترتيب معرفات المهام بواقعية (الأهم والأقرب للإنجاز أولاً).
      2) deferredTaskIds: معرفات المهام التي يُنصح بتأجيلها لغدٍ أو لاحقاً.
      3) adviceSummary: نصيحة هادئة وعملية بما يجب التركيز عليه وما يمكن دمجه.
      4) apologyMessage: رسالة اعتذار أو طلب تمديد وقت مهذبة وجاهزة للنسخ باللغة العربية إذا تأخرت مهمة أو اجتماع.
      """.trimIndent()

    val response = withTimeout(60_000L) { rescueModel.generateContent(prompt) }
    val json = JSONObject(response.text ?: throw IllegalStateException("تعذر إعداد خطة الإنقاذ."))
    val validIds = active.map { it.id }.toSet()
    val orderedArr = json.optJSONArray("orderedTaskIds")
    val ordered =
      if (orderedArr != null) {
        (0 until orderedArr.length())
          .map { orderedArr.optString(it).trim() }
          .filter { validIds.contains(it) }
          .distinct()
      } else {
        emptyList()
      }
    val remaining = active.map { it.id }.filter { !ordered.contains(it) }
    val deferredArr = json.optJSONArray("deferredTaskIds")
    val deferred =
      if (deferredArr != null) {
        (0 until deferredArr.length())
          .map { deferredArr.optString(it).trim() }
          .filter { validIds.contains(it) }
          .distinct()
      } else {
        emptyList()
      }

    return SmartRescuePlan(
      orderedTaskIds = ordered + remaining,
      deferredTaskIds = deferred,
      adviceSummary =
        json.optString("adviceSummary", "تمت إعادة ترتيب يومك للتركيز على الأهم فقط."),
      apologyMessage =
        json.optString(
          "apologyMessage",
          "السلام عليكم، أعتذر عن التأخير الطارئ، أعمل حالياً على إنهاء المطلوب وسأوافيكم بالتحديث قريباً. شكراً لتفهمكم.",
        ),
    )
  }

  fun streamAssistantReply(
    userQuestion: String,
    tasks: List<TaskItem>,
    energy: EnergyLevel,
    availableMinutes: Int,
    recentHistory: List<Pair<String, String>>,
  ): Flow<String> {
    val activeSummary =
      tasks
        .filter { it.statusEnum() != TaskStatus.COMPLETED }
        .take(10)
        .joinToString("\n") {
          "• ${it.title} (${it.categoryEnum().labelAr} - ${it.estimatedMinutes} د)"
        }
        .ifBlank { "لا توجد مهام نشطة حالياً." }

    val historyText =
      recentHistory.takeLast(6).joinToString("\n") { (role, msg) ->
        val speaker = if (role == "USER") "المستخدم" else "منجز"
        "$speaker: $msg"
      }

    val prompt =
      """
      سياق اليوم الحالي للمستخدم:
      - الطاقة: ${energy.labelAr}
      - الوقت المتاح: $availableMinutes دقيقة
      - المهام النشطة:
      $activeSummary

      ${if (historyText.isNotBlank()) "المحادثة السابقة:\n$historyText\n" else ""}
      سؤال المستخدم الآن:
      $userQuestion
      """.trimIndent()

    return assistantChatModel.generateContentStream(prompt).mapNotNull { chunk -> chunk.text }
  }
}
