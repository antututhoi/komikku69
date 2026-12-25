package com.gor69.aquarium

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Full visibility mode: Android trusts accessibility layers, so the fish can be 100% visible
 * and touches still go through to the app below. It reads nothing on the screen.
 */
class AquaAccessibilityService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    private var overlay: OverlayController? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        AquaSettings.prefs(this).registerOnSharedPreferenceChangeListener(this)
        sync()
    }

    private fun sync() {
        val s = AquaSettings.load(this)
        if (s.running && s.fullMode) {
            if (overlay == null) overlay = OverlayController(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
            overlay?.show()
            Notif.post(this)
        } else {
            overlay?.hide()
            overlay = null
            if (s.fullMode || !s.running) Notif.cancel(this)
        }
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key == "running" || key == "fullMode") sync()
        if ((key == "touchMode" || key == "paused") && overlay != null) Notif.post(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        AquaSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(this)
        if (AquaSettings.load(this).fullMode) Notif.cancel(this)
        overlay?.hide()
        overlay = null
        super.onDestroy()
    }

    companion object {
        fun isEnabled(c: Context): Boolean {
            val me = ComponentName(c, AquaAccessibilityService::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            return list.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}
