package com.Yunmeng.love.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.cover.CoverStore
import com.Yunmeng.love.core.database.dao.ChapterDao
import com.Yunmeng.love.core.database.dao.NovelDao
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.core.text.ChapterTitleRule
import java.io.InputStream
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

/**
 * 书架视图模型。
 *
 * 除作品的增删改外，承担本地文本导入：导入的作品按整篇正文建一个章节，
 * 字数与章节数同步写入作品记录，保证书架卡片与统计页一致。
 */
class BookshelfViewModel(
    private val novelDao: NovelDao,
    private val chapterDao: ChapterDao,
    private val coverStore: CoverStore,
    /** 新建作品时用的内置默认封面。 */
    private val defaultCover: (() -> InputStream?)? = null,
) : ViewModel() {

    private val _notice = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** 轻提示：重名、保存失败等。 */
    val notice: SharedFlow<String> = _notice.asSharedFlow()
    private val _coverResult = MutableSharedFlow<Boolean>(extraBufferCapacity = 4)

    /** 封面写入结果：true 表示已换成新封面，false 表示这张图读不出来。 */
    val coverResult: SharedFlow<Boolean> = _coverResult.asSharedFlow()

    private val _loaded = MutableStateFlow(false)

    /**
     * 书架是否已经读到过第一批数据。
     *
     * 启动时 Room 的首次查询是异步的，若直接拿空列表渲染空态，会先闪一屏「还没有创建小说」
     * 再跳到真实书架；界面据此在读到数据前只留白，不展示空态引导。
     */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    val novels: StateFlow<List<NovelEntity>> = novelDao.observeAll()
        .map { list -> list.filterNot { it.title == com.Yunmeng.love.core.naming.LexiconCatalog.DRAFT_NOVEL_TITLE } }
        .onEach { _loaded.value = true }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    init {
        // 启动时把上次没清干净的词库草稿真正删掉，避免长期堆积
        viewModelScope.launch {
            runCatching {
                novelDao.observeAllIncludingDeleted().first()
                    .filter { it.title == com.Yunmeng.love.core.naming.LexiconCatalog.DRAFT_NOVEL_TITLE }
                    .forEach { novelDao.deleteById(it.id) }
            }
        }
    }

    fun createNovel(
        title: String,
        author: String = "",
        cover: (() -> InputStream?)? = null,
        onCreated: (Long) -> Unit = {},
    ) {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            // 作品名唯一：同名的未删除作品已存在就不新建
            val duplicated = novelDao.observeAllIncludingDeleted().first()
                .any { it.title == trimmedTitle && it.deletedAt == 0L }
            if (duplicated) {
                _notice.tryEmit("已有同名作品：$trimmedTitle")
                return@launch
            }
            val novelId = novelDao.upsert(
                NovelEntity(
                    title = trimmedTitle,
                    author = author.trim(),
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            // 新建作品默认带好第一章：从书架点进来就能直接写，不必先手动建章
            val seeded = seedFirstChapter(novelId = novelId, now = now)
            if (seeded) onCreated(novelId)
            // 没选封面就用内置默认封面
            val source = cover ?: defaultCover ?: return@launch
            val name = coverStore.save(novelId = novelId, previous = null, open = source)
            if (name == null) {
                _coverResult.tryEmit(false)
                return@launch
            }
            novelDao.setCoverName(id = novelId, coverName = name, now = now)
        }
    }

    /**
     * 新建作品时落下的第一章。
     *
     * 标题统一走 [ChapterTitleRule]，与创作台、编辑器的新建规则完全一致（「第1章 」）；
     * 落库后把章节数与字数写回作品行，书架列表不用等进编辑器才显示统计。
     */
    private suspend fun seedFirstChapter(novelId: Long, now: Long): Boolean {
        runCatching {
            chapterDao.upsert(
                ChapterEntity(
                    novelId = novelId,
                    title = ChapterTitleRule.nextTitle(emptyList()),
                    content = "",
                    position = 0,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        }.onFailure { return false }
        val novel = novelDao.findById(novelId) ?: return true
        novelDao.update(
            novel.copy(
                chapterCount = chapterDao.countOf(novelId),
                wordCount = chapterDao.totalWordCount(novelId),
                updatedAt = now,
            ),
        )
        return true
    }

    /**
     * 保存用户选中的封面。
     *
     * 选图给到的是 content:// 一次性授权，进程重启后即失效，所以立刻把字节复制进
     * 应用私有目录，数据库只记录文件名：既不会因为授权失效而白块，也不会因为
     * 沙盒路径变化而失联。
     */
    fun attachCover(novelId: Long, open: () -> InputStream?) {
        viewModelScope.launch {
            val novel = novelDao.findByIdIncludingDeleted(novelId)
            val name = coverStore.save(novelId = novelId, previous = novel?.coverUrl, open = open)
            if (name == null) {
                _coverResult.tryEmit(false)
                return@launch
            }
            novelDao.setCoverName(id = novelId, coverName = name, now = System.currentTimeMillis())
            _coverResult.tryEmit(true)
        }
    }

    /** 清除封面：先断开数据库引用再删文件，界面不会指向已删除的图片。 */
    fun clearCover(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.setCoverName(id = novel.id, coverName = null, now = System.currentTimeMillis())
            coverStore.delete(novel.coverUrl)
        }
    }

    /**
     * 从本地文本导入作品。
     *
     * 文件名去掉扩展名作为作品名，整篇正文作为唯一章节「正文」写入，
     * 空内容直接忽略，避免产生零字作品。
     */
    fun importNovel(fileName: String, content: String) {
        val text = content.trim()
        if (text.isEmpty()) return
        val title = fileName.substringBeforeLast('.').trim().ifEmpty { "未命名作品" }
        val now = System.currentTimeMillis()
        // 整本塞进一章会让单行正文远超游标窗口，导入时按章节标题拆开，没有标题就按长度切分
        val chapters = splitImportedChapters(text)
        val totalWords = chapters.sumOf { it.second.length }
        viewModelScope.launch {
            val novelId = novelDao.upsert(
                NovelEntity(
                    title = title,
                    wordCount = totalWords,
                    chapterCount = chapters.size,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            chapters.forEachIndexed { index, (chapterTitle, body) ->
                chapterDao.upsert(
                    ChapterEntity(
                        novelId = novelId,
                        title = chapterTitle,
                        content = body,
                        position = index,
                        wordCount = body.length,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
            }
        }
    }

    fun togglePinned(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.setPinned(id = novel.id, pinned = !novel.isPinned, now = System.currentTimeMillis())
        }
    }

    /** 把作品移入回收站：与旧版一致，删除先入回收站，由用户在回收站里彻底删除。 */
    fun deleteNovel(novel: NovelEntity) {
        viewModelScope.launch {
            novelDao.moveToRecycleBin(id = novel.id, now = System.currentTimeMillis())
        }
    }

    /** 批量把选中作品移入回收站。 */
    fun deleteNovels(ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            novelDao.moveToRecycleBinBatch(ids = ids.toList(), now = System.currentTimeMillis())
        }
    }
}

/** 单章最多容纳的字数，超过就继续切分，保证单行正文远小于游标窗口上限。 */
/**
 * 整本识别不到任何章节标题时，按这个字数兜底切分，否则整本会变成一章。
 */
private const val IMPORT_FALLBACK_CHARS = 20_000

/**
 * 单章绝对上限。正常情况下按标题拆出来的章节不受任何字数限制，
 * 只有极端情况（整本一章且无标题）才用这个值兜底，避免单行超过数据库游标窗口。
 */
private const val IMPORT_HARD_LIMIT_CHARS = 500_000

/**
 * 强章节标记：第X章/节/回/卷/篇/部/集/话/幕、Chapter N、序章番外尾声等。
 *
 * 这类写法本身就是章节名，句末带「？」「！」也照样是标题，
 * 例如「第2章 我不会是反派吧？」不能被当成正文句子排除。
 */
private val STRONG_CHAPTER_TITLE = Regex(
    "^[\\s\\u3000]*(" +
        "第[\\s\\u3000]*[0-9０-９零〇一二三四五六七八九十百千万两]+[\\s\\u3000]*[章节回卷篇部集话幕][^\\n]{0,40}|" +
        "[Cc]hapter[\\s]*[0-9０-９]+[^\\n]{0,40}|" +
        "序章[^\\n]{0,10}|序言[^\\n]{0,10}|楔子[^\\n]{0,10}|序幕[^\\n]{0,10}|" +
        "尾声[^\\n]{0,10}|终章[^\\n]{0,10}|后记[^\\n]{0,10}|尾记[^\\n]{0,10}|番外[^\\n]{0,15}" +
        ")[\\s\\u3000]*$",
)

/**
 * 弱章节标记：纯数字或数字加分隔符。这类写法与正文的「2025年夏天……」容易混，
 * 所以额外要求整行不以句末标点收尾。
 */
private val WEAK_CHAPTER_TITLE = Regex(
    "^[\\s\\u3000]*(" +
        // 001迷茫 一：序号与标题之间没有任何分隔，靠位数区分正文里的年份
        "[0-9０-９]{1,3}(?![0-9０-９])[^\\n]{0,25}|" +
        // 1234、20250101 这类纯数字序号
        "[0-9０-９]{1,6}|" +
        // 1. 开端、001、相遇
        "[0-9０-９]{1,6}[\\s\\u3000]*[.、,，:：][^\\n]{0,40}|" +
        // 001 穿越啦
        "[0-9０-９]{1,6}[\\s\\u3000]+[^\\n]{0,40}" +
        ")[\\s\\u3000]*$",
)

/**
 * 弱标记的唯一排除项：句号。
 *
 * 强标记（第X章、Chapter N、序章番外等）本身已经能确认是章节，结尾带感叹号、括号都不影响；
 * 弱标记（数字开头）只排除句号收尾的叙述句，避免把「3个人走了进来。」误当标题。
 */
/**
 * 弱标记（数字开头）的行尾排除项。
 *
 * 句号、百分号、问号结尾的短行更像叙述句或数据行，不当章节；
 * 强标记（第X章、Chapter N、序章番外）不受这里影响，带问号照样是章节。
 */
private val WEAK_TAIL_EXCLUDES = setOf('。', '%', '％', '？', '?')

/**
 * 把导入的整本文本拆成多章。
 *
 * 识别到章节标题就严格按标题切分，章节多长都不再二次切割；
 * 只有整本一个标题都没识别到时，才按 [IMPORT_FALLBACK_CHARS] 兜底切分。
 */
private fun splitImportedChapters(text: String): List<Pair<String, String>> {
    val blocks = mutableListOf<Pair<String?, StringBuilder>>()
    var currentTitle: String? = null
    var buffer = StringBuilder()

    fun flush() {
        if (buffer.isNotBlank()) blocks += currentTitle to buffer
        buffer = StringBuilder()
    }

    for (line in text.lines()) {
        // 行首缩进与空行一律丢掉：显示层会按段落统一补缩进和空行，
        // 原文自带的缩进会让排版误判为「已经缩进过的行」而不再补空行。
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        val isChapterTitle = trimmed.length <= 50 &&
            (
                // 强标记不看结尾标点：第1章 穿越啦！ 也算章节
                STRONG_CHAPTER_TITLE.matches(trimmed) ||
                    (trimmed.lastOrNull() !in WEAK_TAIL_EXCLUDES &&
                        WEAK_CHAPTER_TITLE.matches(trimmed))
                )
        if (isChapterTitle) {
            flush()
            currentTitle = trimmed
        } else {
            if (buffer.isNotEmpty()) buffer.append('\n')
            buffer.append(trimmed)
        }
    }
    flush()

    val hasAnyTitle = blocks.any { it.first != null }
    val limit = if (hasAnyTitle) IMPORT_HARD_LIMIT_CHARS else IMPORT_FALLBACK_CHARS

    val out = mutableListOf<Pair<String, String>>()
    blocks.forEachIndexed { index, (blockTitle, sb) ->
        val body = sb.toString().trim()
        if (body.isEmpty()) return@forEachIndexed
        val title = blockTitle ?: "第${index + 1}章"
        if (body.length <= limit) {
            out += title to body
            return@forEachIndexed
        }
        var offset = 0
        var part = 1
        while (offset < body.length) {
            val end = minOf(offset + limit, body.length)
            out += "$title（$part）" to body.substring(offset, end)
            offset = end
            part++
        }
    }
    return out.ifEmpty { listOf("第1章" to text) }
}
