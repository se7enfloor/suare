package com.suare.launcher.system

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.suare.launcher.data.Settings

/** Fabrika launcher'ını bırakmayan kutularda Ana Ekran tuşunu Suare'ye yönlendirir. */
class HomeKeyService : AccessibilityService() {
    private var redirectedAt = 0L

    private val stock = setOf(
        "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher",
        "com.android.tv.launcher", "com.amazon.tv.launcher", "com.mitv.tvhome.atv", "com.mitv.tvhome",
    )

    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME || !Settings.value.homeKey) return false
        if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) goHome()
        return true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!Settings.value.homeKey || event.packageName?.toString() !in stock) return
        val now = System.currentTimeMillis()
        if (now - redirectedAt < 1500) return // iki launcher birbirini kovalamasın
        redirectedAt = now
        goHome()
    }

    private fun goHome() = startActivity(Sys.homeIntent(this))
    override fun onInterrupt() = Unit

    companion object {
        private var instance: HomeKeyService? = null

        fun powerMenu() = instance?.performGlobalAction(GLOBAL_ACTION_POWER_DIALOG) == true
        fun sleep() = Build.VERSION.SDK_INT >= 28 && instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) == true
    }
}
