package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MunjizRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(
    context: Context
  ) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")
  }

  fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
    val path = "users/$userId/tasks"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("tasks")
        .orderBy("scheduleOrder", Query.Direction.ASCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            TaskItem::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeActivityLogs(userId: String): Flow<List<ActivityLog>> = flow {
    val path = "users/$userId/activity_logs"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("activity_logs")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(50)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            ActivityLog::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeAssistantMessages(userId: String): Flow<List<AssistantMessage>> = flow {
    val path = "users/$userId/assistant_messages"
    emitAll(
      db.collection("users")
        .document(userId)
        .collection("assistant_messages")
        .orderBy("createdAt", Query.Direction.ASCENDING)
        .limit(80)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            AssistantMessage::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun addTask(userId: String, task: TaskItem): Result<String> {
    var docPath = "users/$userId/tasks"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية الكتابة." }
      val docRef = db.collection("users").document(uid).collection("tasks").document()
      docPath = docRef.path
      val payload = buildTaskCreatePayload(uid, task)
      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun addTasksBatch(userId: String, tasks: List<TaskItem>): Result<Int> {
    val path = "users/$userId/tasks"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية الكتابة." }
      if (tasks.isEmpty()) return Result.success(0)
      val batch = db.batch()
      val collection = db.collection("users").document(uid).collection("tasks")
      tasks.forEachIndexed { idx, item ->
        val docRef = collection.document()
        val normalized = item.copy(scheduleOrder = item.scheduleOrder.takeIf { it > 0 } ?: idx.toLong())
        batch.set(docRef, buildTaskCreatePayload(uid, normalized))
      }
      batch.commit().await()
      Result.success(tasks.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateTaskStatus(userId: String, taskId: String, newStatus: TaskStatus): Result<Unit> {
    var docPath = "users/$userId/tasks/$taskId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية التحديث." }
      require(taskId.isNotBlank()) { "معرف المهمة غير صالح" }
      val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
      docPath = docRef.path
      val updates = mutableMapOf<String, Any?>(
        "status" to newStatus.name,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (newStatus == TaskStatus.COMPLETED) {
        updates["completedAt"] = FieldValue.serverTimestamp()
      } else {
        updates["completedAt"] = null
      }
      docRef.update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun saveAgentWorkspace(
    userId: String,
    taskId: String,
    steps: List<String>,
    draftType: String,
    draftContent: String,
    actionChannel: ActionChannel = ActionChannel.GENERAL,
    recipient: String = "",
    subject: String = "",
    deviceActionType: DeviceActionType = DeviceActionType.NONE,
    deviceActionParam: String = "",
    status: TaskStatus = TaskStatus.IN_PROGRESS,
  ): Result<Unit> {
    var docPath = "users/$userId/tasks/$taskId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية التحديث." }
      require(taskId.isNotBlank()) { "معرف المهمة غير صالح" }
      val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
      docPath = docRef.path
      val cleanSteps = steps.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(20)
      docRef
        .update(
          mapOf(
            "agentSteps" to cleanSteps,
            "agentDraftType" to draftType.trim().take(60),
            "agentDraft" to draftContent.trim().take(8000),
            "actionChannel" to actionChannel.name,
            "recipient" to recipient.trim().take(200),
            "subject" to subject.trim().take(200),
            "deviceActionType" to deviceActionType.name,
            "deviceActionParam" to deviceActionParam.trim().take(200),
            "status" to status.name,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun applySmartReschedule(
    userId: String,
    orderedTaskIds: List<String>,
    deferredTaskIds: List<String>,
  ): Result<Unit> {
    val path = "users/$userId/tasks"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية التحديث." }
      val collection = db.collection("users").document(uid).collection("tasks")
      val batch = db.batch()
      orderedTaskIds.forEachIndexed { index, taskId ->
        if (taskId.isNotBlank()) {
          val isDeferred = deferredTaskIds.contains(taskId)
          val updates = mutableMapOf<String, Any>(
            "scheduleOrder" to index.toLong(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
          if (isDeferred) {
            updates["status"] = TaskStatus.DEFERRED.name
            updates["category"] = TaskCategory.DEFERRED.name
          } else {
            updates["status"] = TaskStatus.PENDING.name
          }
          batch.update(collection.document(taskId), updates)
        }
      }
      deferredTaskIds.filter { !orderedTaskIds.contains(it) && it.isNotBlank() }.forEachIndexed {
        offset,
        taskId ->
        batch.update(
          collection.document(taskId),
          mapOf(
            "status" to TaskStatus.DEFERRED.name,
            "category" to TaskCategory.DEFERRED.name,
            "scheduleOrder" to (orderedTaskIds.size + offset).toLong(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
    var docPath = "users/$userId/tasks/$taskId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية الحذف." }
      require(taskId.isNotBlank()) { "معرف المهمة غير صالح" }
      val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun addActivityLog(
    userId: String,
    actor: LogActor,
    actionType: LogActionType,
    title: String,
    summary: String,
  ): Result<Unit> {
    var docPath = "users/$userId/activity_logs"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية الكتابة." }
      val docRef = db.collection("users").document(uid).collection("activity_logs").document()
      docPath = docRef.path
      val payload =
        mapOf(
          "userId" to uid,
          "actor" to actor.name,
          "actionType" to actionType.name,
          "title" to title.trim().ifBlank { "نشاط جديد" }.take(200),
          "summary" to summary.trim().take(1000),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun addAssistantMessage(
    userId: String,
    role: String,
    text: String,
  ): Result<Unit> {
    var docPath = "users/$userId/assistant_messages"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي؛ رُفضت عملية الكتابة." }
      val safeRole = if (role == "USER") "USER" else "ASSISTANT"
      val cleanText = text.trim().ifBlank { "..." }.take(8000)
      val docRef = db.collection("users").document(uid).collection("assistant_messages").document()
      docPath = docRef.path
      val payload =
        mapOf(
          "userId" to uid,
          "role" to safeRole,
          "text" to cleanText,
          "createdAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun clearAssistantMessages(userId: String, messageIds: List<String>): Result<Unit> {
    val path = "users/$userId/assistant_messages"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "تبدّل المستخدم الحالي." }
      if (messageIds.isEmpty()) return Result.success(Unit)
      val collection = db.collection("users").document(uid).collection("assistant_messages")
      val batch = db.batch()
      messageIds.filter { it.isNotBlank() }.forEach { id -> batch.delete(collection.document(id)) }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun buildTaskCreatePayload(uid: String, task: TaskItem): Map<String, Any> {
    val cleanTitle = task.title.trim().ifBlank { "مهمة جديدة" }.take(200)
    val cleanDetails = task.details.trim().take(1000)
    val cleanCategory = TaskCategory.safeValueOf(task.category).name
    val cleanEnergy = EnergyLevel.safeValueOf(task.energyRequired).name
    val cleanMinutes = task.estimatedMinutes.coerceIn(1L, 480L)
    val cleanFirstStep = task.firstStep.trim().take(400)
    val cleanStatus = TaskStatus.safeValueOf(task.status).name
    val cleanSteps = task.agentSteps.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(20)
    val cleanDraft = task.agentDraft.trim().take(8000)
    val cleanDraftType = task.agentDraftType.trim().take(60)
    val cleanChannel = ActionChannel.safeValueOf(task.actionChannel).name
    val cleanRecipient = task.recipient.trim().take(200)
    val cleanSubject = task.subject.trim().take(200)
    val cleanDeviceAction = DeviceActionType.safeValueOf(task.deviceActionType).name
    val cleanDeviceParam = task.deviceActionParam.trim().take(200)
    val cleanOrder = task.scheduleOrder.coerceIn(0L, 100000L)

    return mapOf(
      "userId" to uid,
      "title" to cleanTitle,
      "details" to cleanDetails,
      "category" to cleanCategory,
      "energyRequired" to cleanEnergy,
      "estimatedMinutes" to cleanMinutes,
      "firstStep" to cleanFirstStep,
      "status" to cleanStatus,
      "agentSteps" to cleanSteps,
      "agentDraft" to cleanDraft,
      "agentDraftType" to cleanDraftType,
      "actionChannel" to cleanChannel,
      "recipient" to cleanRecipient,
      "subject" to cleanSubject,
      "deviceActionType" to cleanDeviceAction,
      "deviceActionParam" to cleanDeviceParam,
      "scheduleOrder" to cleanOrder,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }
}
