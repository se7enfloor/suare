package com.suare.launcher.ui

import com.suare.launcher.data.say
import com.suare.launcher.data.Lang
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import com.suare.launcher.data.WeatherNow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun rememberNow() = produceState(Date()) {
    while (true) {
        value = Date()
        delay(60_000 - System.currentTimeMillis() % 60_000 + 20)
    }
}

fun clockText(d: Date, h24: Boolean) = format(d, if (h24) "HH:mm" else "h:mm")
/** 12 saatlik düzende saatin yanına küçük yazılır; 24 saatte yoktur. */
fun clockMark(d: Date, h24: Boolean) = if (h24) null else SimpleDateFormat("a", Locale.US).format(d)
fun format(d: Date, pattern: String): String = SimpleDateFormat(pattern, Lang.locale).format(d)
fun dayMonth(d: Date) = format(d, say("d MMMM", "MMMM d"))
fun duration(min: Int): String {
    val h = say("sa", "h")
    val m = say("dk", "min")
    return if (min < 60) "$min $m" else if (min % 60 == 0) "${min / 60} $h" else "${min / 60} $h ${min % 60} $m"
}

fun weatherIcon(w: WeatherNow) = when (w.code) {
    0, 1 -> if (w.day) Icons.Sun else Icons.Moon
    2 -> if (w.day) Icons.CloudSun else Icons.Cloud
    3 -> Icons.Cloud
    45, 48 -> Icons.CloudFog
    in 71..77, 85, 86 -> Icons.CloudSnow
    in 95..99 -> Icons.CloudLightning
    else -> Icons.CloudRain
}
