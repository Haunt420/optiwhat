package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import com.example.domain.model.OptiHauntParams
import com.example.domain.model.SessionDataSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

data class ExportableMediaItem(
    val id: String,
    val prompt: String,
    val negativePrompt: String,
    val seed: Long,
    val ver: Int,
    val styleLabel: String?,
    val mediumLabel: String?,
    val isAnti: Boolean,
    val upvoted: Boolean,
    val influenceFor: List<Int>,
    val antiFor: List<Int>,
    val filePath: String?,
    val rating: Int = 0
)

/**
 * Manages internal image blobs (original Cache, downscaled WebP Deep Archive, Saved folders),
 * TTL + capacity pruning, and SAF ZIP/JSON/TXT import & export.
 */
class LocalMediaStorage(private val context: Context) {

    private val cacheDir = File(context.filesDir, "optihaunt_cache").apply { mkdirs() }
    private val deepDir = File(context.filesDir, "optihaunt_deep").apply { mkdirs() }
    private val savedDir = File(context.filesDir, "optihaunt_saved").apply { mkdirs() }

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val sessionAdapter = moshi.adapter(SessionDataSnapshot::class.java)

    fun serializeSession(snapshot: SessionDataSnapshot): String = sessionAdapter.toJson(snapshot)

    fun deserializeSession(json: String): SessionDataSnapshot? =
        runCatching { sessionAdapter.fromJson(json) }.getOrNull()

    suspend fun writeOriginalCacheFile(cacheId: String, imageBytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val file = File(cacheDir, "$cacheId.png")
            if (isEncodedImageBytes(imageBytes)) {
                file.writeBytes(imageBytes)
            } else {
                val bmp = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                if (bmp != null) {
                    try {
                        file.outputStream().use { out ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                        }
                    } finally {
                        bmp.recycle()
                    }
                } else {
                    file.writeBytes(imageBytes)
                }
            }
            file.absolutePath
        }

    private fun isEncodedImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 12) return false
        val isPng = bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        val isJpeg = bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        val isWebp = bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        return isPng || isJpeg || isWebp
    }

    suspend fun writeDeepWebpFile(cacheId: String, srcFilePath: String, sizePct: Int): String? =
        withContext(Dispatchers.IO) {
            val src = File(srcFilePath)
            if (!src.exists()) return@withContext null
            val decoded = BitmapFactory.decodeFile(src.absolutePath) ?: return@withContext null
            val scale = (sizePct.coerceIn(20, 100)) / 100.0
            val w = max(64, (decoded.width * scale).roundToInt())
            val h = max(64, (decoded.height * scale).roundToInt())
            val scaled = if (w != decoded.width || h != decoded.height) {
                Bitmap.createScaledBitmap(decoded, w, h, true).also { decoded.recycle() }
            } else {
                decoded
            }
            val dest = File(deepDir, "$cacheId.webp")
            dest.outputStream().use { out ->
                val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                scaled.compress(fmt, 82, out)
            }
            scaled.recycle()
            dest.absolutePath
        }

    suspend fun copyToSavedFolder(folderId: String, itemId: String, srcPath: String): String? =
        withContext(Dispatchers.IO) {
            val src = File(srcPath)
            if (!src.exists()) return@withContext null
            val dir = File(savedDir, folderId).apply { mkdirs() }
            val dst = File(dir, "$itemId.png")
            src.copyTo(dst, overwrite = true)
            dst.absolutePath
        }

    suspend fun pruneDualCache(
        cacheDao: ImageCacheDao,
        deepDao: DeepArchiveDao,
        params: OptiHauntParams
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val ttlMs = params.cacheTtlHours.toLong() * 3_600_000L
        val all = cacheDao.getAll()

        val expired = all.filter { !it.pinned && (now - it.createdAt) > ttlMs }
        val activeAfterTtl = all.filterNot { it in expired }
        val overflowUnpinned = activeAfterTtl.filter { !it.pinned }.drop(params.cacheMaxCount)
        val overflowPinned = if (params.archivePinnedInsteadOfTrim && activeAfterTtl.size > params.cacheMaxCount) {
            activeAfterTtl.filter { it.pinned }.drop(params.cacheMaxCount)
        } else emptyList()

        val toArchive = (expired + overflowUnpinned + overflowPinned).distinctBy { it.cacheId }
        for (item in toArchive) {
            val webpPath = writeDeepWebpFile(item.cacheId, item.filePath, params.deepArchiveSizePct)
            if (webpPath != null) {
                deepDao.upsert(
                    DeepArchiveEntity(
                        cacheId = item.cacheId,
                        sessionId = item.sessionId,
                        taskId = item.taskId,
                        promptId = item.promptId,
                        promptText = item.promptText,
                        promptTemplate = item.promptTemplate,
                        negativePrompt = item.negativePrompt,
                        seed = item.seed,
                        resolutionKey = item.resolutionKey,
                        ver = item.ver,
                        styleLabel = item.styleLabel,
                        mediumLabel = item.mediumLabel,
                        filePath = webpPath,
                        upvoted = item.upvoted,
                        voteCount = item.voteCount,
                        starred = item.starred,
                        markState = item.markState,
                        influenced = item.influenced,
                        influenceText = item.influenceText,
                        createdAt = item.createdAt,
                        archivedAt = now
                    )
                )
            }
            File(item.filePath).delete()
        }
        if (toArchive.isNotEmpty()) {
            cacheDao.deleteByIds(toArchive.map { it.cacheId })
        }

        // Prune Deep Archive by TTL & maxCount
        val deepTtlMs = params.deepArchiveTtlDays.toLong() * 86_400_000L
        val deepAll = deepDao.getAll()
        val deepDrop = (deepAll.filter { (now - it.createdAt) > deepTtlMs } +
            deepAll.drop(params.deepArchiveMaxCount)).distinctBy { it.cacheId }
        deepDrop.forEach { File(it.filePath).delete() }
        if (deepDrop.isNotEmpty()) {
            deepDao.deleteByIds(deepDrop.map { it.cacheId })
        }
    }

    suspend fun exportBytesToUri(uri: Uri, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: error("Cannot open output stream")
            }
        }

    suspend fun exportFileToUri(uri: Uri, filePath: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(filePath)
                require(file.exists()) { "Image file missing on disk" }
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { inp -> inp.copyTo(out) }
                    out.flush()
                } ?: error("Cannot open destination URI")
            }
        }

    suspend fun exportPickedZipToUri(uri: Uri, items: List<ExportableMediaItem>): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val txtLines = buildString {
                    items.forEachIndexed { idx, item ->
                        if (item.isAnti) append("[ANTI] ")
                        if (!item.styleLabel.isNullOrBlank()) append("[${item.styleLabel}] ")
                        append("${idx + 1}. ${item.prompt}")
                        if (item.seed > 0L) append(" (seed: ${item.seed})")
                        append('\n')
                    }
                }
                val jsonPayload = buildPickedJson(items)
                var imageCount = 0
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    ZipOutputStream(os).use { zos ->
                        zos.putNextEntry(ZipEntry("prompts.txt"))
                        zos.write(txtLines.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()

                        zos.putNextEntry(ZipEntry("manifest.json"))
                        zos.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()

                        items.forEachIndexed { idx, item ->
                            val f = item.filePath?.let(::File)
                            if (f != null && f.exists()) {
                                val ext = if (f.extension.equals("webp", true)) "webp" else "png"
                                val prefix = if (item.isAnti) "anti_" else ""
                                zos.putNextEntry(ZipEntry("images/${prefix}${idx + 1}_${item.id.take(10)}.$ext"))
                                f.inputStream().use { inp -> inp.copyTo(zos) }
                                zos.closeEntry()
                                imageCount++
                            }
                        }
                    }
                } ?: error("Unable to open ZIP output stream")
                imageCount
            }
        }

    fun buildPickedJson(items: List<ExportableMediaItem>): String {
        val list = items.map {
            mapOf(
                "id" to it.id,
                "prompt" to it.prompt,
                "negativePrompt" to it.negativePrompt,
                "seed" to it.seed,
                "ver" to it.ver,
                "style" to (it.styleLabel ?: ""),
                "medium" to (it.mediumLabel ?: ""),
                "upvoted" to it.upvoted,
                "influenceFor" to it.influenceFor,
                "antiFor" to it.antiFor,
                "rating" to it.rating
            )
        }
        val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        val listType = Types.newParameterizedType(List::class.java, mapType)
        return moshi.adapter<List<Map<String, Any>>>(listType).toJson(list)
    }

    fun buildPickedTxt(items: List<ExportableMediaItem>): String = buildString {
        items.forEachIndexed { idx, item ->
            if (item.isAnti) append("[ANTI] ")
            if (!item.styleLabel.isNullOrBlank()) append("[${item.styleLabel}] ")
            append(item.prompt)
            if (item.seed > 0L) append(" | seed=${item.seed}")
            if (idx < items.lastIndex) append('\n')
        }
    }

    suspend fun readTextFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                inp.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Cannot read selected file")
        }
    }

    suspend fun importSavedFolderZip(
        uri: Uri,
        folderId: String
    ): Result<List<SavedItemEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(savedDir, folderId).apply { mkdirs() }
            val imported = mutableListOf<SavedItemEntity>()
            val imageMap = mutableMapOf<String, ByteArray>()
            var manifestJson: String? = null

            context.contentResolver.openInputStream(uri)?.use { rawIn ->
                ZipInputStream(rawIn).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val buf = ByteArrayOutputStream()
                            zis.copyTo(buf)
                            val data = buf.toByteArray()
                            if (entry.name.endsWith("manifest.json", ignoreCase = true)) {
                                manifestJson = data.toString(Charsets.UTF_8)
                            } else if (entry.name.endsWith(".png", true) ||
                                entry.name.endsWith(".jpg", true) ||
                                entry.name.endsWith(".webp", true)
                            ) {
                                imageMap[File(entry.name).name] = data
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: error("Unable to open ZIP input")

            val metadataList: List<Map<*, *>> = manifestJson?.let { raw ->
                val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
                val listType = Types.newParameterizedType(List::class.java, mapType)
                runCatching {
                    moshi.adapter<List<Map<*, *>>>(listType).fromJson(raw)
                }.getOrNull()
            }.orEmpty()

            if (imageMap.isNotEmpty()) {
                imageMap.entries.forEachIndexed { index, (filename, bytes) ->
                    val itemId = "imp_${System.currentTimeMillis()}_$index"
                    val outFile = File(outDir, "$itemId.png")
                    outFile.writeBytes(bytes)
                    val meta = metadataList.getOrNull(index)
                    imported += SavedItemEntity(
                        itemId = itemId,
                        folderId = folderId,
                        cacheId = null,
                        promptText = (meta?.get("prompt") as? String)?.ifBlank { filename } ?: filename,
                        promptTemplate = (meta?.get("prompt") as? String) ?: filename,
                        negativePrompt = (meta?.get("negativePrompt") as? String) ?: "",
                        seed = (meta?.get("seed") as? Number)?.toLong() ?: -1L,
                        resolutionKey = "square",
                        styleLabel = (meta?.get("style") as? String)?.takeIf { it.isNotBlank() },
                        mediumLabel = (meta?.get("medium") as? String)?.takeIf { it.isNotBlank() },
                        rating = (meta?.get("rating") as? Number)?.toInt() ?: 0,
                        notes = "",
                        filePath = outFile.absolutePath,
                        createdAt = System.currentTimeMillis() + index
                    )
                }
            }
            imported
        }
    }

    fun deleteFileQuietly(path: String?) {
        if (!path.isNullOrBlank()) {
            runCatching { File(path).delete() }
        }
    }
}
