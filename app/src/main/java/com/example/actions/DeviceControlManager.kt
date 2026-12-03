package com.example.actions

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.data.DeviceActionType

data class PermissionStatusItem(
  val permission: String,
  val titleAr: String,
  val descriptionAr: String,
  val isGranted: Boolean,
)

data class DeviceTelemetryStatus(
  val hasFlashlight: Boolean,
  val isDndAccessGranted: Boolean,
  val isDndActive: Boolean,
  val mediaVolumePercent: Int,
  val ringVolumePercent: Int,
  val ringerModeLabel: String,
  val isWifiConnected: Boolean,
  val isBluetoothEnabled: Boolean?,
  val isDeviceSecureLockEnabled: Boolean,
  val isDeveloperAdbEnabled: Boolean,
  val permissions: List<PermissionStatusItem>,
)

data class DeviceActionOutcome(
  val success: Boolean,
  val messageAr: String,
)

object DeviceControlManager {
  private const val TAG = "DeviceControlManager"
  private const val FOCUS_CHANNEL_ID = "munjiz_focus_alerts"

  fun getAllRuntimePermissions(): Array<String> {
    val list =
      mutableListOf(
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.WRITE_CALENDAR,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.RECORD_AUDIO,
      )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      list.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      list.add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    return list.toTypedArray()
  }

  fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun inspectDeviceStatus(context: Context): DeviceTelemetryStatus {
    val hasFlash = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val dndGranted = nm.isNotificationPolicyAccessGranted
    val dndActive =
      dndGranted && nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL

    val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val mediaMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val mediaCur = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    val ringMax = audio.getStreamMaxVolume(AudioManager.STREAM_RING).coerceAtLeast(1)
    val ringCur = audio.getStreamVolume(AudioManager.STREAM_RING)
    val ringerLabel =
      when (audio.ringerMode) {
        AudioManager.RINGER_MODE_SILENT -> "صامت"
        AudioManager.RINGER_MODE_VIBRATE -> "اهتزاز"
        else -> "عادي"
      }

    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val activeNetwork = cm.activeNetwork
    val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
    val wifiConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

    val btEnabled: Boolean? =
      try {
        val canReadBt =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
          } else {
            true
          }
        if (canReadBt) {
          val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
          bm?.adapter?.isEnabled
        } else {
          null
        }
      } catch (_: SecurityException) {
        null
      } catch (_: Exception) {
        null
      }

    val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    val isSecure = keyguard.isDeviceSecure

    val adbEnabled =
      try {
        Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
      } catch (_: Exception) {
        false
      }

    val permissionItems =
      buildList {
        add(
          PermissionStatusItem(
            permission = Manifest.permission.READ_CALENDAR,
            titleAr = "قراءة التقويم",
            descriptionAr = "للاطلاع على مواعيدك اليومية عند التخطيط.",
            isGranted = hasPermission(context, Manifest.permission.READ_CALENDAR),
          )
        )
        add(
          PermissionStatusItem(
            permission = Manifest.permission.WRITE_CALENDAR,
            titleAr = "إضافة مواعيد التقويم",
            descriptionAr = "لإضافة الاجتماعات والتذكيرات مباشرة لتقويم الجهاز.",
            isGranted = hasPermission(context, Manifest.permission.WRITE_CALENDAR),
          )
        )
        add(
          PermissionStatusItem(
            permission = Manifest.permission.READ_CONTACTS,
            titleAr = "جهات الاتصال",
            descriptionAr = "للعثور على إيميلات وأرقام المستلمين تلقائياً.",
            isGranted = hasPermission(context, Manifest.permission.READ_CONTACTS),
          )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          add(
            PermissionStatusItem(
              permission = Manifest.permission.POST_NOTIFICATIONS,
              titleAr = "الإشعارات والتنبيهات",
              descriptionAr = "لتنبيهات التركيز وتأكيد تنفيذ المهام.",
              isGranted = hasPermission(context, Manifest.permission.POST_NOTIFICATIONS),
            )
          )
        }
        add(
          PermissionStatusItem(
            permission = Manifest.permission.RECORD_AUDIO,
            titleAr = "الميكروفون والأوامر الصوتية",
            descriptionAr = "لإملاء المهام والأوامر صوتياً للمساعد.",
            isGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO),
          )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          add(
            PermissionStatusItem(
              permission = Manifest.permission.BLUETOOTH_CONNECT,
              titleAr = "حالة البلوتوث",
              descriptionAr = "لقراءة حالة البلوتوث والتحكم بها في لوحة الجهاز.",
              isGranted = hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT),
            )
          )
        }
      }

    return DeviceTelemetryStatus(
      hasFlashlight = hasFlash,
      isDndAccessGranted = dndGranted,
      isDndActive = dndActive,
      mediaVolumePercent = ((mediaCur * 100f) / mediaMax).toInt().coerceIn(0, 100),
      ringVolumePercent = ((ringCur * 100f) / ringMax).toInt().coerceIn(0, 100),
      ringerModeLabel = ringerLabel,
      isWifiConnected = wifiConnected,
      isBluetoothEnabled = btEnabled,
      isDeviceSecureLockEnabled = isSecure,
      isDeveloperAdbEnabled = adbEnabled,
      permissions = permissionItems,
    )
  }

  fun setTorch(context: Context, enable: Boolean): DeviceActionOutcome {
    return try {
      val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
      val cameraId =
        cm.cameraIdList.firstOrNull { id ->
          cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
          ?: return DeviceActionOutcome(false, "لا يتوفر فلاش/كشاف في هذا الجهاز.")
      cm.setTorchMode(cameraId, enable)
      vibrateShort(context)
      DeviceActionOutcome(true, if (enable) "تم تشغيل الكشاف" else "تم إطفاء الكشاف")
    } catch (e: Exception) {
      Log.e(TAG, "Torch toggle failed", e)
      DeviceActionOutcome(false, e.localizedMessage ?: "تعذر التحكم بالكشاف.")
    }
  }

  fun setMediaVolumePercent(context: Context, percent: Int): DeviceActionOutcome {
    return try {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      val clamped = percent.coerceIn(0, 100)
      val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
      val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
      audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
      DeviceActionOutcome(true, "تم ضبط صوت الوسائط على $clamped%")
    } catch (e: Exception) {
      DeviceActionOutcome(false, e.localizedMessage ?: "تعذر تغيير مستوى الصوت.")
    }
  }

  fun setRingVolumePercent(context: Context, percent: Int): DeviceActionOutcome {
    return try {
      val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
      val clamped = percent.coerceIn(0, 100)
      val max = audio.getStreamMaxVolume(AudioManager.STREAM_RING)
      val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
      audio.setStreamVolume(AudioManager.STREAM_RING, target, AudioManager.FLAG_SHOW_UI)
      DeviceActionOutcome(true, "تم ضبط صوت الرنين على $clamped%")
    } catch (e: Exception) {
      DeviceActionOutcome(false, "يتطلب تغيير صوت الرنين صلاحية عدم الإزعاج على هذا الجهاز.")
    }
  }

  fun setDoNotDisturb(context: Context, enable: Boolean): DeviceActionOutcome {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (!nm.isNotificationPolicyAccessGranted) {
      openDndAccessSettings(context)
      return DeviceActionOutcome(
        false,
        "فعّل إذن «عدم الإزعاج» لتطبيق مُنجز من الإعدادات المفتوحة ثم أعد المحاولة.",
      )
    }
    return try {
      nm.setInterruptionFilter(
        if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
        else NotificationManager.INTERRUPTION_FILTER_ALL
      )
      vibrateShort(context)
      DeviceActionOutcome(
        true,
        if (enable) "تم تفعيل وضع التركيز (عدم الإزعاج)" else "تم إيقاف وضع عدم الإزعاج",
      )
    } catch (e: Exception) {
      DeviceActionOutcome(false, e.localizedMessage ?: "تعذر تعديل وضع عدم الإزعاج.")
    }
  }

  fun openDndAccessSettings(context: Context): Boolean {
    return try {
      val intent =
        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }

  fun setAlarm(context: Context, hour: Int, minute: Int, label: String): DeviceActionOutcome {
    return try {
      val intent =
        Intent(AlarmClock.ACTION_SET_ALARM).apply {
          putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
          putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
          putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "منبه مُنجز" })
          putExtra(AlarmClock.EXTRA_SKIP_UI, false)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم تجهيز المنبه للساعة %02d:%02d".format(hour, minute))
    } catch (e: Exception) {
      DeviceActionOutcome(false, "تعذر فتح تطبيق المنبه على الجهاز.")
    }
  }

  fun startTimer(context: Context, minutes: Int, label: String): DeviceActionOutcome {
    return try {
      val seconds = (minutes.coerceIn(1, 240)) * 60
      val intent =
        Intent(AlarmClock.ACTION_SET_TIMER).apply {
          putExtra(AlarmClock.EXTRA_LENGTH, seconds)
          putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "مؤقت تركيز من مُنجز" })
          putExtra(AlarmClock.EXTRA_SKIP_UI, false)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم تشغيل مؤقت لمدة $minutes دقيقة")
    } catch (e: Exception) {
      DeviceActionOutcome(false, "تعذر فتح المؤقت على الجهاز.")
    }
  }

  fun openSettingsScreen(context: Context, action: String, labelAr: String): DeviceActionOutcome {
    return try {
      val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم فتح $labelAr")
    } catch (_: Exception) {
      try {
        val fallback =
          Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        context.startActivity(fallback)
        DeviceActionOutcome(true, "تم فتح إعدادات الجهاز")
      } catch (e: Exception) {
        DeviceActionOutcome(false, "تعذر فتح الإعدادات.")
      }
    }
  }

  fun openGooglePlayProtect(context: Context): DeviceActionOutcome {
    val candidates =
      listOf(
        Intent("com.google.android.gms.security.VERIFY_APPS_SETTINGS"),
        Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps")),
        Intent(Settings.ACTION_SECURITY_SETTINGS),
      )
    for (candidate in candidates) {
      try {
        candidate.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(candidate)
        return DeviceActionOutcome(true, "تم فتح فحص الأمان وجوجل ديفندر (Google Play Protect)")
      } catch (_: Exception) {
        // try next fallback
      }
    }
    return DeviceActionOutcome(false, "تعذر فتح شاشة Google Play Protect على هذا الجهاز.")
  }

  fun openDialer(context: Context, phone: String): DeviceActionOutcome {
    return try {
      val clean = phone.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
      val uri = if (clean.isNotBlank()) Uri.parse("tel:$clean") else Uri.parse("tel:")
      val intent = Intent(Intent.ACTION_DIAL, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم فتح لوحة الاتصال")
    } catch (_: Exception) {
      DeviceActionOutcome(false, "تعذر فتح تطبيق الهاتف.")
    }
  }

  fun openMapsSearch(context: Context, query: String): DeviceActionOutcome {
    return try {
      val uri = Uri.parse("geo:0,0?q=${Uri.encode(query.ifBlank { "الموقع الحالي" })}")
      val intent = Intent(Intent.ACTION_VIEW, uri).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم فتح الخرائط والبحث عن: $query")
    } catch (_: Exception) {
      DeviceActionOutcome(false, "تعذر فتح تطبيق الخرائط.")
    }
  }

  fun openWebSearch(context: Context, query: String): DeviceActionOutcome {
    return try {
      val url =
        if (query.startsWith("http://") || query.startsWith("https://")) query
        else "https://www.google.com/search?q=${Uri.encode(query)}"
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      context.startActivity(intent)
      DeviceActionOutcome(true, "تم فتح البحث عن: $query")
    } catch (_: Exception) {
      DeviceActionOutcome(false, "تعذر فتح المتصفح.")
    }
  }

  fun sendFocusNotification(context: Context, title: String, body: String): DeviceActionOutcome {
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    ) {
      return DeviceActionOutcome(false, "اسمح بصلاحية الإشعارات أولاً لإرسال التنبيهات.")
    }
    return try {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel =
          NotificationChannel(
            FOCUS_CHANNEL_ID,
            "تنبيهات مُنجز التنفيذية",
            NotificationManager.IMPORTANCE_HIGH,
          )
        nm.createNotificationChannel(channel)
      }
      val notification =
        NotificationCompat.Builder(context, FOCUS_CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_dialog_info)
          .setContentTitle(title.ifBlank { "تذكير من مُنجز" })
          .setContentText(body.ifBlank { "حان وقت تنفيذ مهمتك الآن." })
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setAutoCancel(true)
          .build()
      nm.notify((System.currentTimeMillis() % 100000).toInt(), notification)
      vibrateShort(context)
      DeviceActionOutcome(true, "تم إرسال إشعار تذكير على الجهاز")
    } catch (e: Exception) {
      DeviceActionOutcome(false, e.localizedMessage ?: "تعذر إرسال الإشعار.")
    }
  }

  fun executeDeviceAction(
    context: Context,
    actionType: DeviceActionType,
    param: String,
    fallbackTitle: String,
  ): DeviceActionOutcome {
    val cleanParam = param.trim()
    return when (actionType) {
      DeviceActionType.TORCH_ON -> setTorch(context, true)
      DeviceActionType.TORCH_OFF -> setTorch(context, false)
      DeviceActionType.DND_ON -> setDoNotDisturb(context, true)
      DeviceActionType.DND_OFF -> setDoNotDisturb(context, false)
      DeviceActionType.SET_MEDIA_VOLUME -> {
        val pct = cleanParam.filter { it.isDigit() }.toIntOrNull() ?: 60
        setMediaVolumePercent(context, pct)
      }
      DeviceActionType.SET_RING_VOLUME -> {
        val pct = cleanParam.filter { it.isDigit() }.toIntOrNull() ?: 60
        setRingVolumePercent(context, pct)
      }
      DeviceActionType.SET_ALARM -> {
        val parts = cleanParam.split(":").mapNotNull { it.filter { ch -> ch.isDigit() }.toIntOrNull() }
        val hour = parts.getOrNull(0) ?: 8
        val minute = parts.getOrNull(1) ?: 0
        setAlarm(context, hour, minute, fallbackTitle)
      }
      DeviceActionType.SET_TIMER -> {
        val mins = cleanParam.filter { it.isDigit() }.toIntOrNull() ?: 25
        startTimer(context, mins, fallbackTitle)
      }
      DeviceActionType.OPEN_WIFI_PANEL -> {
        val action =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
          else Settings.ACTION_WIFI_SETTINGS
        openSettingsScreen(context, action, "لوحة الواي فاي")
      }
      DeviceActionType.OPEN_INTERNET_PANEL -> {
        val action =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
          else Settings.ACTION_WIRELESS_SETTINGS
        openSettingsScreen(context, action, "لوحة الإنترنت والشبكة")
      }
      DeviceActionType.OPEN_VOLUME_PANEL -> {
        val action =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME
          else Settings.ACTION_SOUND_SETTINGS
        openSettingsScreen(context, action, "لوحة تحكم الصوت")
      }
      DeviceActionType.OPEN_BLUETOOTH_SETTINGS ->
        openSettingsScreen(context, Settings.ACTION_BLUETOOTH_SETTINGS, "إعدادات البلوتوث")
      DeviceActionType.OPEN_DISPLAY_SETTINGS ->
        openSettingsScreen(context, Settings.ACTION_DISPLAY_SETTINGS, "إعدادات الشاشة والسطوع")
      DeviceActionType.OPEN_BATTERY_SETTINGS ->
        openSettingsScreen(context, Settings.ACTION_BATTERY_SAVER_SETTINGS, "إعدادات البطارية")
      DeviceActionType.OPEN_LOCATION_SETTINGS ->
        openSettingsScreen(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS, "إعدادات الموقع")
      DeviceActionType.OPEN_PLAY_PROTECT -> openGooglePlayProtect(context)
      DeviceActionType.DIAL_NUMBER -> openDialer(context, cleanParam)
      DeviceActionType.OPEN_MAPS -> openMapsSearch(context, cleanParam.ifBlank { fallbackTitle })
      DeviceActionType.WEB_SEARCH,
      DeviceActionType.NONE -> openWebSearch(context, cleanParam.ifBlank { fallbackTitle })
    }
  }

  fun vibrateShort(context: Context) {
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator?.vibrate(
          VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE)
        )
      } else {
        @Suppress("DEPRECATION")
        val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          v?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION") v?.vibrate(45)
        }
      }
    } catch (_: Exception) {
      // ignore if vibrator unavailable
    }
  }
}
