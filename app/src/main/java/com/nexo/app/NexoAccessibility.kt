package com.nexo.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat

/**
 * Lets NEXO (1) press Home/Back/Lock/Screenshot, (2) tap, scroll and type on other apps' screens,
 * (3) look at the screen for auto reels and (4) notice a double press on Volume-Up, which wakes NEXO.
 */
class NexoAccessibility : AccessibilityService() {

    companion object {
        @Volatile
        var instance: NexoAccessibility? = null
    }

    private var lastUp = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val now = SystemClock.uptimeMillis()
            if (now - lastUp in 1L..450L) {
                lastUp = 0
                trigger()
                return true
            }
            lastUp = now
        }
        return false
    }

    private fun trigger() {
        try {
            val i = Intent(this, NexoService::class.java).setAction(NexoService.ACTION_LISTEN)
            ContextCompat.startForegroundService(this, i)
        } catch (e: Exception) {
            NexoState.status.value = "فعل الخدمة الدائمة من التطبيق باش تخدم ضغطتين الصوت"
        }
    }
}
