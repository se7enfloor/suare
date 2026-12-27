package com.suare.launcher.data

import android.content.res.Resources
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

val LANGUAGES = listOf("", "tr", "en")

/** Arayüzün dili. Compose durumudur: değişince ekrandaki bütün yazılar yeniden çizilir. */
object Lang {
    private val Turkish = Locale("tr")
    private var english by mutableStateOf(false)

    val locale: Locale get() = if (english) Locale.ENGLISH else Turkish

    /** Boş seçim televizyonun dilini izler: Türkçe ise Türkçe, değilse İngilizce. */
    fun use(choice: String) {
        val now = when (choice) { "tr" -> false; "en" -> true; else -> Resources.getSystem().configuration.locales[0].language != "tr" }
        if (now == english) return
        english = now
        Shelf.refresh() // bölüm kısaltmaları da dile bağlı
    }

    fun pick(tr: String, en: String) = if (english) en else tr
}

/** Yazının iki dildeki hâli yan yana durur; birini eklerken öteki unutulmasın. */
fun say(tr: String, en: String) = Lang.pick(tr, en)
