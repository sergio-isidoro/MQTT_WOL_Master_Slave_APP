package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.example.util.VolumeWakeCoordinator

class WolVolumeAccessibilityService : AccessibilityService() {

    private var lastConsumedKeyCode: Int = -1
    private var lastConsumedAtMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        try {
            val info = serviceInfo
            if (info != null) {
                info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
                serviceInfo = info
            }
        } catch (_: Exception) {}
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No UI inspection needed; only hardware volume key filtering is used.
    }

    override fun onInterrupt() {
        // Required override; no ongoing accessibility feedback state.
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.onKeyEvent(event)
        }

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val isVolumeUp = keyCode == KeyEvent.KEYCODE_VOLUME_UP
            val handled = VolumeWakeCoordinator.handleVolumeButtonClick(
                context = this,
                isVolumeUp = isVolumeUp,
                source = "Acessibilidade"
            )
            if (handled) {
                lastConsumedKeyCode = keyCode
                lastConsumedAtMs = SystemClock.elapsedRealtime()
                return true
            }
        } else if (event.action == KeyEvent.ACTION_UP &&
            keyCode == lastConsumedKeyCode &&
            SystemClock.elapsedRealtime() - lastConsumedAtMs < 1500L
        ) {
            lastConsumedKeyCode = -1
            return true
        }

        return super.onKeyEvent(event)
    }
}
