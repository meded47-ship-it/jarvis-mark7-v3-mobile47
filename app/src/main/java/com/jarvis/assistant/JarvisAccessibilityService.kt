package com.jarvis.assistant

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.accessibility.AccessibilityEvent

class JarvisAccessibilityService : AccessibilityService() {

    companion object {
        var instance: JarvisAccessibilityService? = null
            private set

        fun perform(action: Int): Boolean {
            return instance?.performGlobalAction(action) ?: false
        }

        fun goBack(): Boolean = perform(GLOBAL_ACTION_BACK)
        fun goHome(): Boolean = perform(GLOBAL_ACTION_HOME)
        fun openRecents(): Boolean = perform(GLOBAL_ACTION_RECENTS)
        fun openNotifications(): Boolean = perform(GLOBAL_ACTION_NOTIFICATIONS)
        fun openQuickSettings(): Boolean = perform(GLOBAL_ACTION_QUICK_SETTINGS)
        fun lockScreen(): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) perform(GLOBAL_ACTION_LOCK_SCREEN) else false
        fun takeScreenshot(): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) perform(GLOBAL_ACTION_TAKE_SCREENSHOT) else false
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
    }
}
