package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.kakuyomu.KakuyomuEpisodeContent
import com.Yunmeng.love.core.reader.ReaderEntryIntent
import com.Yunmeng.love.core.reader.ReaderPositionStore
import com.Yunmeng.love.core.reader.ReadingEntry
import com.Yunmeng.love.core.reader.ReadingSession
import com.Yunmeng.love.feature.reader.EditorReaderPagedBody
import com.Yunmeng.love.feature.reader.rememberEditorReaderTextStyles

/**
 * 轻小说正文阅读：与章节编辑器的阅读模式完全同源，正文样式、分页、翻页交互、页码位置都取同一套，
 * 非简体正文自动翻译后直接替换原文，不弹任何面板。
 *
 * 阅读位置只有一条链路：
 * 1. 进入这一话时同步从 [ReaderPositionStore] 读到上次页码，不依赖任何异步初值；
 * 2. 分页结果一到，[ReadingSession] 结算一次，直接定位到上次页码；
 * 3. 用户真的翻页时才写回，先写内存立即生效，apply() 不阻塞渲染线程。
 *
 * 因此不存在「先定位到 0 再被覆盖」的时序，也没有末页占位推断与 ViewModel 复用带来的过期初值。
 */
@Composable
internal fun EpisodeReaderBody(
    content: KakuyomuEpisodeContent,
    workId: String,
    episodeId: String,
    text: String,
    onPageTurned: (Int) -> Unit,
    onOpenEpisode: (workId: String, episodeId: String, title: String) -> Unit,
    onTapBody: () -> Unit,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val context = LocalContext.current
    // 正文排版完全取写作台章节编辑器的偏好，轻小说阅读不再有自己的排版口径。
    val editorStyle by application.container.editorPreferences.style
        .collectAsStateWithLifecycle(initialValue = EditorStyle())
    val readerStyles = rememberEditorReaderTextStyles(chapterText = text, style = editorStyle)
    // 会话按话创建、不按正文创建：原文换成译文只是重排，不能连阅读位置一起换掉。
    val session = remember(workId, episodeId) {
        // 换话是换路由、换新的阅读页实例，续读意图按话 id 暂存一次再取走：
        // 从上一话末页翻过来就从第一页开始，从下一话第一页翻回去就停在末页；
        // 没有意图（自己点开这一话、从目录进入）才按这一话记住的页码进入。
        val intent = ReaderEntryIntent.consume(episodeId)
        ReadingSession(
            workId = workId,
            contentId = episodeId,
            restoredPage = if (intent == ReadingEntry.Restore) {
                ReaderPositionStore.read(context, workId, episodeId)
            } else {
                null
            },
            entryIntent = intent,
        )
    }
    EditorReaderPagedBody(
        styledChapter = readerStyles.styledChapter,
        bodyStyle = readerStyles.bodyStyle,
        style = editorStyle,
        lineRuleColor = readerStyles.lineRuleColor,
        // 页码由正文组件自己读：翻页只重组正文，这一层不跟着重跑。
        pageIndexProvider = { session.pageIndex },
        emptyText = stringResource(R.string.reader_chapter_empty),
        // 首屏快分页只在落点确定是第一页时打开：跨话回翻上一话要停末页、续读要落回记住的页码，
        // 这两种都依赖完整页数，仍旧等整话排完再上屏。
        allowHeadPages = !session.isReady(episodeId) &&
            session.entryIntent != ReadingEntry.LastPage &&
            (session.entryIntent == ReadingEntry.FirstPage || session.restoredPage == null),
        onPaginated = { paginated ->
            session.onPaginated(episodeId, paginated)
            if (session.pages.isNotEmpty()) {
                // 结算出来的这一页就是屏幕上正在显示的那一页，直接记下来。
                // 以前只有「用户翻页成功」才写盘，跨话翻到上一话后停在末页而不翻，这一话就被当成没读过，
                // 返回后再进来还是原来那一话，要再翻一次才记上。
                val settled = session.pageIndex
                if (ReaderPositionStore.read(context, workId, episodeId) != settled) {
                    ReaderPositionStore.save(context, workId, episodeId, settled)
                }
                // 结算页就是屏幕上显示的那一页，无论阅读位置有没有变化都要对账一次进度：
                // 位置存储早就记着这一话的页码时，如果跟着跳过回调，跨话回到这一话就不会被记成
                // 「读到这一话」，继续阅读于是仍进原来那一话。
                onPageTurned(settled)
            }
        },
        onRequestPage = { delta ->
            // 分页没就绪时不能当成翻到边界，否则一进页面就被带去下一话。
            if (session.pages.isNotEmpty()) {
                val target = session.turn(delta)
                if (target != null) {
                    ReaderPositionStore.save(context, workId, episodeId, target)
                    onPageTurned(target)
                } else {
                    val next = content.next
                    val previous = content.previous
                    when {
                        delta > 0 && next != null -> {
                            // 连续阅读从末页翻到下一话：下一话从第一页开始，不接着这一话记着的页码
                            ReaderEntryIntent.request(next.id, ReadingEntry.FirstPage)
                            onOpenEpisode(workId, next.id, next.title)
                        }
                        delta < 0 && previous != null -> {
                            // 连续阅读从第一页翻回上一话：上一话停在末页
                            ReaderEntryIntent.request(previous.id, ReadingEntry.LastPage)
                            onOpenEpisode(workId, previous.id, previous.title)
                        }
                    }
                }
            }
        },
        onTapBody = onTapBody,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = editorStyle.horizontalPaddingDp.dp,
        // 上下留白、页码位置与阅读页完全一致，底部留白同样不取章节编辑器的。
        verticalPadding = 16.dp,
        footerHeight = 26.dp,
        bottomPadding = 0.dp,
        footer = { index, count ->
            Row(
                modifier = Modifier.fillMaxWidth().height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(
                        R.string.reader_page_position,
                        index + 1,
                        count.coerceAtLeast(1),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}
