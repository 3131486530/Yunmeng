package com.Yunmeng.love.core.editor

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.StringRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.Yunmeng.love.R
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 编辑器字体选项：内置字体族与用户导入的字体文件。
 *
 * 导入的字体一律复制到应用私有目录 [EditorFontCatalog.fontDir] 下，
 * 冲突时自动加序号，因此不依赖外部存储授权，只要没卸载就一直可用；
 * 偏好里只记录 `file:文件名` 这种短标识，字体文件被删掉时自动回落默认字体。
 */
data class EditorFontOption(
    val id: String,
    @StringRes val labelRes: Int,
)

object EditorFontCatalog {
    const val SYSTEM_FONT_ID = "system"
    const val SANS_FONT_ID = "sans"
    const val SERIF_FONT_ID = "serif"
    const val MONO_FONT_ID = "mono"

    private const val IMPORT_PREFIX = "file:"
    private val SUPPORTED_EXTENSIONS = setOf("ttf", "otf", "ttc")

    /** 已解析字体族缓存，避免每次重组重复构造；文件被替换时路径与修改时间变化会自动失效。 */
    private val familyCache = ConcurrentHashMap<String, FontFamily>()

    /** 内置字体族，按中文写作习惯给中文名。 */
    val builtInOptions: List<EditorFontOption> = listOf(
        EditorFontOption(SYSTEM_FONT_ID, R.string.editor_style_font_system),
    )

    fun fontDir(context: Context): File = File(context.filesDir, "fonts")

    /** 已导入字体，按文件名排序，过滤掉空文件与非字体后缀。 */
    fun importedFonts(context: Context): List<File> {
        val dir = fontDir(context)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()
            .orEmpty()
            .filter { it.isFile && it.length() > 0L && it.extension.lowercase() in SUPPORTED_EXTENSIONS }
            .sortedBy { it.name.lowercase() }
    }

    fun idOf(file: File): String = IMPORT_PREFIX + file.name

    fun fileForId(context: Context, id: String): File? {
        if (!id.startsWith(IMPORT_PREFIX)) return null
        val file = File(fontDir(context), id.removePrefix(IMPORT_PREFIX))
        return if (file.isFile && file.length() > 0L) file else null
    }

    /** 解析字体族；返回 null 表示跟随默认字体（字体文件丢失时同样回落）。 */
    fun familyOf(context: Context, id: String): FontFamily? = when (id) {
        SYSTEM_FONT_ID -> null
        SANS_FONT_ID -> FontFamily.SansSerif
        SERIF_FONT_ID -> FontFamily.Serif
        MONO_FONT_ID -> FontFamily.Monospace
        else -> fileForId(context, id)?.let { file ->
            val key = file.absolutePath + "#" + file.length() + "#" + file.lastModified()
            familyCache[key] ?: buildFileFamily(file)?.also { familyCache[key] = it }
        }
    }

    /**
     * 把导入的字体文件包成字体族。
     *
     * 单个 Font(file) 只声明了 Normal 字重，排版里出现 Medium / Bold 之类的字重请求时，
     * 字体解析器找不到对应字重就会整段落回默认字体，表现就是「换了字体没生效」；
     * 这里把同一份文件同时登记到几个常用字重上，让加粗、章节标题等全部沿用用户字体。
     */
    private fun buildFileFamily(file: File): FontFamily? = runCatching {
        FontFamily(
            Font(file, FontWeight.Normal),
            Font(file, FontWeight.Medium),
            Font(file, FontWeight.SemiBold),
            Font(file, FontWeight.Bold),
        )
    }.getOrNull()

    /** 把用户选中的字体文件复制进私有目录，返回落盘文件；失败返回 null。 */
    /** 删除已导入的字体文件，只接受 `file:` 标识。 */
    fun deleteFont(context: Context, id: String): Boolean {
        if (!id.startsWith(IMPORT_PREFIX)) return false
        val target = File(fontDir(context), id.removePrefix(IMPORT_PREFIX))
        return target.isFile && target.delete()
    }

    fun importFont(context: Context, uri: Uri): File? = runCatching {
        val dir = fontDir(context)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val rawName = displayName(context, uri) ?: "font_${System.currentTimeMillis()}"
        val extension = rawName.substringAfterLast('.', "ttf").lowercase()
        if (extension !in SUPPORTED_EXTENSIONS) return null
        val base = sanitize(rawName.substringBeforeLast('.', rawName))
        val target = uniqueTarget(dir, base, extension)
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        if (target.length() == 0L) {
            target.delete()
            null
        } else {
            target
        }
    }.getOrNull()

    /** 只保留字母数字与常见连接符，避免路径穿越与非法文件名。 */
    private fun sanitize(raw: String): String = raw
        .map { char -> if (char.isLetterOrDigit() || char == '-' || char == '_' || char == ' ') char else '_' }
        .joinToString("")
        .trim()
        .ifBlank { "font" }
        .take(48)

    private fun uniqueTarget(dir: File, base: String, extension: String): File {
        var candidate = File(dir, "$base.$extension")
        var index = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base-$index.$extension")
            index++
        }
        return candidate
    }

    private fun displayName(context: Context, uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
