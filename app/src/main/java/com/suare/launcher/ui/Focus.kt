package com.suare.launcher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

/** Tamam tuşu: kısa basış bırakılınca, uzun basış tutulurken tetiklenir. */
class OkKey {
    private var armed = false

    fun handle(e: KeyEvent, onClick: () -> Unit, onLongClick: (() -> Unit)?): Boolean {
        if (e.key !in keys) return false
        val n = e.nativeKeyEvent
        if (e.type == KeyEventType.KeyDown) {
            if (n.repeatCount == 0) armed = true
            else if (armed && onLongClick != null && (n.isLongPress || n.eventTime - n.downTime > 450)) { armed = false; onLongClick() }
        } else if (e.type == KeyEventType.KeyUp && armed) {
            armed = false
            if (!n.isCanceled) onClick()
        }
        return true
    }

    private companion object { val keys = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.ButtonA) }
}

/** Panel satırları ve düğmeler için; fare imleci de çalışır. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressable(onClick: () -> Unit): Modifier {
    val ok = remember { OkKey() }
    return onPreviewKeyEvent { ok.handle(it, onClick, null) }
        .combinedClickable(remember { MutableInteractionSource() }, null, onClick = onClick)
}
