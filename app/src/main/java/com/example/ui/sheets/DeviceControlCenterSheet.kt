package com.example.ui.sheets

import android.app.Activity
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.actions.CalendarEventSummary
import com.example.actions.DeviceControlManager
import com.example.actions.GmailAndActionExecutor
import com.example.actions.GoogleWorkspaceOutcome
import com.example.ui.components.BadgePill
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceControlCenterSheet(
  upcomingEvents: List<CalendarEventSummary>,
  onRefreshEvents: (Activity?, String?) -> Unit,
  onLogControlAction: (String, String) -> Unit,
  onShowFeedback: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val activity = context as? Activity
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var telemetry by remember { mutableStateOf(DeviceControlManager.inspectDeviceStatus(context)) }
  var torchOn by remember { mutableStateOf(false) }
  var mediaVol by remember(telemetry.mediaVolumePercent) {
    mutableFloatStateOf(telemetry.mediaVolumePercent.toFloat())
  }
  var ringVol by remember(telemetry.ringVolumePercent) {
    mutableFloatStateOf(telemetry.ringVolumePercent.toFloat())
  }
  var googleGranted by remember { mutableStateOf(false) }

  val permissionsLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
      telemetry = DeviceControlManager.inspectDeviceStatus(context)
      onRefreshEvents(activity, null)
      val grantedCount = telemetry.permissions.count { it.isGranted }
      onShowFeedback("تم تحديث الأذونات: $grantedCount من ${telemetry.permissions.size} مفعّلة")
    }

  val googleConsentLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
      val token = GmailAndActionExecutor.extractAccessTokenFromResult(context, result.data)
      if (!token.isNullOrBlank()) {
        googleGranted = true
        onRefreshEvents(activity, token)
        onShowFeedback("تم تفعيل أذونات Google (Gmail والتقويم وجهات الاتصال) بنجاح")
        onLogControlAction("تفعيل أذونات Google", "تم ربط Gmail وتقويم Google وجهات الاتصال.")
      } else {
        onShowFeedback("لم تكتمل الموافقة على صلاحيات Google.")
      }
    }

  LaunchedEffect(Unit) {
    telemetry = DeviceControlManager.inspectDeviceStatus(context)
    onRefreshEvents(activity, null)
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
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(text = "التحكم بالجهاز والأمان", style = MaterialTheme.typography.headlineSmall)
        }
        BadgePill(
          text =
            "${telemetry.permissions.count { it.isGranted }}/${telemetry.permissions.size} إذن",
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }

      // 1. Hardware & Quick Controls
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text("التحكم الفوري بالجهاز", style = MaterialTheme.typography.titleMedium)

          if (telemetry.hasFlashlight) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Rounded.FlashlightOn, contentDescription = null)
                Text("الكشاف", style = MaterialTheme.typography.bodyLarge)
              }
              Switch(
                checked = torchOn,
                onCheckedChange = { enable ->
                  val res = DeviceControlManager.setTorch(context, enable)
                  if (res.success) {
                    torchOn = enable
                    onLogControlAction("التحكم بالكشاف", res.messageAr)
                  }
                  onShowFeedback(res.messageAr)
                },
                modifier = Modifier.testTag("torch_switch"),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null)
                Text("وضع التركيز (عدم الإزعاج)", style = MaterialTheme.typography.bodyLarge)
              }
              if (!telemetry.isDndAccessGranted) {
                Text(
                  text = "يتطلب تفعيل صلاحية عدم الإزعاج من النظام",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
              }
            }
            Switch(
              checked = telemetry.isDndActive,
              onCheckedChange = { enable ->
                val res = DeviceControlManager.setDoNotDisturb(context, enable)
                telemetry = DeviceControlManager.inspectDeviceStatus(context)
                if (res.success) {
                  onLogControlAction("وضع التركيز", res.messageAr)
                }
                onShowFeedback(res.messageAr)
              },
              modifier = Modifier.testTag("dnd_switch"),
            )
          }

          // Media & Ring Volume Sliders
          Column {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("صوت الوسائط", style = MaterialTheme.typography.bodyMedium)
              }
              Text("${mediaVol.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
              value = mediaVol,
              onValueChange = { mediaVol = it },
              onValueChangeFinished = {
                DeviceControlManager.setMediaVolumePercent(context, mediaVol.roundToInt())
              },
              valueRange = 0f..100f,
            )
          }

          Column {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("صوت الرنين (${telemetry.ringerModeLabel})", style = MaterialTheme.typography.bodyMedium)
              Text("${ringVol.roundToInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            Slider(
              value = ringVol,
              onValueChange = { ringVol = it },
              onValueChangeFinished = {
                val res = DeviceControlManager.setRingVolumePercent(context, ringVol.roundToInt())
                if (!res.success) onShowFeedback(res.messageAr)
              },
              valueRange = 0f..100f,
            )
          }

          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AssistChip(
              onClick = {
                val res = DeviceControlManager.startTimer(context, 25, "جلسة تركيز مُنجز")
                onShowFeedback(res.messageAr)
              },
              leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("مؤقت 25 د") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
            AssistChip(
              onClick = {
                val res = DeviceControlManager.setAlarm(context, 7, 30, "منبه الصباح")
                onShowFeedback(res.messageAr)
              },
              leadingIcon = { Icon(Icons.Rounded.Alarm, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("منبه 7:30") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
            AssistChip(
              onClick = {
                val res =
                  DeviceControlManager.sendFocusNotification(
                    context,
                    "تذكير من مُنجز",
                    "الوكيل جاهز لمساعدتك في إنجاز أهم مهمة الآن.",
                  )
                onShowFeedback(res.messageAr)
              },
              leadingIcon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("اختبار تنبيه") },
              modifier = Modifier.heightIn(min = 48.dp),
            )
          }
        }
      }

      // 2. System Settings Quick Panels
      Text("لوحات التحكم بالنظام", style = MaterialTheme.typography.titleMedium)
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        val wifiAction =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
          else Settings.ACTION_WIFI_SETTINGS
        val netAction =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
          else Settings.ACTION_WIRELESS_SETTINGS

        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(context, wifiAction, "الواي فاي")
          },
          leadingIcon = { Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (telemetry.isWifiConnected) "واي فاي (متصل)" else "واي فاي") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(context, netAction, "الشبكة والبيانات")
          },
          leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("الإنترنت") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(
              context,
              Settings.ACTION_BLUETOOTH_SETTINGS,
              "البلوتوث",
            )
          },
          leadingIcon = { Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = {
            val suffix =
              when (telemetry.isBluetoothEnabled) {
                true -> " (مفعل)"
                false -> " (مطفأ)"
                null -> ""
              }
            Text("البلوتوث$suffix")
          },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(
              context,
              Settings.ACTION_DISPLAY_SETTINGS,
              "الشاشة والسطوع",
            )
          },
          leadingIcon = { Icon(Icons.Rounded.Brightness6, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("الشاشة") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(
              context,
              Settings.ACTION_BATTERY_SAVER_SETTINGS,
              "البطارية",
            )
          },
          leadingIcon = { Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("البطارية") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
        AssistChip(
          onClick = {
            DeviceControlManager.openSettingsScreen(
              context,
              Settings.ACTION_LOCATION_SOURCE_SETTINGS,
              "الموقع GPS",
            )
          },
          leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text("الموقع") },
          modifier = Modifier.heightIn(min = 48.dp),
        )
      }

      HorizontalDivider()

      // 3. Google Defender (Play Protect) & Security Audit
      Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Shield,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Text("جوجل ديفندر وأمان الجهاز (Play Protect)", style = MaterialTheme.typography.titleMedium)
          }

          Text(
            text =
              "• قفل الشاشة الأمني: ${if (telemetry.isDeviceSecureLockEnabled) "محمي بكلمة مرور/بصمة ✓" else "غير مفعّل ⚠️"}\n" +
                "• وضع تصحيح USB: ${if (telemetry.isDeveloperAdbEnabled) "مفعّل" else "مغلق (آمن ✓)"}\n" +
                "• صلاحية عدم الإزعاج: ${if (telemetry.isDndAccessGranted) "مفعّلة ✓" else "تحتاج تفعيل"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
          )

          Button(
            onClick = {
              val res = DeviceControlManager.openGooglePlayProtect(context)
              onShowFeedback(res.messageAr)
              onLogControlAction("فحص الأمان", res.messageAr)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("open_play_protect_button"),
            shape = RoundedCornerShape(14.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
              ),
          ) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("فتح فحص جوجل ديفندر (Google Play Protect)")
          }
        }
      }

      // 4. Calendar Preview (Google + Device)
      Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
              Text("مواعيد التقويم القادمة", style = MaterialTheme.typography.titleMedium)
            }
            OutlinedButton(
              onClick = { onRefreshEvents(activity, null) },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("تحديث")
            }
          }

          if (upcomingEvents.isEmpty()) {
            Text(
              text = "لا توجد مواعيد معروضة حالياً — فعّل أذونات التقويم أو Google أدناه لقراءتها.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            upcomingEvents.take(5).forEach { ev ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(ev.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                  text = "${ev.startTimeLabel} (${ev.source})",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      HorizontalDivider()

      // 5. Unified Group Permissions & Google Workspace Consent
      Text("جميع أذونات المجموعة وخدمات Google", style = MaterialTheme.typography.titleMedium)

      telemetry.permissions.forEach { item ->
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(item.titleAr, style = MaterialTheme.typography.titleSmall)
              Text(
                item.descriptionAr,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = if (item.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Security,
              contentDescription = if (item.isGranted) "مفعّل" else "غير مفعّل",
              tint =
                if (item.isGranted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Button(
        onClick = {
          permissionsLauncher.launch(DeviceControlManager.getAllRuntimePermissions())
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("grant_all_device_permissions"),
        shape = RoundedCornerShape(16.dp),
      ) {
        Text("تفعيل جميع أذونات الجهاز دفعة واحدة", style = MaterialTheme.typography.labelLarge)
      }

      FilledTonalButton(
        onClick = {
          if (activity != null) {
            scope.launch {
              when (val res = GmailAndActionExecutor.requestAllGoogleConsent(activity)) {
                is GoogleWorkspaceOutcome.NeedsConsent -> {
                  googleConsentLauncher.launch(
                    IntentSenderRequest.Builder(res.pendingIntent.intentSender).build()
                  )
                }
                is GoogleWorkspaceOutcome.Success -> {
                  googleGranted = true
                  onRefreshEvents(activity, res.data)
                  onShowFeedback("أذونات Google (Gmail + التقويم + جهات الاتصال) مفعّلة بالكامل ✓")
                }
                is GoogleWorkspaceOutcome.Error -> onShowFeedback(res.message)
              }
            }
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("grant_all_google_oauth"),
        shape = RoundedCornerShape(16.dp),
      ) {
        Text(
          text =
            if (googleGranted) "تم ربط جميع صلاحيات Google ✓"
            else "تفعيل صلاحيات Google الشاملة (Gmail + التقويم + جهات الاتصال)",
          style = MaterialTheme.typography.labelLarge,
        )
      }

      if (!telemetry.isDndAccessGranted) {
        OutlinedButton(
          onClick = { DeviceControlManager.openDndAccessSettings(context) },
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text("منح صلاحية التحكم في عدم الإزعاج")
        }
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
