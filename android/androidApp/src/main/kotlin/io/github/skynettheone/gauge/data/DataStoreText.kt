package io.github.skynettheone.gauge.data

import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** A text file written whole or not at all, kept out of backups. Make only one per [name]. */
class DataStoreText(context: Context, name: String) : TextStore {
    private val store = DataStoreFactory.create(Text) { File(context.noBackupFilesDir, "$name.txt") }

    override suspend fun read(): String? = store.data.first().ifEmpty { null }

    override suspend fun write(text: String) {
        store.updateData { text }
    }

    private object Text : Serializer<String> {
        override val defaultValue = ""
        override suspend fun readFrom(input: InputStream) = input.readBytes().decodeToString()
        override suspend fun writeTo(t: String, output: OutputStream) = output.write(t.encodeToByteArray())
    }
}
