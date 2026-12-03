@file:OptIn(com.google.firebase.ai.type.PublicPreviewAPI::class)

package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

sealed interface TtsUiState {
  data object Idle : TtsUiState
  data class Loading(val key: String) : TtsUiState
  data class Playing(val key: String) : TtsUiState
  data class Error(val key: String, val message: String) : TtsUiState
}

class GeminiTtsPlayer(context: Context) {
  private val appContext = context.applicationContext

  private val ttsModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.8-flash-tts",
      generationConfig =
        generationConfig {
          responseModalities = listOf(ResponseModality.AUDIO)
          speechConfig = SpeechConfig(voice = Voice("Kore"))
        },
    )
  }

  private val _state = MutableStateFlow<TtsUiState>(TtsUiState.Idle)
  val state: StateFlow<TtsUiState> = _state.asStateFlow()

  private var activeAudioTrack: AudioTrack? = null
  private var activeMediaPlayer: MediaPlayer? = null
  private var activeJob: Job? = null

  suspend fun speak(key: String, text: String) {
    val trimmed = text.trim().take(1500)
    if (trimmed.isEmpty()) return

    val current = _state.value
    if ((current is TtsUiState.Playing && current.key == key) ||
      (current is TtsUiState.Loading && current.key == key)
    ) {
      stop()
      return
    }

    stop()
    _state.value = TtsUiState.Loading(key)

    try {
      val response =
        withTimeout(60_000L) {
          ttsModel.generateContent(
            "اقرأ النص العربي التالي بصوت واضح وهادئ وطبيعي بدون أي إضافات:\n$trimmed"
          )
        }
      val audioPart =
        response.candidates
          .firstOrNull()
          ?.content
          ?.parts
          ?.filterIsInstance<InlineDataPart>()
          ?.firstOrNull()

      if (audioPart == null || audioPart.inlineData.isEmpty()) {
        _state.value = TtsUiState.Error(key, "لم يُرجع نموذج الصوت بيانات صوتية.")
        return
      }

      _state.value = TtsUiState.Playing(key)
      playAudioBytes(audioPart.inlineData, audioPart.mimeType)
      if (_state.value is TtsUiState.Playing) {
        _state.value = TtsUiState.Idle
      }
    } catch (e: CancellationException) {
      _state.value = TtsUiState.Idle
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gemini TTS failed", e)
      _state.value = TtsUiState.Error(key, e.localizedMessage ?: "تعذر تشغيل القراءة الصوتية.")
    }
  }

  fun stop() {
    activeJob?.cancel()
    activeJob = null
    try {
      activeAudioTrack?.apply {
        if (playState == AudioTrack.PLAYSTATE_PLAYING) stop()
        release()
      }
    } catch (_: Exception) {}
    activeAudioTrack = null

    try {
      activeMediaPlayer?.apply {
        if (isPlaying) stop()
        release()
      }
    } catch (_: Exception) {}
    activeMediaPlayer = null

    _state.value = TtsUiState.Idle
  }

  private suspend fun playAudioBytes(bytes: ByteArray, mimeType: String) =
    withContext(Dispatchers.IO) {
      coroutineScope {
        activeJob = coroutineContext[Job]
        val isRiffWav =
          bytes.size >= 4 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

        if (isRiffWav || mimeType.contains("mp3", ignoreCase = true) || mimeType.contains("ogg", ignoreCase = true)) {
          val ext =
            when {
              isRiffWav || mimeType.contains("wav", ignoreCase = true) -> "wav"
              mimeType.contains("ogg", ignoreCase = true) -> "ogg"
              else -> "mp3"
            }
          val tempFile = File.createTempFile("munjiz_tts_", ".$ext", appContext.cacheDir)
          try {
            tempFile.writeBytes(bytes)
            val player = MediaPlayer()
            activeMediaPlayer = player
            player.setAudioAttributes(
              AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .build()
            )
            player.setDataSource(tempFile.absolutePath)
            player.prepare()
            player.start()
            while (player.isPlaying) {
              kotlinx.coroutines.delay(100L)
            }
          } finally {
            try {
              activeMediaPlayer?.release()
            } catch (_: Exception) {}
            activeMediaPlayer = null
            tempFile.delete()
          }
        } else {
          val sampleRate = parseSampleRate(mimeType) ?: 24000
          val minBuffer =
            AudioTrack.getMinBufferSize(
              sampleRate,
              AudioFormat.CHANNEL_OUT_MONO,
              AudioFormat.ENCODING_PCM_16BIT,
            )
          val bufferSize = maxOf(minBuffer, 4096)
          val track =
            AudioTrack.Builder()
              .setAudioAttributes(
                AudioAttributes.Builder()
                  .setUsage(AudioAttributes.USAGE_MEDIA)
                  .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                  .build()
              )
              .setAudioFormat(
                AudioFormat.Builder()
                  .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                  .setSampleRate(sampleRate)
                  .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                  .build()
              )
              .setBufferSizeInBytes(bufferSize)
              .setTransferMode(AudioTrack.MODE_STREAM)
              .build()
          activeAudioTrack = track
          try {
            track.play()
            var offset = 0
            while (offset < bytes.size) {
              val toWrite = minOf(bufferSize, bytes.size - offset)
              val written = track.write(bytes, offset, toWrite)
              if (written <= 0) break
              offset += written
            }
            val durationMs = (bytes.size.toLong() * 1000L) / (sampleRate * 2L)
            kotlinx.coroutines.delay(minOf(durationMs.coerceAtLeast(150L), 60_000L))
          } finally {
            try {
              track.stop()
              track.release()
            } catch (_: Exception) {}
            activeAudioTrack = null
          }
        }
      }
    }

  private fun parseSampleRate(mimeType: String): Int? {
    val regex = Regex("rate=(\\d+)")
    return regex.find(mimeType)?.groupValues?.getOrNull(1)?.toIntOrNull()
  }

  private companion object {
    const val TAG = "GeminiTtsPlayer"
  }
}
