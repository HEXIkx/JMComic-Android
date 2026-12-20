package com.jmcomic.android.data.repo

import android.content.Context
import com.jmcomic.android.core.image.ImageDescrambler
import com.jmcomic.android.core.image.ImageFormats
import com.jmcomic.android.core.model.Book
import com.jmcomic.android.core.net.JmApiClient
import com.jmcomic.android.core.storage.StorageGateway
import com.jmcomic.android.data.db.DownloadDao
import com.jmcomic.android.data.db.DownloadEpsEntity
import com.jmcomic.android.data.db.DownloadTaskEntity
import com.jmcomic.android.data.settings.SettingsRepository
import com.jmcomic.android.service.DownloadService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

enum class DownloadStatus {
    Waiting, Reading, ReadingEps, ReadingPicture, Downloading, Success, Pause, Error;

    companion object {
        fun from(value: String): DownloadStatus =
            entries.firstOrNull { it.name == value } ?: Pause
    }
}

data class DownloadSummary(
    val active: Boolean = false,
    val title: String = "",
    val progress: Int = 0,
    val speedText: String = "",
)

/**
 * 下载引擎：按书串行下载，最多 MultiNum 本书并发。
 * 图片下载 -> 分块还原 -> 格式转换 -> 写 StorageGateway，进度落 Room。
 */
class DownloadManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val dao: DownloadDao,
    private val bookRepository: BookRepository,
    private val api: JmApiClient,
    private val settings: SettingsRepository,
    private val storage: StorageGateway,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val activeJobs = mutableMapOf<String, Job>()
    private val running = mutableSetOf<String>()
    private val paused = mutableSetOf<String>()
    private val manifestCache = mutableMapOf<String, List<String>>()

    private val _tasks = MutableStateFlow<List<DownloadTaskEntity>>(emptyList())
    val tasks: StateFlow<List<DownloadTaskEntity>> = _tasks.asStateFlow()

    private val _summary = MutableStateFlow(DownloadSummary())
    val summary: StateFlow<DownloadSummary> = _summary.asStateFlow()

    fun start() {
        scope.launch {
            dao.observeTasks().collectLatest { list ->
                _tasks.value = list
                updateSummary()
            }
        }
    }

    // ------------------------------------------------------------------
    // 对外操作
    // ------------------------------------------------------------------

    suspend fun enqueue(book: Book, epsIndexes: List<Int>): Boolean = withContext(Dispatchers.IO) {
        val eps = epsIndexes.distinct().mapNotNull { book.eps.getOrNull(it) }
        if (eps.isEmpty()) return@withContext false
        val now = System.currentTimeMillis()
        val existing = dao.task(book.id)
        val existingIds = existing?.let {
            runCatching { json.decodeFromString<List<String>>(it.epsIdsJson) }.getOrDefault(emptyList())
        } ?: emptyList()
        val mergedIds = (existingIds + eps.map { it.epsId }).distinct()
        val dirName = existing?.bookDirName?.ifBlank { null }
            ?: ImageFormats.bookDirectory(book, settings.current().SaveNameType)
        val task = DownloadTaskEntity(
            bookId = book.id,
            title = book.title,
            author = book.authorText,
            epsIdsJson = json.encodeToString(mergedIds),
            curEpsId = existing?.curEpsId ?: "",
            status = DownloadStatus.Waiting.name,
            saveRoot = storage.rootPathLabel(),
            bookDirName = dirName,
            totalEps = mergedIds.size,
            doneEps = existing?.doneEps ?: 0,
            totalPics = existing?.totalPics ?: 0,
            donePics = existing?.donePics ?: 0,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            convertFormat = settings.current().DownloadConvertFmt,
        )
        dao.upsertTask(task)
        eps.forEach { item ->
            val old = dao.eps(book.id, item.epsId)
            dao.upsertEps(
                DownloadEpsEntity(
                    bookId = book.id,
                    epsId = item.epsId,
                    epsIndex = item.index,
                    title = item.title,
                    picCount = old?.picCount ?: 0,
                    doneCount = old?.doneCount ?: 0,
                    status = old?.status ?: DownloadStatus.Waiting.name,
                )
            )
        }
        paused.remove(book.id)
        ensureRunning()
        true
    }

    suspend fun pause(bookId: String) = withContext(Dispatchers.IO) {
        paused.add(bookId)
        activeJobs[bookId]?.cancel()
        dao.updateStatus(bookId, DownloadStatus.Pause.name, "", System.currentTimeMillis())
    }

    suspend fun resume(bookId: String) = withContext(Dispatchers.IO) {
        paused.remove(bookId)
        dao.updateStatus(bookId, DownloadStatus.Waiting.name, "", System.currentTimeMillis())
        ensureRunning()
    }

    fun pauseAll() {
        scope.launch {
            dao.tasks().forEach { pause(it.bookId) }
        }
    }

    fun resumeAll() {
        scope.launch {
            dao.tasks().forEach { task ->
                val status = DownloadStatus.from(task.status)
                if (status == DownloadStatus.Pause || status == DownloadStatus.Error) {
                    resume(task.bookId)
                }
            }
        }
    }

    suspend fun deleteRecord(bookId: String, deleteFiles: Boolean) = withContext(Dispatchers.IO) {
        activeJobs[bookId]?.cancel()
        activeJobs.remove(bookId)
        running.remove(bookId)
        val task = dao.task(bookId)
        dao.deleteTask(bookId)
        dao.deleteEps(bookId)
        if (deleteFiles && task != null && task.bookDirName.isNotBlank()) {
            storage.deleteDirectory("commies/${task.bookDirName}")
        }
        updateSummary()
    }

    // ------------------------------------------------------------------
    // 引擎内部
    // ------------------------------------------------------------------

    fun ensureRunning() {
        scope.launch {
            val max = settings.current().MultiNum.coerceIn(1, 16)
            val candidates = dao.tasks().filter {
                DownloadStatus.from(it.status) == DownloadStatus.Waiting && !running.contains(it.bookId)
            }
            for (task in candidates) {
                if (running.size >= max) break
                startBook(task.bookId)
            }
        }
    }

    private fun startBook(bookId: String) {
        if (running.contains(bookId)) return
        running.add(bookId)
        activeJobs[bookId] = scope.launch {
            try {
                processBook(bookId)
            } catch (_: CancellationException) {
                // 用户暂停/删除，状态已由调用方写入
            } catch (t: Throwable) {
                dao.updateStatus(bookId, DownloadStatus.Error.name, t.message ?: "下载失败", System.currentTimeMillis())
            } finally {
                running.remove(bookId)
                activeJobs.remove(bookId)
                updateSummary()
                ensureRunning()
            }
        }
    }

    private suspend fun processBook(bookId: String) {
        val task = dao.task(bookId) ?: return
        if (paused.contains(bookId)) return
        dao.updateStatus(bookId, DownloadStatus.Downloading.name, "", System.currentTimeMillis())
        val epsIds = runCatching { json.decodeFromString<List<String>>(task.epsIdsJson) }.getOrDefault(emptyList())
        var doneEps = task.doneEps
        var donePics = task.donePics
        var totalPics = task.totalPics
        for (epsId in epsIds) {
            if (paused.contains(bookId)) return
            val eps = dao.eps(bookId, epsId) ?: continue
            if (eps.status == DownloadStatus.Success.name) continue
            dao.upsertEps(eps.copy(status = DownloadStatus.Reading.name))
            dao.updateStatus(bookId, DownloadStatus.Reading.name, "", System.currentTimeMillis())

            val pages = bookRepository.pages(epsId)
            val scrambleId = if (pages.scrambleId > 0) pages.scrambleId else bookRepository.scrambleId(epsId)
            if (pages.pages.isEmpty()) {
                dao.updateStatus(bookId, DownloadStatus.Error.name, "章节无图片", System.currentTimeMillis())
                return
            }
            dao.upsertEps(eps.copy(picCount = pages.pages.size, status = DownloadStatus.ReadingPicture.name))
            totalPics += 0
            if (eps.doneCount == 0) totalPics += pages.pages.size
            dao.updateProgress(bookId, donePics, totalPics, System.currentTimeMillis())

            val epsDir = ImageFormats.sanitizeName(eps.title)
            val fileNames = mutableListOf<String>()
            for (ref in pages.pages) {
                if (paused.contains(bookId)) return
                dao.updateStatus(bookId, DownloadStatus.Downloading.name, "", System.currentTimeMillis())
                val bytes = downloadPage(ref.path, 3)
                val (outBytes, ext) = prepareForDisk(
                    bytes, epsId.toLong(), scrambleId, ref.name, task.convertFormat,
                )
                val fileName = ImageFormats.pageName(ref.index, ext)
                val relative = "commies/${task.bookDirName}/$epsDir/$fileName"
                if (!storage.write(relative, outBytes)) {
                    dao.updateStatus(bookId, DownloadStatus.Error.name, "保存失败（目录不可写）", System.currentTimeMillis())
                    return
                }
                fileNames.add(fileName)
                donePics++
                dao.updateProgress(bookId, donePics, totalPics.coerceAtLeast(donePics), System.currentTimeMillis())
                dao.upsertEps(eps.copy(doneCount = ref.index + 1, picCount = pages.pages.size))
                updateSummary()
            }
            // 记录页清单，离线阅读时无需重新请求接口
            storage.write("commies/${task.bookDirName}/$epsDir/.pages", fileNames.joinToString("\n").toByteArray())
            dao.upsertEps(
                eps.copy(
                    doneCount = pages.pages.size,
                    picCount = pages.pages.size,
                    status = DownloadStatus.Success.name,
                )
            )
            doneEps++
            dao.updateStatus(bookId, DownloadStatus.Downloading.name, "", System.currentTimeMillis())
            val latest = dao.task(bookId)
            if (latest != null) {
                dao.upsertTask(
                    latest.copy(doneEps = doneEps, donePics = donePics, totalPics = totalPics, updatedAt = System.currentTimeMillis())
                )
            }
        }
        val finalTask = dao.task(bookId) ?: return
        dao.upsertTask(
            finalTask.copy(
                status = DownloadStatus.Success.name,
                curEpsId = "",
                doneEps = epsIds.size,
                updatedAt = System.currentTimeMillis(),
            )
        )
        updateSummary()
    }

    private suspend fun downloadPage(path: String, retries: Int): ByteArray {
        var lastError: Throwable? = null
        repeat(retries) {
            try {
                return api.fetchImage(path)
            } catch (t: Throwable) {
                lastError = t
                kotlinx.coroutines.delay(500)
            }
        }
        throw lastError ?: IllegalStateException("图片下载失败")
    }

    private suspend fun prepareForDisk(
        bytes: ByteArray,
        epsId: Long,
        scrambleId: Long,
        picName: String,
        convertRules: String,
    ): Pair<ByteArray, String> {
        val sourceFormat = ImageFormats.detect(bytes)
        if (ImageDescrambler.isAnimated(bytes)) {
            return bytes to ImageFormats.extensionOf(bytes)
        }
        val num = ImageDescrambler.segmentCount(epsId, scrambleId, picName)
        val target = ImageFormats.targetFormat(
            convertRules,
            ImageFormats.normalize(sourceFormat),
        )
        val needReencode = num > 1 || ImageFormats.normalize(target) != ImageFormats.normalize(sourceFormat)
        if (!needReencode) {
            return bytes to ImageFormats.extensionOf(bytes)
        }
        val bitmap = ImageFormats.decode(bytes) ?: return bytes to ImageFormats.extensionOf(bytes)
        val restored = if (num > 1) {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            ImageDescrambler.restore(bitmap, bounds.outHeight, num)
        } else {
            bitmap
        }
        val encoded = ImageFormats.encode(restored, target)
        return if (encoded != null) {
            encoded to ImageFormats.normalize(target)
        } else {
            bytes to ImageFormats.extensionOf(bytes)
        }
    }

    private fun updateSummary() {
        val list = _tasks.value
        val activeTasks = list.filter {
            DownloadStatus.from(it.status) in setOf(
                DownloadStatus.Downloading, DownloadStatus.Reading,
                DownloadStatus.ReadingEps, DownloadStatus.ReadingPicture,
            )
        }
        val active = activeTasks.isNotEmpty()
        val done = activeTasks.sumOf { it.donePics }
        val total = activeTasks.sumOf { it.totalPics }
        _summary.value = DownloadSummary(
            active = active,
            title = activeTasks.firstOrNull()?.title ?: "",
            progress = if (total > 0) (done * 100 / total) else 0,
            speedText = "",
        )
        DownloadService.sync(context, active)
    }

    /** 读取已下载章节的页清单（离线阅读）。 */
    suspend fun offlinePages(bookId: String, epsId: String): List<String>? = withContext(Dispatchers.IO) {
        val task = dao.task(bookId) ?: return@withContext null
        if (task.bookDirName.isBlank()) return@withContext null
        val eps = dao.eps(bookId, epsId) ?: return@withContext null
        val epsDir = ImageFormats.sanitizeName(eps.title)
        val key = "$bookId/$epsId"
        manifestCache[key]?.let { return@withContext it }
        val manifest = storage.read("commies/${task.bookDirName}/$epsDir/.pages")
            ?.toString(Charsets.UTF_8)
            ?.lines()
            ?.filter { it.isNotBlank() }
        if (manifest.isNullOrEmpty()) return@withContext null
        val full = manifest.map { "commies/${task.bookDirName}/$epsDir/$it" }
        manifestCache[key] = full
        full
    }

    suspend fun readOfflinePage(relativePath: String): ByteArray? = storage.read(relativePath)

    suspend fun isEpsDownloaded(bookId: String, epsId: String): Boolean =
        dao.eps(bookId, epsId)?.status == DownloadStatus.Success.name
}
