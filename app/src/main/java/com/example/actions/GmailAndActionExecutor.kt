package com.example.actions

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.util.Base64
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

sealed interface GmailSendOutcome {
  data object Sent : GmailSendOutcome
  data class NeedsConsent(val pendingIntent: PendingIntent) : GmailSendOutcome
  data class Error(val message: String) : GmailSendOutcome
}

sealed interface GoogleWorkspaceOutcome<out T> {
  data class Success<T>(val data: T) : GoogleWorkspaceOutcome<T>
  data class NeedsConsent(val pendingIntent: PendingIntent) : GoogleWorkspaceOutcome<Nothing>
  data class Error(val message: String) : GoogleWorkspaceOutcome<Nothing>
}

data class ContactMatch(
  val name: String,
  val email: String = "",
  val phone: String = "",
  val source: String = "الجهاز",
)

data class CalendarEventSummary(
  val title: String,
  val startTimeLabel: String,
  val source: String,
)

object GmailAndActionExecutor {
  private const val TAG = "GoogleWorkspaceExec"
  const val SCOPE_GMAIL_SEND = "https://www.googleapis.com/auth/gmail.send"
  const val SCOPE_CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
  const val SCOPE_CALENDAR_READ = "https://www.googleapis.com/auth/calendar.readonly"
  const val SCOPE_CONTACTS_READ = "https://www.googleapis.com/auth/contacts.readonly"

  private const val GMAIL_SEND_URL =
    "https://gmail.googleapis.com/gmail/v1/users/me/messages/send"
  private const val GOOGLE_CALENDAR_EVENTS_URL =
    "https://www.googleapis.com/calendar/v3/calendars/primary/events"

  private val httpClient by lazy { OkHttpClient() }

  fun allGoogleScopes(): List<Scope> =
    listOf(
      Scope(SCOPE_GMAIL_SEND),
      Scope(SCOPE_CALENDAR_EVENTS),
      Scope(SCOPE_CALENDAR_READ),
      Scope(SCOPE_CONTACTS_READ),
    )

  suspend fun requestAllGoogleConsent(activity: Activity): GoogleWorkspaceOutcome<String> {
    return try {
      val request = AuthorizationRequest.builder().setRequestedScopes(allGoogleScopes()).build()
      val authResult = Identity.getAuthorizationClient(activity).authorize(request).await()
      if (authResult.hasResolution()) {
        val pending = authResult.pendingIntent
        if (pending != null) {
          return GoogleWorkspaceOutcome.NeedsConsent(pending)
        }
      }
      val token = authResult.accessToken
      if (token.isNullOrBlank()) {
        GoogleWorkspaceOutcome.Error("تعذر تفعيل أذونات Google.")
      } else {
        GoogleWorkspaceOutcome.Success(token)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Google OAuth consent failed", e)
      GoogleWorkspaceOutcome.Error(e.localizedMessage ?: "تعذر تفويض حساب Google.")
    }
  }

  suspend fun authorizeAndSendEmail(
    activity: Activity,
    toEmail: String,
    subject: String,
    body: String,
    existingAccessToken: String? = null,
  ): GmailSendOutcome {
    val cleanTo = toEmail.trim()
    if (cleanTo.isEmpty() || !cleanTo.contains("@")) {
      return GmailSendOutcome.Error("يرجى إدخال بريد إلكتروني صحيح للمستلم.")
    }
    return try {
      val token =
        if (!existingAccessToken.isNullOrBlank()) {
          existingAccessToken
        } else {
          val request =
            AuthorizationRequest.builder()
              .setRequestedScopes(listOf(Scope(SCOPE_GMAIL_SEND)))
              .build()
          val authResult =
            Identity.getAuthorizationClient(activity).authorize(request).await()
          if (authResult.hasResolution()) {
            val pending = authResult.pendingIntent
            if (pending != null) {
              return GmailSendOutcome.NeedsConsent(pending)
            }
          }
          authResult.accessToken
            ?: return GmailSendOutcome.Error("تعذر الحصول على تصريح الإرسال عبر Gmail.")
        }

      sendRawMimeViaGmailApi(
        accessToken = token,
        toEmail = cleanTo,
        subject = subject.trim().ifBlank { "رسالة من منجز" },
        body = body.trim(),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Gmail send failed", e)
      GmailSendOutcome.Error(e.localizedMessage ?: "تعذر إرسال البريد الإلكتروني.")
    }
  }

  suspend fun authorizeAndCreateGoogleCalendarEvent(
    activity: Activity,
    title: String,
    description: String,
    durationMinutes: Long = 30L,
    existingAccessToken: String? = null,
  ): GoogleWorkspaceOutcome<String> {
    return try {
      val token =
        if (!existingAccessToken.isNullOrBlank()) {
          existingAccessToken
        } else {
          val request =
            AuthorizationRequest.builder()
              .setRequestedScopes(listOf(Scope(SCOPE_CALENDAR_EVENTS)))
              .build()
          val authResult = Identity.getAuthorizationClient(activity).authorize(request).await()
          if (authResult.hasResolution()) {
            val pending = authResult.pendingIntent
            if (pending != null) {
              return GoogleWorkspaceOutcome.NeedsConsent(pending)
            }
          }
          authResult.accessToken
            ?: return GoogleWorkspaceOutcome.Error("تعذر الحصول على صلاحية تقويم Google.")
        }

      withContext(Dispatchers.IO) {
        val startMillis = System.currentTimeMillis() + 60 * 60 * 1000L
        val endMillis = startMillis + (durationMinutes.coerceIn(10L, 480L) * 60 * 1000L)
        val isoFormat =
          SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
          }
        val payload =
          JSONObject().apply {
            put("summary", title.ifBlank { "موعد من مُنجز" })
            put("description", description)
            put(
              "start",
              JSONObject().apply { put("dateTime", isoFormat.format(Date(startMillis))) },
            )
            put(
              "end",
              JSONObject().apply { put("dateTime", isoFormat.format(Date(endMillis))) },
            )
          }
        val body =
          payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val req =
          Request.Builder()
            .url(GOOGLE_CALENDAR_EVENTS_URL)
            .addHeader("Authorization", "Bearer $token")
            .post(body)
            .build()

        httpClient.newCall(req).execute().use { res ->
          if (res.isSuccessful) {
            GoogleWorkspaceOutcome.Success("تمت إضافة الموعد إلى تقويم Google بنجاح")
          } else {
            val err = res.body?.string().orEmpty()
            Log.e(TAG, "Google Calendar create error ${res.code}: $err")
            GoogleWorkspaceOutcome.Error(
              "تعذر إضافة الموعد لتقويم Google (${res.code}). يمكنك إضافته عبر تقويم الجهاز."
            )
          }
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Google Calendar insert failed", e)
      GoogleWorkspaceOutcome.Error(e.localizedMessage ?: "تعذر الاتصال بتقويم Google.")
    }
  }

  suspend fun fetchUpcomingGoogleEvents(
    activity: Activity,
    existingAccessToken: String? = null,
  ): GoogleWorkspaceOutcome<List<CalendarEventSummary>> {
    return try {
      val token =
        if (!existingAccessToken.isNullOrBlank()) {
          existingAccessToken
        } else {
          val request =
            AuthorizationRequest.builder()
              .setRequestedScopes(listOf(Scope(SCOPE_CALENDAR_READ)))
              .build()
          val authResult = Identity.getAuthorizationClient(activity).authorize(request).await()
          if (authResult.hasResolution()) {
            val pending = authResult.pendingIntent
            if (pending != null) {
              return GoogleWorkspaceOutcome.NeedsConsent(pending)
            }
          }
          authResult.accessToken
            ?: return GoogleWorkspaceOutcome.Error("تعذر الحصول على صلاحية قراءة تقويم Google.")
        }

      withContext(Dispatchers.IO) {
        val isoFormat =
          SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
          }
        val timeMin = Uri.encode(isoFormat.format(Date()))
        val url =
          "$GOOGLE_CALENDAR_EVENTS_URL?timeMin=$timeMin&singleEvents=true&orderBy=startTime&maxResults=8"
        val req =
          Request.Builder().url(url).addHeader("Authorization", "Bearer $token").get().build()

        httpClient.newCall(req).execute().use { res ->
          if (!res.isSuccessful) {
            return@withContext GoogleWorkspaceOutcome.Error("تعذر قراءة تقويم Google (${res.code}).")
          }
          val root = JSONObject(res.body?.string().orEmpty())
          val items = root.optJSONArray("items")
          val events =
            if (items != null) {
              (0 until items.length()).mapNotNull { i ->
                val obj = items.optJSONObject(i) ?: return@mapNotNull null
                val summary = obj.optString("summary").trim().ifBlank { "موعد بدون عنوان" }
                val startObj = obj.optJSONObject("start")
                val rawStart =
                  startObj?.optString("dateTime")?.ifBlank { startObj.optString("date") }.orEmpty()
                CalendarEventSummary(
                  title = summary,
                  startTimeLabel = rawStart.take(16).replace("T", " "),
                  source = "تقويم Google",
                )
              }
            } else {
              emptyList()
            }
          GoogleWorkspaceOutcome.Success(events)
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Fetch Google events failed", e)
      GoogleWorkspaceOutcome.Error(e.localizedMessage ?: "تعذر قراءة مواعيد Google.")
    }
  }

  suspend fun loadQuickContacts(
    context: Context,
    query: String = "",
  ): List<ContactMatch> =
    withContext(Dispatchers.IO) {
      if (!DeviceControlManager.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
        return@withContext emptyList()
      }
      val results = linkedMapOf<String, ContactMatch>()
      val cleanQuery = query.trim().lowercase(Locale.getDefault())

      // 1. Emails
      try {
        context.contentResolver
          .query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI,
            arrayOf(
              ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY,
              ContactsContract.CommonDataKinds.Email.ADDRESS,
            ),
            null,
            null,
            ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY + " ASC",
          )
          ?.use { cursor ->
            val nameIdx =
              cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.DISPLAY_NAME_PRIMARY)
            val addrIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Email.ADDRESS)
            while (cursor.moveToNext() && results.size < 20) {
              val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
              val email = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
              if (
                email.isNotBlank() &&
                  (cleanQuery.isEmpty() ||
                    name.lowercase(Locale.getDefault()).contains(cleanQuery) ||
                    email.lowercase(Locale.getDefault()).contains(cleanQuery))
              ) {
                val key = name.ifBlank { email }
                val existing = results[key]
                results[key] =
                  existing?.copy(email = email)
                    ?: ContactMatch(name = key, email = email, source = "جهات الاتصال")
              }
            }
          }
      } catch (e: Exception) {
        Log.w(TAG, "Reading email contacts failed", e)
      }

      // 2. Phone numbers
      try {
        context.contentResolver
          .query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
              ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
              ContactsContract.CommonDataKinds.Phone.NUMBER,
            ),
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY + " ASC",
          )
          ?.use { cursor ->
            val nameIdx =
              cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && results.size < 25) {
              val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
              val phone = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
              if (
                phone.isNotBlank() &&
                  (cleanQuery.isEmpty() ||
                    name.lowercase(Locale.getDefault()).contains(cleanQuery) ||
                    phone.contains(cleanQuery))
              ) {
                val key = name.ifBlank { phone }
                val existing = results[key]
                results[key] =
                  existing?.copy(phone = phone)
                    ?: ContactMatch(name = key, phone = phone, source = "جهات الاتصال")
              }
            }
          }
      } catch (e: Exception) {
        Log.w(TAG, "Reading phone contacts failed", e)
      }

      results.values.toList()
    }

  suspend fun readUpcomingDeviceEvents(context: Context): List<CalendarEventSummary> =
    withContext(Dispatchers.IO) {
      if (!DeviceControlManager.hasPermission(context, Manifest.permission.READ_CALENDAR)) {
        return@withContext emptyList()
      }
      val list = mutableListOf<CalendarEventSummary>()
      val now = System.currentTimeMillis()
      val formatter = SimpleDateFormat("MM/dd HH:mm", Locale.getDefault())
      try {
        context.contentResolver
          .query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(
              CalendarContract.Events.TITLE,
              CalendarContract.Events.DTSTART,
            ),
            "${CalendarContract.Events.DTSTART} >= ?",
            arrayOf(now.toString()),
            "${CalendarContract.Events.DTSTART} ASC",
          )
          ?.use { cursor ->
            val titleIdx = cursor.getColumnIndex(CalendarContract.Events.TITLE)
            val startIdx = cursor.getColumnIndex(CalendarContract.Events.DTSTART)
            while (cursor.moveToNext() && list.size < 8) {
              val title =
                if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty().ifBlank { "موعد" }
                else "موعد"
              val start = if (startIdx >= 0) cursor.getLong(startIdx) else now
              list.add(
                CalendarEventSummary(
                  title = title,
                  startTimeLabel = formatter.format(Date(start)),
                  source = "تقويم الجهاز",
                )
              )
            }
          }
      } catch (e: Exception) {
        Log.w(TAG, "Failed to read device calendar events", e)
      }
      list
    }

  suspend fun insertDeviceCalendarEventDirect(
    context: Context,
    title: String,
    description: String,
    durationMinutes: Long = 30L,
  ): Boolean =
    withContext(Dispatchers.IO) {
      if (!DeviceControlManager.hasPermission(context, Manifest.permission.WRITE_CALENDAR)) {
        return@withContext false
      }
      try {
        var calendarId: Long? = null
        context.contentResolver
          .query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY),
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null,
          )
          ?.use { cursor ->
            val idIdx = cursor.getColumnIndex(CalendarContract.Calendars._ID)
            val primaryIdx = cursor.getColumnIndex(CalendarContract.Calendars.IS_PRIMARY)
            while (cursor.moveToNext()) {
              val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
              val isPrimary = if (primaryIdx >= 0) cursor.getInt(primaryIdx) == 1 else false
              if (calendarId == null || isPrimary) {
                calendarId = id
                if (isPrimary) break
              }
            }
          }
        val targetCalId = calendarId ?: return@withContext false
        val startMillis = System.currentTimeMillis() + 60 * 60 * 1000L
        val endMillis = startMillis + (durationMinutes.coerceIn(10L, 480L) * 60 * 1000L)
        val values =
          ContentValues().apply {
            put(CalendarContract.Events.DTSTART, startMillis)
            put(CalendarContract.Events.DTEND, endMillis)
            put(CalendarContract.Events.TITLE, title.ifBlank { "موعد من مُنجز" })
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.CALENDAR_ID, targetCalId)
            put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
          }
        val insertedUri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        insertedUri != null
      } catch (e: Exception) {
        Log.e(TAG, "Direct device calendar insert failed", e)
        false
      }
    }

  fun extractAccessTokenFromResult(context: Context, intent: Intent?): String? {
    return try {
      if (intent == null) return null
      Identity.getAuthorizationClient(context)
        .getAuthorizationResultFromIntent(intent)
        .accessToken
    } catch (e: Exception) {
      Log.e(TAG, "Failed to extract OAuth token from consent result", e)
      null
    }
  }

  private suspend fun sendRawMimeViaGmailApi(
    accessToken: String,
    toEmail: String,
    subject: String,
    body: String,
  ): GmailSendOutcome =
    withContext(Dispatchers.IO) {
      val encodedSubject =
        "=?UTF-8?B?${Base64.encodeToString(subject.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)}?="
      val rawMime =
        buildString {
          append("To: ").append(toEmail).append("\r\n")
          append("Subject: ").append(encodedSubject).append("\r\n")
          append("MIME-Version: 1.0\r\n")
          append("Content-Type: text/plain; charset=UTF-8\r\n")
          append("Content-Transfer-Encoding: 8bit\r\n\r\n")
          append(body)
        }
      val base64UrlRaw =
        Base64.encodeToString(
          rawMime.toByteArray(StandardCharsets.UTF_8),
          Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )

      val jsonPayload = JSONObject().apply { put("raw", base64UrlRaw) }.toString()
      val requestBody = jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType())

      val request =
        Request.Builder()
          .url(GMAIL_SEND_URL)
          .addHeader("Authorization", "Bearer $accessToken")
          .post(requestBody)
          .build()

      httpClient.newCall(request).execute().use { response ->
        if (response.isSuccessful) {
          GmailSendOutcome.Sent
        } else {
          val errorText = response.body?.string().orEmpty()
          Log.e(TAG, "Gmail API error ${response.code}: $errorText")
          GmailSendOutcome.Error(
            "رفض خادم Gmail الإرسال (${response.code}). تأكد من صلاحية الإرسال."
          )
        }
      }
    }

  fun openEmailClient(context: Context, toEmail: String, subject: String, body: String): Boolean {
    return try {
      val uri =
        Uri.parse("mailto:${Uri.encode(toEmail.trim())}")
          .buildUpon()
          .appendQueryParameter("subject", subject)
          .appendQueryParameter("body", body)
          .build()
      val intent = Intent(Intent.ACTION_SENDTO, uri)
      context.startActivity(Intent.createChooser(intent, "إرسال عبر تطبيق البريد"))
      true
    } catch (e: Exception) {
      Log.e(TAG, "Failed to open email client", e)
      false
    }
  }

  fun openSmsMessagesApp(context: Context, recipientPhone: String, body: String): Boolean {
    return try {
      val cleanPhone = recipientPhone.filter { it.isDigit() || it == '+' }
      val uri = Uri.parse("smsto:${Uri.encode(cleanPhone)}")
      val intent =
        Intent(Intent.ACTION_SENDTO, uri).apply {
          putExtra("sms_body", body)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    } catch (e: Exception) {
      Log.e(TAG, "Failed to open SMS app", e)
      false
    }
  }

  fun openMessagingShare(context: Context, recipient: String, body: String): Boolean {
    return try {
      val textToSend = if (recipient.isNotBlank()) "إلى: $recipient\n\n$body" else body
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, textToSend)
        }
      context.startActivity(Intent.createChooser(intent, "إرسال الرسالة عبر"))
      true
    } catch (e: Exception) {
      Log.e(TAG, "Failed to open share sheet", e)
      false
    }
  }

  fun openCalendarEvent(context: Context, title: String, description: String): Boolean {
    return try {
      val intent =
        Intent(Intent.ACTION_INSERT).apply {
          data = CalendarContract.Events.CONTENT_URI
          putExtra(CalendarContract.Events.TITLE, title.ifBlank { "موعد من منجز" })
          putExtra(CalendarContract.Events.DESCRIPTION, description)
        }
      context.startActivity(intent)
      true
    } catch (e: Exception) {
      Log.e(TAG, "Failed to open calendar", e)
      false
    }
  }
}
