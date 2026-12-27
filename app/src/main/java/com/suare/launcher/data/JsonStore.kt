package com.suare.launcher.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.suare.launcher.SuareApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** Tek dosyalık, atomik yazılan ayar deposu. Okuma açılışta bir kez, yazma arka planda. */
@OptIn(ExperimentalCoroutinesApi::class)
open class JsonStore<T>(private val fileName: String, private val serializer: KSerializer<T>, default: T) {
    private val flow = MutableStateFlow(default)
    val state: StateFlow<T> = flow.asStateFlow()
    val value get() = flow.value
    private val dirty = Channel<Unit>(Channel.CONFLATED)

    fun init(context: Context, firstRun: (T) -> T = { it }) {
        val file = AtomicFile(context.filesDir.resolve(fileName))
        if (file.baseFile.exists()) {
            runCatching { flow.value = decode(file.readFully().decodeToString()) }
                .onFailure { Log.w("Suare", "$fileName okunamadı, varsayılanlar kullanılıyor", it) }
        } else {
            flow.update(firstRun)
        }
        SuareApp.scope.launch(Dispatchers.IO) {
            for (x in dirty) {
                delay(250)
                val bytes = encode(value).encodeToByteArray()
                val out = file.startWrite()
                try {
                    out.write(bytes)
                    file.finishWrite(out)
                } catch (e: java.io.IOException) {
                    file.failWrite(out)
                    Log.w("Suare", "$fileName yazılamadı", e)
                }
            }
        }
    }

    fun update(change: (T) -> T) {
        flow.update(change)
        dirty.trySend(Unit)
    }

    fun encode(v: T) = json.encodeToString(serializer, v)
    fun decode(text: String): T = json.decodeFromString(serializer, text)

    companion object {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }
    }
}
