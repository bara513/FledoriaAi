package com.example.ui.workspace

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.TtsUiState
import com.example.data.AssistantMessage
import com.example.ui.components.TtsSpeakButton
import com.example.ui.components.copyToClipboard
import com.example.viewmodel.DataUiState

@Composable
fun AssistantChatTab(
  messagesState: DataUiState<List<AssistantMessage>>,
  streamingText: String?,
  chatError: String?,
  ttsState: TtsUiState,
  onSendMessage: (String) -> Unit,
  onClearChat: () -> Unit,
  onToggleSpeak: (String, String) -> Unit,
  onShowFeedback: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var inputText by remember { mutableStateOf("") }
  val listState = rememberLazyListState()

  val voiceLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        val spoken =
          result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
          inputText = spoken
        }
      }
    }

  val messages = (messagesState as? DataUiState.Success)?.data.orEmpty()

  LaunchedEffect(messages.size, streamingText) {
    val total = messages.size + if (streamingText != null) 1 else 0
    if (total > 0) {
      listState.animateScrollToItem(total - 1)
    }
  }

  Column(modifier = modifier.fillMaxSize().imePadding()) {
    // Top Quick Prompts & Clear Action
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(
          "أرسل إيميل لمديري أعتذر فيه عن التأخير اليوم",
          "شغّل الكشاف الآن",
          "أضف موعد اجتماع مراجعة المشروع غداً",
          "ابعت رسالة لزميلي أنني في الطريق",
          "افحص أمان الجهاز بجوجل ديفندر",
          "رتّب أولوياتي الآن",
        ).forEach { suggestion ->
          AssistChip(
            onClick = { if (streamingText == null) onSendMessage(suggestion) },
            label = { Text(suggestion, style = MaterialTheme.typography.labelMedium) },
            modifier = Modifier.heightIn(min = 48.dp),
          )
        }
      }

      if (messages.isNotEmpty()) {
        IconButton(
          onClick = onClearChat,
          modifier = Modifier.size(48.dp).testTag("clear_chat_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteSweep,
            contentDescription = "مسح المحادثة",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Chat Messages
    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (messages.isEmpty() && streamingText == null) {
        item(key = "chat_intro") {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.AutoAwesome,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "المساعد الشخصي والتحكم الذكي",
                  style = MaterialTheme.typography.titleMedium,
                )
              }
              Text(
                text =
                  "اطلب مني أي شيء: إرسال إيميل أو رسالة، إضافة موعد للتقويم، أو التحكم بالجهاز (الكشاف، عدم الإزعاج، المنبه، الصوت، فحص الأمان) — وسأحوّل طلبك تلقائياً إلى «وضع مهمة» للتنفيذ الفوري.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      items(items = messages, key = { it.id }) { msg ->
        ChatBubble(
          isUser = msg.role == "USER",
          text = msg.text,
          messageKey = "msg_${msg.id}",
          ttsState = ttsState,
          onToggleSpeak = { onToggleSpeak("msg_${msg.id}", msg.text) },
          onCopy = {
            copyToClipboard(context, "رد منجز", msg.text)
            onShowFeedback("تم نسخ النص")
          },
        )
      }

      if (streamingText != null) {
        item(key = "streaming_bubble") {
          ChatBubble(
            isUser = false,
            text = streamingText.ifEmpty { "يفكر المساعد..." },
            messageKey = "streaming",
            ttsState = ttsState,
            isStreaming = true,
            onToggleSpeak = {},
            onCopy = {},
          )
        }
      }

      if (chatError != null) {
        item(key = "chat_error") {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = chatError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      }
    }

    // Message Composer with Voice Input
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      tonalElevation = 2.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilledTonalIconButton(
          onClick = {
            try {
              val intent =
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                  putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                  )
                  putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar")
                  putExtra(RecognizerIntent.EXTRA_PROMPT, "تحدث بأمرك للمساعد أو الجهاز...")
                }
              voiceLauncher.launch(intent)
            } catch (_: Exception) {
              onShowFeedback("التعرف الصوتي غير متوفر على هذا الجهاز.")
            }
          },
          modifier = Modifier.size(48.dp).testTag("voice_input_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "إملاء صوتي",
          )
        }

        OutlinedTextField(
          value = inputText,
          onValueChange = { inputText = it },
          placeholder = { Text("اكتب أمراً أو سؤالاً للمساعد...") },
          maxLines = 4,
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.weight(1f).testTag("chat_input_field"),
        )

        FilledIconButton(
          onClick = {
            val q = inputText.trim()
            if (q.isNotEmpty() && streamingText == null) {
              inputText = ""
              onSendMessage(q)
            }
          },
          enabled = inputText.isNotBlank() && streamingText == null,
          modifier = Modifier.size(52.dp).testTag("chat_send_button"),
        ) {
          if (streamingText != null) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.Send,
              contentDescription = "إرسال الرسالة",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ChatBubble(
  isUser: Boolean,
  text: String,
  messageKey: String,
  ttsState: TtsUiState,
  isStreaming: Boolean = false,
  onToggleSpeak: () -> Unit,
  onCopy: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxWidth(),
    contentAlignment = if (isUser) Alignment.CenterStart else Alignment.CenterEnd,
  ) {
    Surface(
      color =
        if (isUser) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainer,
      shape = RoundedCornerShape(20.dp),
      modifier = Modifier.widthIn(max = 360.dp),
    ) {
      Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = text,
          style = MaterialTheme.typography.bodyLarge,
          color =
            if (isUser) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface,
        )

        if (!isUser && !isStreaming) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TtsSpeakButton(
              ttsKey = messageKey,
              ttsState = ttsState,
              onToggleSpeak = onToggleSpeak,
              compact = true,
            )
            TextButton(
              onClick = onCopy,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("نسخ", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }
  }
}
