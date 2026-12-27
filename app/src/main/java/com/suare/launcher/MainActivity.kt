package com.suare.launcher

import com.suare.launcher.data.say
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.suare.launcher.data.Settings
import com.suare.launcher.data.Shelf
import com.suare.launcher.system.Sys
import com.suare.launcher.ui.Ambient
import com.suare.launcher.ui.AppMenu
import com.suare.launcher.ui.Home
import com.suare.launcher.ui.IconPicker
import com.suare.launcher.ui.LocalAccent
import com.suare.launcher.ui.LocalConfig
import com.suare.launcher.ui.LocalTone
import com.suare.launcher.ui.ToneState
import com.suare.launcher.ui.HomeState
import com.suare.launcher.ui.Overlay
import com.suare.launcher.ui.Panel
import com.suare.launcher.ui.PhoneScreen
import com.suare.launcher.ui.PinPad
import com.suare.launcher.ui.ShelfMenu
import com.suare.launcher.ui.SuareTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var state: HomeState
    private var granted by mutableStateOf(false)
    private var swallowUp = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) Shelf.refresh()
        else if (!shouldShowRequestPermissionRationale(Shelf.PERMISSION)) // sistem artık sormuyor
            Sys.open(this, Intent(ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Yaylar kare saatine ihtiyaç duyar; lifecycleScope tek başına onu taşımaz.
        state = HomeState(this, CoroutineScope(lifecycleScope.coroutineContext + AndroidUiDispatcher.Main))
        window.setBackgroundDrawable(null) // zemin zaten opak; pencere rengi boşuna bir kat daha boyanmasın
        window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
        val ask = {
            if (Shelf.hasPermission(this)) state.toast(say("İzin zaten verilmiş", "Permission already granted")) else permission.launch(Shelf.PERMISSION)
        }
        setContent {
            SuareTheme {
                BackHandler { if (state.moving != null) state.moving = null else state.home() }
                val tones = remember { ToneState() }
                val accent = if (LocalConfig.current.accent == 0) tones.target.accent else LocalAccent.current
                CompositionLocalProvider(LocalTone provides tones.target, LocalAccent provides accent) { Box(Modifier.fillMaxSize()) {
                    Home(state, tones, ask, granted)
                    when (val o = state.overlay) {
                        Overlay.None -> Unit
                        is Overlay.Panel -> {
                            var handler by remember { mutableStateOf({ }) }
                            BackHandler { handler() }
                            Panel(state, o.page, ask) { handler = it }
                        }
                        is Overlay.AppMenu -> { BackHandler { state.close() }; AppMenu(state, o) }
                        is Overlay.IconPicker -> IconPicker(state, o)
                        is Overlay.ShelfMenu -> { BackHandler { state.close() }; ShelfMenu(state, o) }
                        is Overlay.Pin -> { BackHandler { state.close() }; PinPad(state, o) }
                        Overlay.Phone -> { BackHandler { state.close() }; PhoneScreen(state) }
                    }
                    AnimatedVisibility(state.ambient, enter = fadeIn(tween(900)), exit = fadeOut(tween(250))) { Ambient() }
                } }
                LaunchedEffect(Unit) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        state.lastInput = System.currentTimeMillis()
                        while (true) {
                            delay(5_000)
                            val m = Settings.value.ambientMinutes
                            if (m > 0 && state.overlay == Overlay.None && System.currentTimeMillis() - state.lastInput > m * 60_000L) state.ambient = true
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        granted = Shelf.hasPermission(this)
        Shelf.refresh()
        state.settle()
    }

    override fun onStart() {
        super.onStart()
        state.appear()
    }

    override fun onStop() {
        super.onStop()
        state.ambient = false
        state.moving = null
        if (state.overlay !is Overlay.Phone) state.close() // APK onayı sırasında telefon bağlantısı sürsün
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!intent.hasCategory(Intent.CATEGORY_HOME)) return
        state.ambient = false
        state.moving = null
        state.close()
        state.home()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        state.lastInput = System.currentTimeMillis()
        // Ambiyansı kapatan tuş, altta yanlışlıkla bir uygulama açmasın.
        if (state.ambient) {
            if (event.action == KeyEvent.ACTION_DOWN) { state.ambient = false; swallowUp = true }
            return true
        }
        if (swallowUp) {
            if (event.action == KeyEvent.ACTION_UP) { swallowUp = false; return true }
            if (event.repeatCount > 0) return true
            swallowUp = false
        }
        if (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_SETTINGS) {
            if (event.action == KeyEvent.ACTION_UP) { if (state.overlay == Overlay.None) state.openPanel() else state.close() }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        state.lastInput = System.currentTimeMillis()
        if (state.ambient) state.ambient = false
        return super.dispatchGenericMotionEvent(ev)
    }
}
