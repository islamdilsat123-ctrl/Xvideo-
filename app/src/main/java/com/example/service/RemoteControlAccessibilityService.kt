package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RemoteAccessibilityState(
    val serviceConnected: Boolean = false,
    val ownerConsentEnabled: Boolean = false,
    val lastActionLabel: String? = null,
)

/**
 * Official consent-gated Android AccessibilityService.
 * Configured with canRetrieveWindowContent="false" so screen text and passwords
 * are never inspected. Actions execute only when BOTH the OS accessibility service
 * is connected AND the device owner explicitly enabled remote control consent in-app.
 */
class RemoteControlAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _state.value = _state.value.copy(serviceConnected = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: we do not inspect or log window contents or user typing.
    }

    override fun onInterrupt() {
        // No continuous audio/feedback state to interrupt.
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        activeInstance = null
        _state.value = _state.value.copy(serviceConnected = false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        activeInstance = null
        _state.value = _state.value.copy(serviceConnected = false)
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var activeInstance: RemoteControlAccessibilityService? = null

        private val _state = MutableStateFlow(RemoteAccessibilityState())
        val state: StateFlow<RemoteAccessibilityState> = _state.asStateFlow()

        fun setOwnerConsent(enabled: Boolean) {
            _state.value = _state.value.copy(ownerConsentEnabled = enabled)
        }

        fun performAuthorizedGlobalAction(action: Int, label: String): Boolean {
            val current = _state.value
            val service = activeInstance ?: return false
            if (!current.serviceConnected || !current.ownerConsentEnabled) return false
            val dispatched = service.performGlobalAction(action)
            if (dispatched) {
                _state.value = current.copy(lastActionLabel = label)
            }
            return dispatched
        }

        fun dispatchAuthorizedTap(x: Float, y: Float): Boolean {
            val current = _state.value
            val service = activeInstance ?: return false
            if (!current.serviceConnected || !current.ownerConsentEnabled) return false
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 50L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val ok = service.dispatchGesture(gesture, null, null)
            if (ok) {
                _state.value = current.copy(lastActionLabel = "Tap (${x.toInt()}, ${y.toInt()})")
            }
            return ok
        }
    }
}
