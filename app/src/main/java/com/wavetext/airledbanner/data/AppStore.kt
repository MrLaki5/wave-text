package com.wavetext.airledbanner.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import com.wavetext.airledbanner.core.AppData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

val AppJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    encodeDefaults = true
}

object AppDataSerializer : Serializer<AppData> {
    override val defaultValue = AppData()

    override suspend fun readFrom(input: InputStream): AppData = try {
        AppJson.decodeFromString(input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Unreadable app data", e)
    }

    override suspend fun writeTo(t: AppData, output: OutputStream) =
        output.write(AppJson.encodeToString(t).encodeToByteArray())
}

/** Holds app data in memory for the UI and writes every change through to local storage. */
class AppStore(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val file = DataStoreFactory.create(
        serializer = AppDataSerializer,
        corruptionHandler = ReplaceFileCorruptionHandler { AppData() },
        scope = scope,
        produceFile = { context.dataStoreFile("wavetext.json") },
    )

    private val _data = MutableStateFlow<AppData?>(null)

    /** Null until loaded. */
    val data: StateFlow<AppData?> = _data.asStateFlow()

    init {
        scope.launch {
            val stored = try {
                file.data.first()
            } catch (_: IOException) {
                AppData()
            }
            _data.value = stored
            _data.filterNotNull().conflate().collect { next ->
                try {
                    file.updateData { next }
                } catch (_: IOException) {
                    // For example a full disk: keep working from memory, the next change retries.
                }
            }
        }
    }

    fun update(change: (AppData) -> AppData) = _data.update { it?.let(change) }
}
