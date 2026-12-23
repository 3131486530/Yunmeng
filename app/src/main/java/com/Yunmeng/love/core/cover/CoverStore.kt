package com.Yunmeng.love.core.cover

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

/**
 * 小说封面仓库。
 *
 * 封面一律按用户选中的原始字节落盘，不做任何转码：GIF 与动图 WebP 只要过一遍
 * 重新编码就会只剩首帧，动图能力等于白做。解码尺寸交给渲染端按卡片尺寸采样，
 * 原始字节保留，后续换渲染方式不必重新选图。
 *
 * 类型判定只看字节头，不信任选择器给的扩展名与 MIME：用户能把静态 WebP 拖成
 * 动图 WebP 的文件名，也只能按内容判。
 *
 * 文件名带写入时间戳，换封面即换路径，天然避开图片内存缓存命中旧内容的问题；
 * 写入先落 `.tmp` 再 rename，rename 在同一分区内是原子的，中途崩溃不会留下半张图。
 */
class CoverStore(context: Context) {

    private val root = File(context.applicationContext.filesDir, COVER_DIR)

    /** 单张封面字节上限，超过视为误选（视频、压缩包）直接放弃。 */
    private val maxBytes = MAX_COVER_BYTES

    /**
     * 按数据库中保存的文件名定位封面文件。
     *
     * 只接受纯文件名，任何带路径分隔符的取值一律拒绝，避免越出封面目录。
     */
    fun locate(name: String?): File? {
        val safe = name?.trim()?.takeIf { it.isNotEmpty() && !it.contains('/') && !it.contains('\\') && it != "." && it != ".." }
            ?: return null
        val file = File(root, safe)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    /**
     * 落盘一张新封面，返回可写入数据库的文件名；失败返回 null。
     *
     * @param previous 旧封面文件名，新封面落盘成功后删除，避免残留占空间。
     * @param open 由调用方提供输入流，仓库不持有 Uri 与 ContentResolver。
     */
    suspend fun save(novelId: Long, previous: String?, open: () -> InputStream?): String? =
        withContext(Dispatchers.IO) {
            val input = runCatching { open() }.getOrNull() ?: return@withContext null
            root.mkdirs()
            val temp = File(root, "c_$novelId.tmp")
            val header = ByteArray(HEADER_BYTES)
            val bytes = try {
                input.use { source ->
                    temp.outputStream().use { sink ->
                        var filled = 0
                        while (filled < header.size) {
                            val read = source.read(header, filled, header.size - filled)
                            if (read <= 0) break
                            filled += read
                        }
                        if (filled > 0) sink.write(header, 0, filled)
                        var counted = filled.toLong()
                        val buffer = ByteArray(BUFFER_BYTES)
                        while (true) {
                            val read = source.read(buffer)
                            if (read <= 0) break
                            counted += read
                            if (counted > maxBytes) return@withContext discard(temp)
                            sink.write(buffer, 0, read)
                        }
                        sink.flush()
                        sink.fd.sync()
                        counted
                    }
                }
            } catch (_: Throwable) {
                return@withContext discard(temp)
            }
            if (bytes <= 0L) return@withContext discard(temp)
            // 能解出宽高才算真图片；动图同样支持，这里只看首帧尺寸。
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return@withContext discard(temp)
            val extension = sniffExtension(header) ?: DEFAULT_EXTENSION
            val name = "c_${novelId}_${System.currentTimeMillis()}.$extension"
            val target = File(root, name)
            if (!temp.renameTo(target)) return@withContext discard(temp)
            if (previous != null && previous != name) locate(previous)?.delete()
            name
        }

    /** 删除指定名字的封面文件，名字为空或文件不存在时静默返回。 */
    fun delete(name: String?) {
        locate(name)?.delete()
    }

    private fun discard(temp: File): String? {
        temp.delete()
        return null
    }

    /** 仅按字节头判定图片类型，判定不出时用中性扩展名，解码端仍按内容嗅探。 */
    private fun sniffExtension(header: ByteArray): String? {
        fun matches(offset: Int, vararg expected: Int): Boolean =
            header.size >= offset + expected.size &&
                expected.indices.all { header[offset + it] == expected[it].toByte() }

        return when {
            matches(0, 0x47, 0x49, 0x46, 0x38) -> "gif"
            matches(0, 0x89, 0x50, 0x4E, 0x47) -> "png"
            matches(0, 0xFF, 0xD8, 0xFF) -> "jpg"
            matches(0, 0x52, 0x49, 0x46, 0x46) && matches(8, 0x57, 0x45, 0x42, 0x50) -> "webp"
            matches(4, 0x66, 0x74, 0x79, 0x70) -> "heic"
            else -> null
        }
    }

    private companion object {
        const val COVER_DIR = "covers"
        const val MAX_COVER_BYTES = 24L * 1024 * 1024
        const val HEADER_BYTES = 32
        const val BUFFER_BYTES = 64 * 1024
        const val DEFAULT_EXTENSION = "img"
    }
}
