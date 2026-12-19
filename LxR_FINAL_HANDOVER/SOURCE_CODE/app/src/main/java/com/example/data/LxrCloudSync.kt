package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.annotation.Keep
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

private const val TAG_FIRESTORE_ERR = "FirestoreError"
private const val TAG_CLOUD_AUTH = "LxrCloudAuth"

fun handleFirestoreError(
  exception: Exception,
  operationType: OperationType,
  path: String?,
): Nothing {
  val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
  val providerJson = JSONArray()
  currentUser?.providerData?.forEach { info ->
    providerJson.put(
      JSONObject().apply {
        put("providerId", info.providerId)
        put("displayName", info.displayName ?: JSONObject.NULL)
        put("email", info.email ?: JSONObject.NULL)
        put("photoUrl", info.photoUrl?.toString() ?: JSONObject.NULL)
      }
    )
  }
  val errPayload = JSONObject().apply {
    put("error", exception.message ?: exception.toString())
    put("operationType", operationType.value)
    put("path", path ?: JSONObject.NULL)
    put(
      "authInfo",
      JSONObject().apply {
        put("userId", currentUser?.uid ?: JSONObject.NULL)
        put("email", currentUser?.email ?: JSONObject.NULL)
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("providerInfo", providerJson)
      },
    )
  }
  Log.e(TAG_FIRESTORE_ERR, errPayload.toString(), exception)
  throw exception
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val displayName: String = "",
  val email: String? = null,
  val photoUrl: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudMemoryBackup(
  @DocumentId val id: String = "",
  val userId: String = "",
  val category: String = "LONG_TERM_USER",
  val title: String = "",
  val content: String = "",
  val dhakaDate: String = "",
  val monthKey: String = "",
  val confidence: String? = null,
  val versionName: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudYoutubeChannelSync(
  @DocumentId val id: String = "",
  val userId: String = "",
  val channelId: String = "",
  val channelTitle: String = "",
  val accessMode: String = "GOOGLE_SIGNIN_AUTHORIZED",
  val lastReportSummary: String = "",
  val activeAgentsCount: Int? = 0,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class CloudAuthSnapshot(
  val signedIn: Boolean = false,
  val uid: String = "",
  val displayName: String = "",
  val email: String = "",
  val photoUrl: String = "",
)

object LxrCloudAuthManager {
  private tailrec fun Context.findActivity(): Activity? =
    when (this) {
      is Activity -> this
      is ContextWrapper -> baseContext.findActivity()
      else -> null
    }

  fun currentAuthSnapshot(context: Context? = null): CloudAuthSnapshot {
    if (context != null && runCatching { FirebaseApp.getApps(context).isEmpty() }.getOrDefault(false)) {
      return CloudAuthSnapshot()
    }
    val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return CloudAuthSnapshot()
    return CloudAuthSnapshot(
      signedIn = true,
      uid = user.uid,
      displayName = user.displayName.orEmpty().ifBlank { user.email?.substringBefore('@') ?: "LXR Operator" },
      email = user.email.orEmpty(),
      photoUrl = user.photoUrl?.toString().orEmpty(),
    )
  }

  private fun resolveWebClientId(context: Context): String {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId != 0) {
      val v = runCatching { context.getString(resId) }.getOrNull().orEmpty().trim()
      if (v.isNotBlank()) return v
    }
    return ""
  }

  suspend fun attemptAutoSignIn(context: Context): CloudAuthSnapshot {
    val appCtx = context.applicationContext
    if (runCatching { FirebaseApp.getApps(appCtx).isEmpty() }.getOrDefault(true)) {
      return CloudAuthSnapshot()
    }
    Firebase.auth.currentUser?.let { existing ->
      return CloudAuthSnapshot(
        signedIn = true,
        uid = existing.uid,
        displayName = existing.displayName.orEmpty().ifBlank { "LXR Operator" },
        email = existing.email.orEmpty(),
        photoUrl = existing.photoUrl?.toString().orEmpty(),
      )
    }
    val activity = context.findActivity() ?: return CloudAuthSnapshot()
    val clientId = resolveWebClientId(appCtx)
    if (clientId.isBlank()) return CloudAuthSnapshot()

    return try {
      val credentialManager = CredentialManager.create(activity)
      val googleIdOption =
        GetGoogleIdOption.Builder()
          .setFilterByAuthorizedAccounts(true)
          .setServerClientId(clientId)
          .setAutoSelectEnabled(true)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
      val result = credentialManager.getCredential(activity, request)
      val cred = result.credential
      if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val googleIdCred = GoogleIdTokenCredential.createFrom(cred.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
        val authRes = Firebase.auth.signInWithCredential(firebaseCred).await()
        authRes.user?.let { u ->
          LxrCloudSyncRepository(appCtx).ensureUserProfile(u)
          CloudAuthSnapshot(
            signedIn = true,
            uid = u.uid,
            displayName = u.displayName.orEmpty().ifBlank { "LXR Operator" },
            email = u.email.orEmpty(),
            photoUrl = u.photoUrl?.toString().orEmpty(),
          )
        } ?: CloudAuthSnapshot()
      } else {
        CloudAuthSnapshot()
      }
    } catch (_: NoCredentialException) {
      CloudAuthSnapshot()
    } catch (_: GetCredentialCancellationException) {
      CloudAuthSnapshot()
    } catch (e: Exception) {
      Log.d(TAG_CLOUD_AUTH, "Silent sign-in skipped: ${e.message}")
      CloudAuthSnapshot()
    }
  }

  suspend fun signInWithGoogleInteractive(context: Context): Result<CloudAuthSnapshot> {
    val appCtx = context.applicationContext
    if (runCatching { FirebaseApp.getApps(appCtx).isEmpty() }.getOrDefault(true)) {
      return Result.failure(IllegalStateException("Firebase কনফিগারেশন পাওয়া যায়নি।"))
    }
    val activity = context.findActivity()
      ?: return Result.failure(IllegalStateException("Google Sign-In-এর জন্য সক্রিয় স্ক্রিন প্রয়োজন।"))
    val clientId = resolveWebClientId(appCtx)
    if (clientId.isBlank()) {
      return Result.failure(IllegalStateException("Google Sign-In Client কনফিগারেশন অনুপস্থিত।"))
    }
    return try {
      val credentialManager = CredentialManager.create(activity)
      val signInOption =
        GetSignInWithGoogleOption.Builder(serverClientId = clientId)
          .build()
      val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
      val result = credentialManager.getCredential(activity, request)
      val cred = result.credential
      if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val googleIdCred = GoogleIdTokenCredential.createFrom(cred.data)
        val firebaseCred = GoogleAuthProvider.getCredential(googleIdCred.idToken, null)
        val authRes = Firebase.auth.signInWithCredential(firebaseCred).await()
        val u = authRes.user ?: return Result.failure(IllegalStateException("Firebase ব্যবহারকারী পাওয়া যায়নি।"))
        LxrCloudSyncRepository(appCtx).ensureUserProfile(u)
        Result.success(
          CloudAuthSnapshot(
            signedIn = true,
            uid = u.uid,
            displayName = u.displayName.orEmpty().ifBlank { u.email?.substringBefore('@') ?: "LXR Operator" },
            email = u.email.orEmpty(),
            photoUrl = u.photoUrl?.toString().orEmpty(),
          )
        )
      } else {
        Result.failure(IllegalStateException("অপ্রত্যাশিত ক্রেডেনশিয়াল ধরন।"))
      }
    } catch (_: GetCredentialCancellationException) {
      Result.failure(IllegalStateException("বস Google Sign-In বাতিল করেছেন।"))
    } catch (e: GetCredentialException) {
      Result.failure(IllegalStateException("Google Sign-In সম্পন্ন হয়নি: ${e.localizedMessage ?: e.javaClass.simpleName}"))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun signOut(context: Context): Result<Unit> =
    withContext(NonCancellable) {
      runCatching {
        val appCtx = context.applicationContext
        runCatching { CredentialManager.create(appCtx).clearCredentialState(ClearCredentialStateRequest()) }
        if (runCatching { FirebaseApp.getApps(appCtx).isNotEmpty() }.getOrDefault(false)) {
          Firebase.auth.signOut()
        }
      }
    }
}

class LxrCloudSyncRepository(context: Context) {
  private val appContext = context.applicationContext

  private fun firestoreDb(): FirebaseFirestore {
    val dbId = appContext.getString(R.string.firestore_database_id)
    return FirebaseFirestore.getInstance(dbId)
  }

  private fun requireUserId(): String {
    if (runCatching { FirebaseApp.getApps(appContext).isEmpty() }.getOrDefault(true)) {
      throw IllegalStateException("FirebaseApp সক্রিয় নেই।")
    }
    return Firebase.auth.currentUser?.uid
      ?: throw IllegalStateException("ক্লাউড সিঙ্কের জন্য আগে Google Sign-In প্রয়োজন।")
  }

  fun sanitizeDocId(rawId: String): String {
    val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    return cleaned.take(120).ifBlank { "rec_${System.currentTimeMillis()}" }
  }

  fun buildUserProfilePayload(
    uid: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    preserveExistingCreatedAt: Any? = null,
  ): Map<String, Any?> {
    val safeName = displayName.trim().ifBlank { "LXR Operator" }.take(80)
    val payload = hashMapOf<String, Any?>(
      "userId" to uid,
      "displayName" to safeName,
      "createdAt" to (preserveExistingCreatedAt ?: FieldValue.serverTimestamp()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (!email.isNullOrBlank()) payload["email"] = email.trim().take(160)
    if (!photoUrl.isNullOrBlank()) payload["photoUrl"] = photoUrl.trim().take(500)
    return payload
  }

  fun buildMemoryBackupPayload(
    uid: String,
    category: String,
    title: String,
    content: String,
    dhakaDate: String,
    monthKey: String,
    confidence: String? = null,
    versionName: String? = null,
    preserveExistingCreatedAt: Any? = null,
  ): Map<String, Any?> {
    val allowedCategories = setOf(
      "LONG_TERM_USER",
      "CONVERSATION",
      "PROJECT_FEATURE",
      "TASK_HISTORY",
      "DATE_EVENT",
      "TECHNICAL_KNOWLEDGE",
    )
    val allowedConf = setOf("VERIFIED", "RECORDED", "INFERRED", "NOT_FOUND")
    val safeCategory = if (category in allowedCategories) category else "CONVERSATION"
    val safeDhakaDate = dhakaDate.trim().take(20).ifBlank { "1970-01-01" }.padEnd(8, '0').take(20)
    val safeMonthKey = monthKey.trim().take(7).let { if (it.length == 7) it else safeDhakaDate.take(7).padEnd(7, '0') }
    val payload = hashMapOf<String, Any?>(
      "userId" to uid,
      "category" to safeCategory,
      "title" to title.trim().ifBlank { "Memory Entry" }.take(160),
      "content" to content.trim().ifBlank { "-" }.take(12000),
      "dhakaDate" to safeDhakaDate,
      "monthKey" to safeMonthKey,
      "createdAt" to (preserveExistingCreatedAt ?: FieldValue.serverTimestamp()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (!confidence.isNullOrBlank() && confidence in allowedConf) payload["confidence"] = confidence
    if (!versionName.isNullOrBlank()) payload["versionName"] = versionName.trim().take(32)
    return payload
  }

  fun buildYoutubeChannelSyncPayload(
    uid: String,
    channelId: String,
    channelTitle: String,
    accessMode: String,
    lastReportSummary: String,
    activeAgentsCount: Int = 16,
    preserveExistingCreatedAt: Any? = null,
  ): Map<String, Any?> {
    val allowedModes = setOf("PUBLIC_URL_ANALYSIS", "GOOGLE_SIGNIN_AUTHORIZED", "OWNER_OAUTH_AUTHORIZED")
    val safeMode = if (accessMode in allowedModes) accessMode else "GOOGLE_SIGNIN_AUTHORIZED"
    return hashMapOf(
      "userId" to uid,
      "channelId" to sanitizeDocId(channelId),
      "channelTitle" to channelTitle.trim().ifBlank { "YouTube Channel" }.take(160),
      "accessMode" to safeMode,
      "lastReportSummary" to lastReportSummary.trim().take(8000),
      "activeAgentsCount" to activeAgentsCount.coerceIn(0, 16),
      "createdAt" to (preserveExistingCreatedAt ?: FieldValue.serverTimestamp()),
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> =
    try {
      val path = "users/${user.uid}"
      val docRef = firestoreDb().collection("users").document(user.uid)
      val snap = docRef.get().await()
      val existingCreated = snap.getTimestamp("createdAt")
      val payload = buildUserProfilePayload(
        uid = user.uid,
        displayName = user.displayName ?: user.email?.substringBefore('@') ?: "LXR Operator",
        email = user.email,
        photoUrl = user.photoUrl?.toString(),
        preserveExistingCreatedAt = existingCreated,
      )
      if (snap.exists()) {
        docRef.update(payload.filterKeys { it != "createdAt" && it != "userId" }).await()
      } else {
        docRef.set(payload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.WRITE, "users/${user.uid}")
    } catch (e: Exception) {
      Result.failure(e)
    }

  suspend fun backupMemoryRecord(
    docId: String,
    category: String,
    title: String,
    content: String,
    dhakaDate: String,
    monthKey: String,
    confidence: String = "RECORDED",
    versionName: String = "2.60.0",
  ): Result<String> {
    val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
    val safeId = sanitizeDocId(docId)
    val path = "users/$uid/memoryBackups/$safeId"
    return try {
      val docRef = firestoreDb().collection("users").document(uid).collection("memoryBackups").document(safeId)
      val existing = docRef.get().await()
      val payload = buildMemoryBackupPayload(
        uid = uid,
        category = category,
        title = title,
        content = content,
        dhakaDate = dhakaDate,
        monthKey = monthKey,
        confidence = confidence,
        versionName = versionName,
        preserveExistingCreatedAt = existing.getTimestamp("createdAt"),
      )
      if (existing.exists()) {
        docRef.update(payload.filterKeys { it != "createdAt" && it != "userId" }).await()
      } else {
        docRef.set(payload).await()
      }
      Result.success(safeId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.WRITE, path)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun syncYoutubeChannelReport(
    channelId: String,
    channelTitle: String,
    accessMode: String,
    lastReportSummary: String,
    activeAgentsCount: Int = 16,
  ): Result<String> {
    val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
    val safeId = sanitizeDocId(channelId)
    val path = "users/$uid/youtubeChannels/$safeId"
    return try {
      val docRef = firestoreDb().collection("users").document(uid).collection("youtubeChannels").document(safeId)
      val existing = docRef.get().await()
      val payload = buildYoutubeChannelSyncPayload(
        uid = uid,
        channelId = safeId,
        channelTitle = channelTitle,
        accessMode = accessMode,
        lastReportSummary = lastReportSummary,
        activeAgentsCount = activeAgentsCount,
        preserveExistingCreatedAt = existing.getTimestamp("createdAt"),
      )
      if (existing.exists()) {
        docRef.update(payload.filterKeys { it != "createdAt" && it != "userId" }).await()
      } else {
        docRef.set(payload).await()
      }
      Result.success(safeId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: FirebaseFirestoreException) {
      handleFirestoreError(e, OperationType.WRITE, path)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun observeMemoryBackups(uid: String, limit: Long = 50): Flow<List<CloudMemoryBackup>> {
    if (uid.isBlank() || runCatching { FirebaseApp.getApps(appContext).isEmpty() }.getOrDefault(true)) {
      return flowOf(emptyList())
    }
    val path = "users/$uid/memoryBackups"
    val query = firestoreDb().collection("users").document(uid)
      .collection("memoryBackups")
      .orderBy("updatedAt", Query.Direction.DESCENDING)
      .limit(limit)
    return flow {
      try {
        query.snapshots().map { snapshot ->
          snapshot.documents.mapNotNull { doc ->
            doc.toObject(
              CloudMemoryBackup::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
        }.collect { emit(it) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: FirebaseFirestoreException) {
        handleFirestoreError(e, OperationType.LIST, path)
      }
    }
  }

  fun observeYoutubeChannels(uid: String, limit: Long = 10): Flow<List<CloudYoutubeChannelSync>> {
    if (uid.isBlank() || runCatching { FirebaseApp.getApps(appContext).isEmpty() }.getOrDefault(true)) {
      return flowOf(emptyList())
    }
    val path = "users/$uid/youtubeChannels"
    val query = firestoreDb().collection("users").document(uid)
      .collection("youtubeChannels")
      .orderBy("updatedAt", Query.Direction.DESCENDING)
      .limit(limit)
    return flow {
      try {
        query.snapshots().map { snapshot ->
          snapshot.documents.mapNotNull { doc ->
            doc.toObject(
              CloudYoutubeChannelSync::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
          }
        }.collect { emit(it) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: FirebaseFirestoreException) {
        handleFirestoreError(e, OperationType.LIST, path)
      }
    }
  }
}

@Composable
fun LxrGoogleSignInButton(
  label: String = "Google দিয়ে Connect করুন",
  containerColor: Color = Color(0xFF00E676),
  contentColor: Color = Color.Black,
  modifier: Modifier = Modifier,
  onResult: (Result<CloudAuthSnapshot>) -> Unit,
) {
  val ctx = LocalContext.current
  val scope = rememberCoroutineScope()
  var busy by remember { mutableStateOf(false) }

  Button(
    onClick = {
      if (!busy) {
        busy = true
        scope.launch {
          val res = LxrCloudAuthManager.signInWithGoogleInteractive(ctx)
          busy = false
          onResult(res)
        }
      }
    },
    enabled = !busy,
    modifier = modifier.heightIn(min = 48.dp).testTag("lxr_google_signin_btn"),
    colors = ButtonDefaults.buttonColors(containerColor = containerColor, contentColor = contentColor),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      if (busy) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = contentColor)
      } else {
        Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
      }
      Spacer(Modifier.width(6.dp))
      Text(if (busy) "কানেক্ট হচ্ছে…" else label, fontWeight = FontWeight.Bold, fontSize = 12.sp)
    }
  }
}
