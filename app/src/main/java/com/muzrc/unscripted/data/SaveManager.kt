package com.muzrc.unscripted.data

import android.content.Context
import android.net.Uri
import com.muzrc.unscripted.engine.WorldEngine
import com.muzrc.unscripted.i18n.trBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class SaveSlotMeta(
    val slotId: String,
    val title: String,
    val year: Int,
    val population: Int,
    val civStageLabel: String,
    val terrainLabel: String,
    val savedAtText: String,
    val exists: Boolean
)

class SaveManager(private val context: Context) {
    private val savesDir: File = File(context.filesDir, "saves").apply { mkdirs() }
    private val saveMutex = Mutex()
    private var useAutoSlotA = true

    private fun slotFile(slotId: String): File = File(savesDir, "$slotId.sav")

    suspend fun autoSave(engine: WorldEngine): Boolean = withContext(Dispatchers.IO) {
        val targetSlot = if (useAutoSlotA) "autosave_a" else "autosave_b"
        useAutoSlotA = !useAutoSlotA
        saveToSlot(engine, targetSlot, "${engine.config.worldName} (Auto-Save)")
    }

    suspend fun saveToSlot(engine: WorldEngine, slotId: String, customLabel: String): Boolean = withContext(Dispatchers.IO) {
        saveMutex.withLock {
            runCatching {
                val json = engine.exportStateJson()
                json.put("slotTitle", customLabel)
                val bytes = gzipCompress(json.toString().toByteArray(Charsets.UTF_8))

                // Tulis Atomik (.tmp -> rename) untuk elak fail korup
                val tmpFile = File(savesDir, "$slotId.tmp")
                val finalFile = slotFile(slotId)
                FileOutputStream(tmpFile).use { it.write(bytes) }
                if (finalFile.exists()) finalFile.delete()
                tmpFile.renameTo(finalFile)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun loadFromSlot(engine: WorldEngine, slotId: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = slotFile(slotId)
            if (!file.exists()) return@runCatching false
            val text = gzipDecompress(FileInputStream(file).use { it.readBytes() })
            engine.importStateJson(JSONObject(text))
            true
        }.getOrDefault(false)
    }

    suspend fun loadLatestAutoSave(engine: WorldEngine): Boolean = withContext(Dispatchers.IO) {
        val fA = slotFile("autosave_a")
        val fB = slotFile("autosave_b")
        val ordered = listOf(fA, fB).filter { it.exists() }.sortedByDescending { it.lastModified() }
        for (file in ordered) {
            val ok = loadFromSlot(engine, file.nameWithoutExtension)
            if (ok) return@withContext true
        }
        false
    }

    suspend fun exportToUri(engine: WorldEngine, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val json = engine.exportStateJson()
            val bytes = gzipCompress(json.toString().toByteArray(Charsets.UTF_8))
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun exportTextToUri(content: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
    }

    suspend fun importFromUri(engine: WorldEngine, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching false
            val text = gzipDecompress(bytes)
            engine.importStateJson(JSONObject(text))
            true
        }.getOrDefault(false)
    }

    fun deleteSlot(slotId: String) {
        slotFile(slotId).delete()
    }

    fun deleteAllSaves() {
        runCatching {
            savesDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".sav") || file.name.endsWith(".tmp"))) {
                    file.delete()
                }
            }
        }
    }

    suspend fun listSlots(): List<SaveSlotMeta> = withContext(Dispatchers.IO) {
        val ids = listOf("autosave_a", "autosave_b", "slot_1", "slot_2", "slot_3", "slot_4")
        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        val emptyWord = trBg("Empty", "Kosong")
        val corruptWord = trBg("Corrupted", "Rosak")
        ids.map { id ->
            val file = slotFile(id)
            if (!file.exists()) {
                val label = when (id) {
                    "autosave_a" -> "Auto-Save A ($emptyWord)"
                    "autosave_b" -> "Auto-Save B ($emptyWord)"
                    else -> "Slot ${id.removePrefix("slot_")} ($emptyWord)"
                }
                SaveSlotMeta(id, label, 0, 0, "-", "-", "-", false)
            } else {
                runCatching {
                    val text = gzipDecompress(FileInputStream(file).use { it.readBytes() })
                    val obj = JSONObject(text)
                    val cfg = obj.optJSONObject("config")
                    SaveSlotMeta(
                        slotId = id,
                        title = obj.optString("slotTitle", cfg?.optString("worldName") ?: id),
                        year = obj.optInt("currentYear", 1),
                        population = obj.optJSONArray("settlers")?.length() ?: 0,
                        civStageLabel = obj.optString("civStage", "NOMAD"),
                        terrainLabel = cfg?.optString("terrainPreset", "PADANG_RUMPUT") ?: "-",
                        savedAtText = fmt.format(Date(obj.optLong("savedAtMs", file.lastModified()))),
                        exists = true
                    )
                }.getOrElse {
                    SaveSlotMeta(id, "$id ($corruptWord)", 0, 0, "-", "-", "-", false)
                }
            }
        }
    }

    private fun gzipCompress(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun gzipDecompress(data: ByteArray): String {
        return GZIPInputStream(data.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}
