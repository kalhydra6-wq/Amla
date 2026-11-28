package com.amala.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Local-only Gear Locker storage. Photos are copied into the app's private files dir. */
object GearRepository {

    private lateinit var dao: GearDao
    private lateinit var appContext: Context

    fun initialize(context: Context) {
        appContext = context.applicationContext
        dao = AmlaDatabase.get(appContext).gearDao()
    }

    fun all(): Flow<List<GearItem>> = dao.all()

    suspend fun findByDeviceId(deviceId: String): GearItem? =
        withContext(Dispatchers.IO) { dao.findByDeviceId(deviceId) }

    suspend fun save(item: GearItem): Long = withContext(Dispatchers.IO) {
        if (item.id == 0L) dao.insert(item) else {
            dao.update(item)
            item.id
        }
    }

    suspend fun delete(item: GearItem) = withContext(Dispatchers.IO) {
        item.photoPath?.let { path -> runCatching { File(path).delete() } }
        dao.delete(item.id)
    }

    suspend fun savePhoto(uri: Uri, gearId: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(appContext.filesDir, "gear_photos")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, "gear_$gearId.jpg")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            file.absolutePath.takeIf { File(it).length() > 0 }
        }.getOrNull()
    }
}
