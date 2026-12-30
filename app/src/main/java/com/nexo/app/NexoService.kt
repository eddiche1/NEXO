package com.nexo.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/** Keeps NEXO alive (notification icon) and runs the voice sessions. */
class NexoService : Service() {

    companion object {
        const val ACTION_LISTEN = "com.nexo.app.LISTEN"
        const val ACTION_WAKE_ON = "com.nexo.app.WAKE_ON"
        const val ACTION_WAKE_OFF = "com.nexo.app.WAKE_OFF"
        const val ACTION_BUBBLE_ON = "com.nexo.app.BUBBLE_ON"
        const val ACTION_BUBBLE_OFF = "com.nexo.app.BUBBLE_OFF"

        @Volatile
        var instance: NexoService? = null
        private const val CHANNEL = "nexo"
        private const val NOTIF_ID = 7
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var engine: Engine
    private var wakeJob: Job? = null
    private lateinit var host: BubbleHost

    /** 1-pixel invisible window so Android lets us open apps from the background. */
    fun ensureAnchor() = onMain { host.ensureAnchor() }

    /** Keep the screen on (auto reels). */
    fun keepAwake(on: Boolean) = onMain { host.keepAwake(on) }

    /** Windows can only be touched from the main thread. */
    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else Handler(Looper.getMainLooper()).post(block)
    }

    private fun listenNow() {
        if (!engine.active) {
            // stop the background wake-word listening so the mic is free
            engine.listener.cancelCurrent()
            scope.launch { engine.runSession() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        engine = Engine(this)
        val prefs = Prefs(this)
        host = BubbleHost(this, prefs)
        host.onTap = { listenNow() }
        host.onLong = {
            engine.stopAll()
            Haptics.done(this)
        }
        scope.launch { NexoState.listening.collect { host.setListening(it) } }
        scope.launch { NexoState.reels.collect { host.setReels(it) } }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "NEXO", NotificationManager.IMPORTANCE_LOW))
        startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        if (prefs.wakeOn) startWake()
        if (prefs.bubbleOn) host.show()
    }

    private fun buildNotification(): Notification {
        val listen = PendingIntent.getForegroundService(
            this, 0,
            Intent(this, NexoService::class.java).setAction(ACTION_LISTEN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nexo)
            .setContentTitle("NEXO")
            .setContentText("ضغط هنا وهضر معايا")
            .setContentIntent(listen)
            .addAction(0, "فتح التطبيق", open)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_LISTEN -> listenNow()
            ACTION_WAKE_ON -> startWake()
            ACTION_WAKE_OFF -> stopWake()
            ACTION_BUBBLE_ON -> host.show()
            ACTION_BUBBLE_OFF -> host.hide()
        }
        return START_STICKY
    }

    private fun startWake() {
        if (wakeJob?.isActive == true) return
        wakeJob = scope.launch {
            while (isActive) {
                if (!Actions.has(this@NexoService, android.Manifest.permission.RECORD_AUDIO)) {
                    delay(3000)
                    continue
                }
                var alts: List<String>? = null
                engine.lock.withLock {
                    NexoState.status.value = "كنسنى نداء نيكسو..."
                    alts = engine.listener.listen(7000, quiet = true)
                }
                val heard = alts?.firstOrNull { engine.containsWake(it) }
                if (heard != null) {
                    val rest = engine.stripWake(heard)
                    engine.runSession(if (rest.isBlank()) null else rest)
                } else {
                    delay(400)
                }
            }
        }
    }

    private fun stopWake() {
        wakeJob?.cancel()
        wakeJob = null
        engine.listener.cancelCurrent()
        NexoState.status.value = "واجد"
    }

    override fun onDestroy() {
        instance = null
        AutoReels.stop()
        host.destroy()
        scope.cancel()
        engine.listener.cancelCurrent()
        engine.shutdown()
        super.onDestroy()
    }
}
