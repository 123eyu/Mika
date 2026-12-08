package com.wangzan101.mika.backup

import android.content.Context
import com.wangzan101.mika.voice.model.VoiceModelEnvironment
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile

/** 「备份与数据」页存储占用里的一项:各自对应 App 私有目录里的一块。 */
enum class StorageItem { CONVERSATIONS, RUNS, WORKSPACES, VOICE_PACKS, MINI_APPS, WEBVIEW, TRACES, CACHE }

data class StorageEntry(val item: StorageItem, val bytes: Long)

/** 按目录求和 App 占的空间。读磁盘,要在 IO 线程调。 */
object StorageUsage {
    /** 每一项包含哪些目录(不存在的目录算 0)。 */
    fun dirs(context: Context): Map<StorageItem, List<File>> {
        val files = context.filesDir
        val data = context.dataDir
        return mapOf(
            StorageItem.CONVERSATIONS to listOf(File(files, "conversations")),
            StorageItem.RUNS to listOfNotNull(File(files, "runs"), context.getExternalFilesDir(null)?.let { File(it, "runs") }),
            StorageItem.WORKSPACES to listOf(File(files, "sandbox/work")),
            StorageItem.VOICE_PACKS to listOf(File(files, VoiceModelEnvironment.VOICE_PACK_DIR)),
            StorageItem.MINI_APPS to listOf(File(files, "miniapps")),
            StorageItem.WEBVIEW to data.listFiles { f -> f.name.startsWith("app_webview") }.orEmpty().toList(),
            StorageItem.TRACES to listOf(File(context.noBackupFilesDir, "harness-traces")),
            StorageItem.CACHE to listOfNotNull(context.cacheDir, context.externalCacheDir),
        )
    }

    /** 量出每一项的大小,大的在前。 */
    fun measure(dirs: Map<StorageItem, List<File>>): List<StorageEntry> =
        dirs.map { (item, list) -> StorageEntry(item, list.sumOf { treeBytes(it.toPath()) }) }
            .sortedByDescending { it.bytes }

    /** 目录树里普通文件的大小之和,不跟进链接。 */
    fun treeBytes(root: Path): Long = when {
        root.isRegularFile(LinkOption.NOFOLLOW_LINKS) -> runCatching { Files.size(root) }.getOrDefault(0L)
        // 边量边有文件被删掉(缓存常这样)也接着量别的
        root.isDirectory(LinkOption.NOFOLLOW_LINKS) -> root.toFile().listFiles().orEmpty().sumOf { treeBytes(it.toPath()) }
        else -> 0L
    }
}
