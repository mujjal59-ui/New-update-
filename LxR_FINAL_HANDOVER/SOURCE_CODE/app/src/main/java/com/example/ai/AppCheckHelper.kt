package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

enum class AppCheckFailureCategory {
  NONE,
  INVALID_OR_UNREGISTERED_TOKEN,
  PROVIDER_NOT_INSTALLED,
  NETWORK_OR_TIMEOUT,
  MISSING_APP_CONFIG,
}

data class AppCheckDiagnostic(
  val isValid: Boolean,
  val failureCategory: AppCheckFailureCategory,
  val isDebugBuild: Boolean,
  val hasDebugSecretConfigured: Boolean,
  val hasPlayServicesOrGoogleConfig: Boolean,
  val tokenPreview: String = "",
  val technicalDetail: String = "",
  val userMessageBn: String = "",
)

fun configureAppCheck(context: Context, intent: Intent?) {
  try {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(context)
    }

    if (BuildConfig.DEBUG) {
      val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
      if (!debugToken.isNullOrEmpty()) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
          "$DEBUG_STORE_PREFIX$persistenceKey",
          Context.MODE_PRIVATE,
        )
        // Synchronous commit() ensures the debug token is persisted before DebugAppCheckProviderFactory initializes.
        prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
        Log.d(TAG, "App Check debug secret configured successfully.")
      } else {
        Log.w(TAG, "No debug token found in Intent extra.")
      }

      FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
      )
      Log.d(TAG, "DebugAppCheckProviderFactory installed.")
    } else {
      val resId =
        context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
      if (resId != 0) {
        val siteKey = context.getString(resId)
        if (siteKey.isNotBlank()) {
          FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
            RecaptchaAppCheckProviderFactory.getInstance(siteKey)
          )
          Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
        } else {
          Log.e(TAG, "recaptcha_site_key resource string is blank.")
        }
      } else {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
      }
    }
  } catch (e: Exception) {
    Log.e(TAG, "Failed to initialize Firebase App Check", e)
  }
}

fun isAppCheckErrorMessage(message: String?): Boolean {
  val m = message?.lowercase().orEmpty()
  if (m.isBlank()) return false
  // Strictly separate Firebase App Check issues from YouTube OAuth issues
  if (m.contains("youtube") && m.contains("oauth") && !m.contains("app check") && !m.contains("appcheck")) {
    return false
  }
  return m.contains("app check") ||
    m.contains("appcheck") ||
    m.contains("x-firebase-appcheck") ||
    m.contains("attestation") ||
    (m.contains("firebase") && m.contains("token is invalid"))
}

fun classifyAppCheckException(
  error: Throwable?,
  overrideMessage: String? = null,
): AppCheckFailureCategory {
  val msg = (overrideMessage ?: error?.localizedMessage ?: error?.message ?: "").lowercase()
  return when {
    msg.contains("no firebaseapp") || msg.contains("missing") && msg.contains("google") || msg.contains("api_key") ->
      AppCheckFailureCategory.MISSING_APP_CONFIG
    msg.contains("not installed") || msg.contains("no appcheckprovider") || msg.contains("provider") && msg.contains("install") ->
      AppCheckFailureCategory.PROVIDER_NOT_INSTALLED
    msg.contains("invalid") || msg.contains("403") || msg.contains("401") || msg.contains("unregistered") || msg.contains("attestation") || msg.contains("exchange") ->
      AppCheckFailureCategory.INVALID_OR_UNREGISTERED_TOKEN
    msg.contains("timeout") || msg.contains("timed out") || msg.contains("network") || msg.contains("unable to resolve host") ->
      AppCheckFailureCategory.NETWORK_OR_TIMEOUT
    error == null && overrideMessage.isNullOrBlank() -> AppCheckFailureCategory.NONE
    else -> AppCheckFailureCategory.INVALID_OR_UNREGISTERED_TOKEN
  }
}

fun inspectLocalAppCheckState(context: Context): AppCheckDiagnostic {
  val apps = runCatching { FirebaseApp.getApps(context) }.getOrDefault(emptyList())
  val hasApp = apps.isNotEmpty()
  val hasDebugSecret =
    if (hasApp) {
      runCatching {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
          "$DEBUG_STORE_PREFIX$persistenceKey",
          Context.MODE_PRIVATE,
        )
        !prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()
      }.getOrDefault(false)
    } else {
      false
    }

  if (!hasApp) {
    return AppCheckDiagnostic(
      isValid = false,
      failureCategory = AppCheckFailureCategory.MISSING_APP_CONFIG,
      isDebugBuild = BuildConfig.DEBUG,
      hasDebugSecretConfigured = false,
      hasPlayServicesOrGoogleConfig = false,
      technicalDetail = "FirebaseApp not initialized on device.",
      userMessageBn =
        "Firebase App Check কনফিগারেশন (FirebaseApp) সক্রিয় নেই — এটি YouTube চ্যানেল সংযোগ সমস্যা নয়, তাই লোকাল থাম্বনেইল স্টুডিও ব্যবহার করা যাবে।",
    )
  }

  return AppCheckDiagnostic(
    isValid = true,
    failureCategory = AppCheckFailureCategory.NONE,
    isDebugBuild = BuildConfig.DEBUG,
    hasDebugSecretConfigured = hasDebugSecret,
    hasPlayServicesOrGoogleConfig = true,
    technicalDetail =
      if (BuildConfig.DEBUG) "Debug AppCheck ready (secretConfigured=$hasDebugSecret)"
      else "Release AppCheck ready",
    userMessageBn = "Firebase App Check স্থানীয়ভাবে প্রস্তুত আছে।",
  )
}

private fun buildAppCheckFailureMessageBn(category: AppCheckFailureCategory): String =
  when (category) {
    AppCheckFailureCategory.MISSING_APP_CONFIG ->
      "Firebase App Check কনফিগারেশন অনুপস্থিত (YouTube চ্যানেল সংযোগ সমস্যা নয়)। লোকাল স্টুডিও কম্পোজারে থাম্বনেইল তৈরি করতে পারবে।"
    AppCheckFailureCategory.PROVIDER_NOT_INSTALLED ->
      "Firebase App Check প্রোভাইডার ইনস্টল হয়নি (YouTube চ্যানেল সংযোগ সমস্যা নয়)। আবার চেষ্টা করো বা লোকাল স্টুডিও মোড ব্যবহার করো।"
    AppCheckFailureCategory.NETWORK_OR_TIMEOUT ->
      "Firebase App Check টোকেন যাচাই করতে নেটওয়ার্ক টাইমআউট হয়েছে (YouTube চ্যানেল সংযোগ সমস্যা নয়)। লোকাল স্টুডিও কম্পোজার প্রস্তুত আছে।"
    AppCheckFailureCategory.INVALID_OR_UNREGISTERED_TOKEN ->
      "Firebase App Check টোকেন অবৈধ বা Firebase Console-এ নিবন্ধিত নয় (YouTube চ্যানেল সংযোগ সমস্যা নয়)। লোকাল স্টুডিও কম্পোজারে সরাসরি থাম্বনেইল বানাতে পারো।"
    AppCheckFailureCategory.NONE ->
      "Firebase App Check সক্রিয় আছে।"
  }

suspend fun verifyAppCheckTokenOnce(
  context: Context,
  forceRefresh: Boolean = false,
): AppCheckDiagnostic {
  val local = inspectLocalAppCheckState(context)
  if (!local.hasPlayServicesOrGoogleConfig) {
    return local
  }

  suspend fun fetchSingleAttempt(refresh: Boolean): Result<String> {
    return try {
      val tokenResult =
        withTimeoutOrNull(3_000L) {
          FirebaseAppCheck.getInstance().getAppCheckToken(refresh).await()
        }
      val tok = tokenResult?.token.orEmpty()
      if (tok.isNotBlank()) {
        Result.success(tok)
      } else {
        Result.failure(IllegalStateException("App Check token request timed out or returned empty."))
      }
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  var attempt = fetchSingleAttempt(forceRefresh)
  if (attempt.isFailure && !forceRefresh) {
    // Bounded single refresh retry
    attempt = fetchSingleAttempt(true)
  }

  return attempt.fold(
    onSuccess = { tok ->
      val preview = if (tok.length > 12) "${tok.take(6)}...${tok.takeLast(4)}" else tok
      local.copy(
        isValid = true,
        failureCategory = AppCheckFailureCategory.NONE,
        tokenPreview = preview,
        technicalDetail = "Verified Firebase App Check token ($preview)",
        userMessageBn = "Firebase App Check টোকেন সফলভাবে যাচাই হয়েছে।",
      )
    },
    onFailure = { err ->
      val category = classifyAppCheckException(err)
      local.copy(
        isValid = false,
        failureCategory = category,
        technicalDetail = err.localizedMessage ?: err.javaClass.simpleName,
        userMessageBn = buildAppCheckFailureMessageBn(category),
      )
    },
  )
}
