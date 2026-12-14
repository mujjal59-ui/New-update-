package com.example.service

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.RiyaState
import com.example.data.Store
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NetworkHealthSnapshot(
  val isOnline: Boolean = false,
  val isValidated: Boolean = false,
  val transportLabel: String = "Checking",
  val updatedAtMs: Long = 0L,
)

object LxrNetworkHealthMonitor {
  private val _snapshot = MutableStateFlow(NetworkHealthSnapshot())
  val snapshot: StateFlow<NetworkHealthSnapshot> = _snapshot.asStateFlow()

  @Volatile private var registeredCallback: ConnectivityManager.NetworkCallback? = null

  fun startMonitoring(context: Context) {
    val appCtx = context.applicationContext
    val cm = runCatching { appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull() ?: return
    refreshNow(appCtx)
    if (registeredCallback != null) return
    val cb =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          refreshNow(appCtx)
        }

        override fun onLost(network: Network) {
          refreshNow(appCtx)
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
          updateFromCaps(caps)
        }
      }
    runCatching {
      cm.registerDefaultNetworkCallback(cb)
      registeredCallback = cb
    }
  }

  fun stopMonitoring(context: Context) {
    val cb = registeredCallback ?: return
    registeredCallback = null
    runCatching {
      val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      cm?.unregisterNetworkCallback(cb)
    }
  }

  fun refreshNow(context: Context): NetworkHealthSnapshot {
    val cm = runCatching { context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()
    val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
    return updateFromCaps(caps)
  }

  private fun updateFromCaps(caps: NetworkCapabilities?): NetworkHealthSnapshot {
    if (caps == null) {
      val snap = NetworkHealthSnapshot(isOnline = false, isValidated = false, transportLabel = "Offline", updatedAtMs = System.currentTimeMillis())
      _snapshot.value = snap
      return snap
    }
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val transport =
      when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        else -> "Network"
      }
    val snap =
      NetworkHealthSnapshot(
        isOnline = hasInternet,
        isValidated = hasInternet && validated,
        transportLabel = transport,
        updatedAtMs = System.currentTimeMillis(),
      )
    _snapshot.value = snap
    return snap
  }

  fun probeDnsAndHttpsReachability(
    host: String = "generativelanguage.googleapis.com",
    port: Int = 443,
    timeoutMs: Int = 2500,
  ): Pair<Boolean, Long> {
    val startMs = System.currentTimeMillis()
    return runCatching {
      val addr = java.net.InetAddress.getByName(host)
      java.net.Socket().use { sock ->
        sock.connect(java.net.InetSocketAddress(addr, port), timeoutMs)
      }
      val lat = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
      true to lat
    }.getOrDefault(false to -1L)
  }

  fun currentStatusBn(context: Context): String {
    val snap = refreshNow(context)
    return when {
      snap.isValidated -> "অনলাইন ও যাচাইকৃত (${snap.transportLabel}) ✓"
      snap.isOnline -> "সংযুক্ত (${snap.transportLabel}, ইন্টারনেট যাচাই চলছে)"
      else -> "অফলাইন — ইন্টারনেট সংযোগ নেই"
    }
  }
}

class RiyaService : Service() {
  @Volatile private var live: GeminiLive? = null
  private val liveLock = Any()
  @Volatile private var serviceDestroyed = false
  private var wl: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  private val serviceExec =
    Executors.newSingleThreadExecutor { r ->
      Thread(r, "LxrServiceBg").apply { isDaemon = true }
    }
  private val serviceScope =
    CoroutineScope(
      SupervisorJob() +
        Dispatchers.IO +
        CoroutineExceptionHandler { _, _ -> }
    )
  @Volatile private var watchdogStarted = false

  override fun onBind(i: Intent?): IBinder? = null

  companion object {
    const val ACTION_SYNC_CAMERA = "com.example.service.SYNC_CAMERA"
    @Volatile var pausedForVoiceMatch: Boolean = false
    @Volatile var isForegroundRunning: Boolean = false

    fun syncCameraState(context: Context) {
      val appCtx = context.applicationContext
      if (!RiyaState.running.value) {
        LxrCameraVisionEngine.stopBackgroundCamera()
        return
      }
      runCatching { LxrCameraVisionEngine.ensureBackgroundCaptureIfActive(appCtx) }
      try {
        val intent = Intent(appCtx, RiyaService::class.java).setAction(ACTION_SYNC_CAMERA)
        if (isForegroundRunning) {
          appCtx.startService(intent)
        } else {
          ContextCompat.startForegroundService(appCtx, intent)
        }
      } catch (_: Throwable) {}
    }
  }

  private fun computeForegroundType(allowCamera: Boolean = true): Int {
    var fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
    val hasFine =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val hasCoarse =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (Build.VERSION.SDK_INT >= 29 && (hasFine || hasCoarse)) {
      fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
    }
    if (allowCamera &&
      Build.VERSION.SDK_INT >= 34 &&
      RiyaState.visionCameraActive.value &&
      LxrCameraVisionEngine.hasCameraPermission(this)
    ) {
      fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
    }
    return fgsType
  }

  private fun buildLiveNotification(): Notification {
    val stop =
      PendingIntent.getService(
        this,
        0,
        Intent(this, RiyaService::class.java).setAction("STOP"),
        PendingIntent.FLAG_IMMUTABLE,
      )
    val open =
      PendingIntent.getActivity(
        this,
        1,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE,
      )
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(this, "lxr_live")
        .setContentTitle("LXR--AI ২৪/৭ সক্রিয়")
        .setContentText(
          if (RiyaState.visionCameraActive.value) "ভিশন ক্যামেরা, মাইক ও স্ক্রিন রিডিং ব্যাকগ্রাউন্ডে চালু"
          else "স্ক্রিন লক/বন্ধ থাকলেও শুনছে ও স্ক্রিন পড়ছে"
        )
        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentIntent(open)
        .addAction(0, "Stop", stop)
        .setOngoing(true)
        .build()
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(this)
        .setContentTitle("LXR--AI ২৪/৭ সক্রিয়")
        .setContentText("Always listening & Accessibility Guard ON")
        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentIntent(open)
        .setOngoing(true)
        .build()
    }
  }

  private fun promoteForegroundSafely(notification: Notification) {
    if (Build.VERSION.SDK_INT >= 29) {
      val promoted =
        try {
          startForeground(1, notification, computeForegroundType(allowCamera = true))
          true
        } catch (_: Throwable) {
          try {
            startForeground(1, notification, computeForegroundType(allowCamera = false))
            true
          } catch (_: Throwable) {
            // Do NOT call untyped startForeground(1, notification) on Android 14+ (targetSdk 36),
            // as it throws MissingForegroundServiceTypeException; gracefully post notification instead.
            runCatching {
              val nm = getSystemService(NotificationManager::class.java)
              nm?.notify(1, notification)
            }
            false
          }
        }
      isForegroundRunning = promoted
    } else {
      runCatching {
        startForeground(1, notification)
        isForegroundRunning = true
      }
    }
  }

  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    val appCtx = applicationContext
    if (i?.action == "STOP") {
      serviceDestroyed = true
      Store.setUserStoppedService(appCtx, true)
      Store.setAppClosedByUser(appCtx, true)
      RiyaState.setVisionCameraActive(false)
      RiyaState.running.value = false
      LxrCameraVisionEngine.stopAll()
      RiyaVoiceManager.shutdown()
      LxrLipSyncEngine.resetToRest()
      LxrFloatingOverlayManager.hide(appCtx)
      AccessibilityKeepAliveService.stop(appCtx)
      stopSelf()
      return START_NOT_STICKY
    }
    serviceDestroyed = false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      getSystemService(NotificationManager::class.java)
        .createNotificationChannel(
          NotificationChannel("lxr_live", "LXR--AI Live", NotificationManager.IMPORTANCE_LOW)
        )
    }
    promoteForegroundSafely(buildLiveNotification())
    if (i?.action == ACTION_SYNC_CAMERA) {
      if (!serviceExec.isShutdown) {
        serviceExec.execute {
          runCatching { LxrCameraVisionEngine.ensureBackgroundCaptureIfActive(appCtx) }
        }
      }
      return START_STICKY
    }

    if (!watchdogStarted) {
      watchdogStarted = true
      serviceScope.launch {
        while (!serviceDestroyed) {
          delay(12_000L)
          if (serviceDestroyed) break
          try {
            Keep.ensureAccessibility(appCtx)
            AccessibilityStatusMonitor.refreshNow(appCtx, speakIfTurnedOff = false)
            if (wl?.isHeld != true) wl?.acquire()
            if (wifiLock?.isHeld != true) wifiLock?.acquire()
          } catch (_: Exception) {}
        }
      }
    }

    if (!serviceExec.isShutdown) {
      serviceExec.execute {
        if (serviceDestroyed) return@execute
        try {
          LxrVoiceStartupTracer.markT0IfUnset("service_onStart", VoiceStartMode.COLD_START)
          Store.setUserStoppedService(appCtx, false)
          Store.setAppClosedByUser(appCtx, false)
          pausedForVoiceMatch = false
          ReplyPolicyScheduler.syncFromStore(appCtx, force = true)
          RiyaState.replyDelaySeconds.value = Store.replyDelaySeconds(appCtx)
          RiyaState.replyLimitMax.value = Store.replyLimitMax(appCtx)
          LxrAppDiscoveryEngine.prewarmInstalledAppsCacheAsync(appCtx)

          // Start GeminiLive immediately on tap so WebSocket + AudioTrack + Mic open without waiting for disk recovery
          synchronized(liveLock) {
            if (!serviceDestroyed && live == null) {
              live =
                GeminiLive(appCtx).also {
                  RiyaState.live = it
                  RiyaState.running.value = true
                  it.start()
                }
            }
          }

          // Offload secondary startup housekeeping concurrently so they NEVER delay mic readiness
          serviceScope.launch(Dispatchers.IO) {
            if (serviceDestroyed) return@launch
            runCatching {
              LxrBackgroundTaskManager.recoverInterruptedTasks(appCtx)
              LxrCameraVisionEngine.ensureBackgroundCaptureIfActive(appCtx)
              LxrNetworkHealthMonitor.startMonitoring(appCtx)
              LxrCompanionAgent.start(appCtx)
              AccessibilityStatusMonitor.startListening(appCtx)
              Keep.ensureAccessibility(appCtx)
              AccessibilityKeepAliveService.sync(appCtx)
            }
            if (wl == null) {
              runCatching {
                wl =
                  (getSystemService(POWER_SERVICE) as PowerManager)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lxr_ai:live")
                    .apply {
                      setReferenceCounted(false)
                      acquire()
                    }
              }
            }
            if (wifiLock == null) {
              runCatching {
                val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val mode =
                  if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                  else @Suppress("DEPRECATION") WifiManager.WIFI_MODE_FULL_HIGH_PERF
                wifiLock =
                  wm.createWifiLock(mode, "lxr_ai:wifi_keep_alive").apply {
                    setReferenceCounted(false)
                    acquire()
                  }
              }
            }
          }
        } catch (_: Throwable) {}
      }
    }
    return START_STICKY
  }

  private fun schedulePersistentRestart(delayMs: Long = 900L) {
    if (
      Store.userStoppedService(applicationContext) ||
        Store.appClosedByUser(applicationContext) ||
        !Keep.accessibilityOn(applicationContext) ||
        Store.apiKey(applicationContext).isBlank()
    ) return
    try {
      val restartIntent = Intent(applicationContext, RiyaService::class.java)
      val pi =
        PendingIntent.getService(
          applicationContext,
          202,
          restartIntent,
          PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE,
        )
      val alarm = getSystemService(ALARM_SERVICE) as? AlarmManager
      val triggerAt = SystemClock.elapsedRealtime() + delayMs
      if (alarm != null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
          LxrDeviceAndHardwareEngine.canScheduleExactAlarms(applicationContext)
        ) {
          alarm.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
          alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        } else {
          alarm.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }
      }
    } catch (_: Exception) {}
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    serviceDestroyed = true
    Store.setAppClosedByUser(applicationContext, true)
    RiyaState.setVisionCameraActive(false)
    RiyaState.running.value = false
    LxrCameraVisionEngine.stopAll()
    RiyaVoiceManager.shutdown()
    LxrLipSyncEngine.resetToRest()
    LxrFloatingOverlayManager.hide(applicationContext)
    AccessibilityKeepAliveService.stop(applicationContext)
    stopSelf()
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    serviceDestroyed = true
    isForegroundRunning = false
    val shouldStayAlive =
      !Store.userStoppedService(applicationContext) &&
        !Store.appClosedByUser(applicationContext) &&
        Keep.accessibilityOn(applicationContext) &&
        !pausedForVoiceMatch
    LxrNetworkHealthMonitor.stopMonitoring(applicationContext)
    try {
      serviceScope.cancel()
    } catch (_: Throwable) {}
    try {
      serviceExec.shutdownNow()
    } catch (_: Throwable) {}
    try {
      wl?.release()
    } catch (_: Throwable) {}
    wl = null
    try {
      wifiLock?.release()
    } catch (_: Throwable) {}
    wifiLock = null
    synchronized(liveLock) {
      try {
        live?.stop()
      } catch (_: Throwable) {}
      live = null
    }
    RiyaState.live = null
    RiyaState.running.value = false
    RiyaState.setVisionCameraActive(false)
    LxrCameraVisionEngine.stopAll()
    RiyaState.activeWorkLabel.value = null
    RiyaState.status.value = "Tap to speak"
    LxrFloatingOverlayManager.hide(applicationContext)
    if (shouldStayAlive) {
      schedulePersistentRestart(delayMs = 1100L)
    }
    super.onDestroy()
  }
}
