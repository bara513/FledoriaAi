package com.example.ui.sheets

import android.app.Activity
import android.app.PendingIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.actions.ContactMatch
import com.example.actions.DeviceControlManager
import com.example.actions.GmailAndActionExecutor
import com.example.ai.TtsUiState
import com.example.data.ActionChannel
import com.example.data.DeviceActionType
import com.example.data.EnergyLevel
import com.example.data.SmartRescuePlan
import com.example.data.TaskCategory
import com.example.data.TaskItem
import com.example.data.TaskStatus
import com.example.ui.components.BadgePill
import com.example.ui.components.CategoryBadge
import com.example.ui.components.TtsSpeakButton
import com.example.ui.components.copyToClipboard
import com.example.viewmodel.AiTaskState
import com.example.viewmodel.EmailDispatchState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrainDumpSheet(
  brainDumpState: AiTaskState<Int>,
  onSubmit: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var rawText by remember { mutableStateOf("") }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Psychology,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(text = "صندوق تفريغ الفوضى", style = MaterialTheme.typography.headlineSmall)
      }

      Text(
        text =
          "اكتب كل ما يشغل ذهنك بشكل عشوائي؛ سيحوّل الوكيل كلامك إلى مهام مصنفة (عاجل، قابل للتنفيذ الآلي، مؤجل) مع خطوة بداية واضحة.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      AssistChip(
        onClick = {
          rawText =
            "تجهيز عرض التقدم الشهري للاجتماع غداً، إرسال إيميل لمديري بخصوص تعديل الموعد، تشغيل مؤقت تركيز 25 دقيقة، قراءة مقالة عن إدارة الوقت"
        },
        label = { Text("تعبئة مثال سريع للتجربة", style = MaterialTheme.typography.labelMedium) },
        modifier = Modifier.heightIn(min = 48.dp),
      )

      OutlinedTextField(
        value = rawText,
        onValueChange = { rawText = it },
        label = { Text("أفكارك ومهامك العشوائية") },
        placeholder = { Text("مثال: لازم أرسل إيميل للمدير، عندي مكالمة مهمة، وتنظيف البريد...") },
        minLines = 5,
        maxLines = 9,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().testTag("brain_dump_input"),
      )

      if (brainDumpState is AiTaskState.Error) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = brainDumpState.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      Button(
        onClick = { onSubmit(rawText) },
        enabled = brainDumpState !is AiTaskState.Loading && rawText.isNotBlank(),
        modifier =
          Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("submit_brain_dump_button"),
        shape = RoundedCornerShape(16.dp),
      ) {
        if (brainDumpState is AiTaskState.Loading) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("يفرز الوكيل مهامك...")
        } else {
          Icon(
            imageVector = Icons.Rounded.AutoAwesome,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("فرز وتصنيف بالوكيل", style = MaterialTheme.typography.labelLarge)
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentActionWorkspaceSheet(
  task: TaskItem,
  agentState: AiTaskState<*>,
  emailDispatchState: EmailDispatchState,
  ttsState: TtsUiState,
  contacts: List<ContactMatch>,
  onSearchContacts: (String) -> Unit,
  onExecuteAgent: () -> Unit,
  onSaveWorkspace: (String, ActionChannel, String, String, DeviceActionType, String) -> Unit,
  onSendGmail: (Activity, String, String, String, String?, (PendingIntent) -> Unit, () -> Unit) -> Unit,
  onCreateGoogleCalendar: (Activity, String, String, String?, (PendingIntent) -> Unit, () -> Unit) -> Unit,
  onExecuteDeviceAction: (DeviceActionType, String, String, () -> Unit) -> Unit,
  onExternalActionSent: (ActionChannel, String, String, String, String) -> Unit,
  onToggleComplete: () -> Unit,
  onToggleSpeak: (String, String) -> Unit,
  onShowFeedback: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    AgentActionWorkspaceContent(
      task = task,
      agentState = agentState,
      emailDispatchState = emailDispatchState,
      ttsState = ttsState,
      contacts = contacts,
      onSearchContacts = onSearchContacts,
      onExecuteAgent = onExecuteAgent,
      onSaveWorkspace = onSaveWorkspace,
      onSendGmail = { activity, to, subject, body, token, onConsent ->
        onSendGmail(activity, to, subject, body, token, onConsent, onDismiss)
      },
      onCreateGoogleCalendar = { activity, title, desc, token, onConsent ->
        onCreateGoogleCalendar(activity, title, desc, token, onConsent, onDismiss)
      },
      onExecuteDeviceAction = { type, param, draft ->
        onExecuteDeviceAction(type, param, draft, onDismiss)
      },
      onExternalActionSent = { ch, to, subj, body, summary ->
        onExternalActionSent(ch, to, subj, body, summary)
        onDismiss()
      },
      onToggleComplete = {
        onToggleComplete()
        onDismiss()
      },
      onToggleSpeak = onToggleSpeak,
      onShowFeedback = onShowFeedback,
      modifier = Modifier.padding(horizontal = 20.dp).navigationBarsPadding(),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentActionWorkspaceContent(
  task: TaskItem,
  agentState: AiTaskState<*>,
  emailDispatchState: EmailDispatchState,
  ttsState: TtsUiState,
  contacts: List<ContactMatch>,
  onSearchContacts: (String) -> Unit,
  onExecuteAgent: () -> Unit,
  onSaveWorkspace: (String, ActionChannel, String, String, DeviceActionType, String) -> Unit,
  onSendGmail: (Activity, String, String, String, String?, (PendingIntent) -> Unit) -> Unit,
  onCreateGoogleCalendar: (Activity, String, String, String?, (PendingIntent) -> Unit) -> Unit,
  onExecuteDeviceAction: (DeviceActionType, String, String) -> Unit,
  onExternalActionSent: (ActionChannel, String, String, String, String) -> Unit,
  onToggleComplete: () -> Unit,
  onToggleSpeak: (String, String) -> Unit,
  onShowFeedback: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val activity = context as? Activity
  val scope = rememberCoroutineScope()

  var selectedChannel by remember(task.id, task.actionChannel) {
    mutableStateOf(task.channelEnum())
  }
  var recipient by remember(task.id, task.recipient) { mutableStateOf(task.recipient) }
  var subject by remember(task.id, task.subject) {
    mutableStateOf(task.subject.ifBlank { task.title })
  }
  var deviceActionType by remember(task.id, task.deviceActionType) {
    mutableStateOf(task.deviceActionEnum())
  }
  var deviceActionParam by remember(task.id, task.deviceActionParam) {
    mutableStateOf(task.deviceActionParam)
  }
  var editableDraft by remember(task.id, task.agentDraft) { mutableStateOf(task.agentDraft) }
  var showContactsPicker by remember { mutableStateOf(false) }
  var pendingConsentPurpose by remember { mutableStateOf("EMAIL") }
  val checkedSteps = remember(task.id) { mutableStateMapOf<Int, Boolean>() }

  val googleConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val token = GmailAndActionExecutor.extractAccessTokenFromResult(context, result.data)
      if (!token.isNullOrBlank() && activity != null) {
        if (pendingConsentPurpose == "CALENDAR") {
          onCreateGoogleCalendar(activity, subject, editableDraft, token) {}
        } else {
          onSendGmail(activity, recipient, subject, editableDraft, token) {}
        }
      } else {
        onShowFeedback("لم يتم منح صلاحية Google المطلوبة.")
      }
    }

  val contactsPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        onSearchContacts("")
        showContactsPicker = true
      } else {
        onShowFeedback("اسمح بقراءة جهات الاتصال لعرض الأسماء.")
      }
    }

  val calendarPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        scope.launch {
          val ok =
            GmailAndActionExecutor.insertDeviceCalendarEventDirect(
              context = context,
              title = subject,
              description = editableDraft,
              durationMinutes = task.estimatedMinutes,
            )
          if (ok) {
            onExternalActionSent(
              ActionChannel.CALENDAR,
              recipient,
              subject,
              editableDraft,
              "أضاف الوكيل الموعد ($subject) مباشرة لتقويم الجهاز",
            )
          } else {
            GmailAndActionExecutor.openCalendarEvent(context, subject, editableDraft)
          }
        }
      } else {
        GmailAndActionExecutor.openCalendarEvent(context, subject, editableDraft)
      }
    }

  LaunchedEffect(
    task.agentDraft,
    task.actionChannel,
    task.recipient,
    task.subject,
    task.deviceActionType,
    task.deviceActionParam,
  ) {
    if (task.agentDraft.isNotBlank()) editableDraft = task.agentDraft
    selectedChannel = task.channelEnum()
    if (task.recipient.isNotBlank()) recipient = task.recipient
    if (task.subject.isNotBlank()) subject = task.subject
    deviceActionType = task.deviceActionEnum()
    if (task.deviceActionParam.isNotBlank()) deviceActionParam = task.deviceActionParam
  }

  Column(
    modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.SmartToy,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        BadgePill(
          text = "وضع «مهمة» • الوكيل التنفيذي",
          containerColor = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
      }
      CategoryBadge(task.categoryEnum())
    }

    Text(text = task.title, style = MaterialTheme.typography.headlineSmall)

    if (task.details.isNotBlank()) {
      Text(
        text = task.details,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Channel Switcher Chips for Autonomous Execution
    Text(text = "قناة التنفيذ المباشر", style = MaterialTheme.typography.labelLarge)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      ActionChannel.entries.forEach { channel ->
        FilterChip(
          selected = selectedChannel == channel,
          onClick = { selectedChannel = channel },
          label = { Text(channel.labelAr, style = MaterialTheme.typography.labelSmall) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("channel_${channel.name}"),
        )
      }
    }

    if (task.firstStep.isNotBlank()) {
      Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "خطوة البدء المقترحة: ${task.firstStep}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    Button(
      onClick = onExecuteAgent,
      enabled = agentState !is AiTaskState.Loading,
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("agent_execute_button"),
      shape = RoundedCornerShape(16.dp),
    ) {
      if (agentState is AiTaskState.Loading) {
        CircularProgressIndicator(
          modifier = Modifier.size(18.dp),
          color = MaterialTheme.colorScheme.onPrimary,
          strokeWidth = 2.dp,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("يجهّز الوكيل التنفيذ والمخرج...")
      } else {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (task.agentDraft.isBlank()) "نفّذ معي الآن" else "إعادة التوليد بالوكيل",
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }

    if (agentState is AiTaskState.Error) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = agentState.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    if (task.agentSteps.isNotEmpty()) {
      HorizontalDivider()
      Text(text = "خطة التنفيذ خطوة بخطوة", style = MaterialTheme.typography.titleMedium)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        task.agentSteps.forEachIndexed { index, step ->
          val checked = checkedSteps[index] ?: false
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Checkbox(
                checked = checked,
                onCheckedChange = { checkedSteps[index] = it },
                modifier = Modifier.size(48.dp),
              )
              Text(
                text = "${index + 1}. $step",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
            }
          }
        }
      }
    }

    HorizontalDivider()

    // Channel-Specific Fields
    if (selectedChannel == ActionChannel.EMAIL || selectedChannel == ActionChannel.MESSAGE) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (selectedChannel == ActionChannel.EMAIL) "بيانات الإيميل"
            else "بيانات الرسالة",
          style = MaterialTheme.typography.titleSmall,
        )
        TextButton(
          onClick = {
            if (
              DeviceControlManager.hasPermission(context, android.Manifest.permission.READ_CONTACTS)
            ) {
              onSearchContacts("")
              showContactsPicker = !showContactsPicker
            } else {
              contactsPermissionLauncher.launch(android.Manifest.permission.READ_CONTACTS)
            }
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Icon(Icons.Rounded.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("من جهات الاتصال")
        }
      }

      if (showContactsPicker && contacts.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          contacts
            .filter {
              if (selectedChannel == ActionChannel.EMAIL) it.email.isNotBlank()
              else it.phone.isNotBlank()
            }
            .take(6)
            .forEach { contact ->
              AssistChip(
                onClick = {
                  recipient =
                    if (selectedChannel == ActionChannel.EMAIL) contact.email else contact.phone
                  showContactsPicker = false
                },
                label = {
                  val detail =
                    if (selectedChannel == ActionChannel.EMAIL) contact.email else contact.phone
                  Text("${contact.name}: $detail", style = MaterialTheme.typography.labelSmall)
                },
                modifier = Modifier.heightIn(min = 48.dp),
              )
            }
        }
      }

      OutlinedTextField(
        value = recipient,
        onValueChange = { recipient = it },
        label = {
          Text(
            if (selectedChannel == ActionChannel.EMAIL) "البريد الإلكتروني للمستلم (إلى)"
            else "رقم أو اسم المستلم"
          )
        },
        placeholder = {
          Text(
            if (selectedChannel == ActionChannel.EMAIL) "example@company.com"
            else "مثال: +9665... أو الاسم"
          )
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("task_recipient_input"),
      )
    }

    if (selectedChannel == ActionChannel.EMAIL || selectedChannel == ActionChannel.CALENDAR) {
      OutlinedTextField(
        value = subject,
        onValueChange = { subject = it },
        label = {
          Text(
            if (selectedChannel == ActionChannel.EMAIL) "موضوع الإيميل"
            else "عنوان الموعد في التقويم"
          )
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("task_subject_input"),
      )
    }

    if (selectedChannel == ActionChannel.DEVICE_CONTROL) {
      Text("أمر التحكم بالجهاز", style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        DeviceActionType.entries.filter { it != DeviceActionType.NONE }.forEach { action ->
          FilterChip(
            selected = deviceActionType == action,
            onClick = { deviceActionType = action },
            label = { Text(action.labelAr, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }
      OutlinedTextField(
        value = deviceActionParam,
        onValueChange = { deviceActionParam = it },
        label = { Text("قيمة الأمر (الوقت، الدقائق، % الصوت، الرقم، أو البحث)") },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("device_action_param_input"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = task.agentDraftType.ifBlank { "المخرج التنفيذي الجاهز" },
        style = MaterialTheme.typography.titleMedium,
      )
      if (editableDraft.isNotBlank()) {
        TtsSpeakButton(
          ttsKey = "agent_draft_${task.id}",
          ttsState = ttsState,
          onToggleSpeak = { onToggleSpeak("agent_draft_${task.id}", editableDraft) },
          compact = true,
        )
      }
    }

    OutlinedTextField(
      value = editableDraft,
      onValueChange = { editableDraft = it },
      placeholder = { Text("سيظهر هنا نص الإيميل أو الرسالة أو تفاصيل المهمة...") },
      minLines = 4,
      maxLines = 10,
      shape = RoundedCornerShape(16.dp),
      modifier = Modifier.fillMaxWidth().testTag("agent_draft_editor"),
    )

    if (emailDispatchState is EmailDispatchState.Error) {
      Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = emailDispatchState.message,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onErrorContainer,
          modifier = Modifier.padding(12.dp),
        )
      }
    }

    // Channel-Specific Autonomous Execution CTA
    when (selectedChannel) {
      ActionChannel.EMAIL -> {
        Button(
          onClick = {
            if (activity != null) {
              pendingConsentPurpose = "EMAIL"
              onSendGmail(activity, recipient, subject, editableDraft, null) { pendingIntent ->
                googleConsentLauncher.launch(
                  IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
              }
            }
          },
          enabled =
            emailDispatchState !is EmailDispatchState.Sending &&
              editableDraft.isNotBlank() &&
              recipient.contains("@"),
          modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("send_gmail_button"),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
          if (emailDispatchState is EmailDispatchState.Sending) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onSecondary,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("يرسل الوكيل الإيميل عبر Gmail...")
          } else {
            Icon(
              imageVector = Icons.Rounded.Email,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "إرسال الإيميل بالذكاء الاصطناعي (Gmail)",
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        OutlinedButton(
          onClick = {
            val opened =
              GmailAndActionExecutor.openEmailClient(
                context,
                recipient,
                subject,
                editableDraft,
              )
            if (opened) {
              onExternalActionSent(
                ActionChannel.EMAIL,
                recipient,
                subject,
                editableDraft,
                "فتح الوكيل تطبيق البريد لإرسال الإيميل إلى $recipient",
              )
            } else {
              onShowFeedback("لا يوجد تطبيق بريد متاح على الجهاز.")
            }
          },
          enabled = editableDraft.isNotBlank(),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.MailOutline,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("إرسال عبر تطبيق البريد في الجهاز")
        }
      }

      ActionChannel.MESSAGE -> {
        Button(
          onClick = {
            val opened = GmailAndActionExecutor.openSmsMessagesApp(context, recipient, editableDraft)
            if (opened) {
              onExternalActionSent(
                ActionChannel.MESSAGE,
                recipient,
                subject,
                editableDraft,
                "جهّز الوكيل رسالة SMS إلى ${recipient.ifBlank { "المستلم" }}",
              )
            } else {
              onShowFeedback("تعذر فتح تطبيق الرسائل.")
            }
          },
          enabled = editableDraft.isNotBlank(),
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("send_sms_button"),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
          Icon(Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text("إرسال عبر تطبيق الرسائل (SMS)", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
          onClick = {
            val opened =
              GmailAndActionExecutor.openMessagingShare(context, recipient, editableDraft)
            if (opened) {
              onExternalActionSent(
                ActionChannel.MESSAGE,
                recipient,
                subject,
                editableDraft,
                "جهّز الوكيل الرسالة للمشاركة الفورية عبر التطبيقات",
              )
            }
          },
          enabled = editableDraft.isNotBlank(),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("send_message_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("إرسال عبر واتساب أو تطبيقات المراسلة")
        }
      }

      ActionChannel.CALENDAR -> {
        Button(
          onClick = {
            if (activity != null) {
              pendingConsentPurpose = "CALENDAR"
              onCreateGoogleCalendar(activity, subject, editableDraft, null) { pendingIntent ->
                googleConsentLauncher.launch(
                  IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
              }
            }
          },
          enabled = emailDispatchState !is EmailDispatchState.Sending,
          modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("add_google_calendar_button"),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Event,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("إضافة مباشرة إلى تقويم Google", style = MaterialTheme.typography.labelLarge)
        }

        OutlinedButton(
          onClick = {
            if (
              DeviceControlManager.hasPermission(context, android.Manifest.permission.WRITE_CALENDAR)
            ) {
              calendarPermissionLauncher.launch(android.Manifest.permission.WRITE_CALENDAR)
            } else {
              calendarPermissionLauncher.launch(android.Manifest.permission.WRITE_CALENDAR)
            }
          },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_calendar_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("حفظ مباشر في تقويم الجهاز")
        }
      }

      ActionChannel.DEVICE_CONTROL -> {
        Button(
          onClick = { onExecuteDeviceAction(deviceActionType, deviceActionParam, editableDraft) },
          modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp).testTag("execute_device_action_button"),
          shape = RoundedCornerShape(16.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.secondary,
              contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "تنفيذ الآن: ${deviceActionType.labelAr}",
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      ActionChannel.GENERAL -> Unit
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = {
          copyToClipboard(context, task.title, editableDraft)
          onShowFeedback("تم نسخ المخرج إلى الحافظة")
        },
        enabled = editableDraft.isNotBlank(),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ContentCopy,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("نسخ")
      }

      OutlinedButton(
        onClick = {
          onSaveWorkspace(
            editableDraft,
            selectedChannel,
            recipient,
            subject,
            deviceActionType,
            deviceActionParam,
          )
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Save,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("حفظ التعديل")
      }
    }

    Button(
      onClick = onToggleComplete,
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
      shape = RoundedCornerShape(16.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text =
          if (task.statusEnum() == TaskStatus.COMPLETED) "إعادة فتح المهمة" else "تحديد كمكتملة",
        style = MaterialTheme.typography.labelLarge,
      )
    }

    Spacer(modifier = Modifier.height(20.dp))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartRescueSheet(
  tasks: List<TaskItem>,
  rescueState: AiTaskState<SmartRescuePlan>,
  ttsState: TtsUiState,
  onGenerateRescue: () -> Unit,
  onApplyRescue: (SmartRescuePlan) -> Unit,
  onToggleSpeak: (String, String) -> Unit,
  onShowFeedback: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  LaunchedEffect(Unit) {
    if (rescueState is AiTaskState.Idle) {
      onGenerateRescue()
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.MedicalServices,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
        )
        Text(text = "إنقاذ اليوم بذكاء", style = MaterialTheme.typography.headlineSmall)
      }

      when (rescueState) {
        is AiTaskState.Loading,
        is AiTaskState.Idle -> {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator()
            Text(
              text = "يعيد الوكيل ترتيب يومك بواقعية ويجهز رسائل الاعتذار...",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        is AiTaskState.Error -> {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = rescueState.message,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(14.dp),
            )
          }
          Button(
            onClick = onGenerateRescue,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          ) {
            Text("إعادة المحاولة")
          }
        }
        is AiTaskState.Success -> {
          val plan = rescueState.data
          var apologyDraft by remember(plan) { mutableStateOf(plan.apologyMessage) }

          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("خطة الإنقاذ المقترحة", style = MaterialTheme.typography.titleMedium)
                TtsSpeakButton(
                  ttsKey = "rescue_summary",
                  ttsState = ttsState,
                  onToggleSpeak = {
                    onToggleSpeak("rescue_summary", "${plan.adviceSummary}. ${apologyDraft}")
                  },
                  compact = true,
                )
              }
              Text(
                text = plan.adviceSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }

          val orderedTasks =
            plan.orderedTaskIds.mapNotNull { id -> tasks.firstOrNull { it.id == id } }
          if (orderedTasks.isNotEmpty()) {
            Text("الترتيب الواقعي المقترح", style = MaterialTheme.typography.titleSmall)
            orderedTasks.forEachIndexed { idx, item ->
              val isDeferred = plan.deferredTaskIds.contains(item.id)
              Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${idx + 1}. ${item.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = if (isDeferred) "يُؤجَّل" else "اليوم",
                    style = MaterialTheme.typography.labelMedium,
                    color =
                      if (isDeferred) MaterialTheme.colorScheme.secondary
                      else MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }

          Text("رسالة اعتذار / تمديد جاهزة", style = MaterialTheme.typography.titleSmall)
          OutlinedTextField(
            value = apologyDraft,
            onValueChange = { apologyDraft = it },
            minLines = 3,
            maxLines = 6,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = {
                copyToClipboard(context, "رسالة تمديد", apologyDraft)
                onShowFeedback("تم نسخ الرسالة")
              },
              modifier = Modifier.weight(1f).heightIn(min = 50.dp),
              shape = RoundedCornerShape(14.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("نسخ الرسالة")
            }

            Button(
              onClick = { onApplyRescue(plan) },
              modifier =
                Modifier.weight(1f).heightIn(min = 50.dp).testTag("apply_rescue_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text("تطبيق الجدول", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskSheet(
  onAddTask: (String, String, TaskCategory, EnergyLevel, Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var title by remember { mutableStateOf("") }
  var details by remember { mutableStateOf("") }
  var category by remember { mutableStateOf(TaskCategory.NORMAL) }
  var energy by remember { mutableStateOf(EnergyLevel.MEDIUM) }
  var minutes by remember { mutableIntStateOf(30) }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(text = "إضافة مهمة جديدة", style = MaterialTheme.typography.headlineSmall)

      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        label = { Text("عنوان المهمة") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag("new_task_title_input"),
      )

      OutlinedTextField(
        value = details,
        onValueChange = { details = it },
        label = { Text("تفاصيل اختيارية") },
        minLines = 2,
        maxLines = 4,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      )

      Text("التصنيف", style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(TaskCategory.URGENT, TaskCategory.DELEGATABLE, TaskCategory.NORMAL).forEach { cat ->
          FilterChip(
            selected = category == cat,
            onClick = { category = cat },
            label = { Text(cat.labelAr, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          )
        }
      }

      Text("الطاقة المطلوبة والوقت", style = MaterialTheme.typography.titleSmall)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        EnergyLevel.entries.forEach { lvl ->
          FilterChip(
            selected = energy == lvl,
            onClick = { energy = lvl },
            label = { Text(lvl.shortAr, style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(15, 30, 60).forEach { mins ->
          FilterChip(
            selected = minutes == mins,
            onClick = { minutes = mins },
            label = { Text("$mins د", style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          )
        }
      }

      Button(
        onClick = {
          onAddTask(title, details, category, energy, minutes)
          onDismiss()
        },
        enabled = title.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save_new_task_button"),
        shape = RoundedCornerShape(16.dp),
      ) {
        Text("حفظ المهمة", style = MaterialTheme.typography.labelLarge)
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
