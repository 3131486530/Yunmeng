package com.Yunmeng.love.feature.recycle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.NovelEntity
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow



/**
 * 回收站页。
 *
 * 对齐旧版 `RecycleBinPage`：作品与章节分两段列出，单条可恢复或彻底删除，
 * 顶部可清空整站；空站给空态提示。旧版工具栏的批量勾选（全选/反选/批量恢复/批量删除）
 * 由 ViewModel 的批量方法承载，界面本轮先给单条与清空入口。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecycleBinScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val viewModel: RecycleBinViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                RecycleBinViewModel(
                    novelDao = application.container.novelDao,
                    chapterDao = application.container.chapterDao,
                    readProgressDao = application.container.readProgressDao,
                    coverStore = application.container.coverStore,
                )
            }
        },
    )
    val books by viewModel.books.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = message?.let { stringResource(it) }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.consumeMessage()
        }
    }

    var confirmEmpty by remember { mutableStateOf(false) }
    var pendingBook by remember { mutableStateOf<NovelEntity?>(null) }
    var pendingChapter by remember { mutableStateOf<RecycleChapterRow?>(null) }
    var batchMode by rememberSaveable { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(setOf<Long>()) }
    var selectedChapterIds by remember { mutableStateOf(setOf<Long>()) }
    var confirmBatchDelete by remember { mutableStateOf(false) }

    // 批量模式的选中数覆盖作品与章节两段，全选时两段一起勾上。
    val selectedCount = selectedBookIds.size + selectedChapterIds.size
    val allSelected = (books.isNotEmpty() || chapters.isNotEmpty()) &&
        selectedBookIds.size == books.size &&
        selectedChapterIds.size == chapters.size
    val exitBatchMode = {
        batchMode = false
        selectedBookIds = emptySet()
        selectedChapterIds = emptySet()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.recycle_title),
                onBack = onBack,
                actions = {
                        if (!batchMode && (books.isNotEmpty() || chapters.isNotEmpty())) {
                            // 顶栏标题行只有 34dp 高，文字按钮的内容会被上下裁掉一半，统一改成与全站顶栏一致的图标按钮。
                            IconButton(onClick = { batchMode = true }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = stringResource(R.string.recycle_batch),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(onClick = { confirmEmpty = true }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = stringResource(R.string.recycle_empty_action),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (books.isEmpty() && chapters.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(horizontal = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.recycle_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.recycle_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        if (batchMode) {
                            RecycleBatchBar(
                                selectedCount = selectedCount,
                                allSelected = allSelected,
                                onSelectAll = {
                                    if (allSelected) {
                                        selectedBookIds = emptySet()
                                        selectedChapterIds = emptySet()
                                    } else {
                                        selectedBookIds = books.map { it.id }.toSet()
                                        selectedChapterIds = chapters.map { it.chapter.id }.toSet()
                                    }
                                },
                                onRestore = {
                                    if (selectedBookIds.isNotEmpty()) {
                                        viewModel.restoreBooks(selectedBookIds)
                                    }
                                    if (selectedChapterIds.isNotEmpty()) {
                                        viewModel.restoreChapters(chapters, selectedChapterIds)
                                    }
                                    exitBatchMode()
                                },
                                onDelete = { if (selectedCount > 0) confirmBatchDelete = true },
                                onExit = exitBatchMode,
                            )
                        }
                        LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                cacheWindow = LazyLayoutCacheWindow(ahead = 240.dp, behind = 120.dp),
                        ) {
                            if (books.isNotEmpty()) {
                                item(key = "section-books") {
                                    SectionHeader(
                                        title = stringResource(R.string.recycle_section_books),
                                        count = books.size,
                                    )
                                }
                                items(items = books, key = { "book-${it.id}" }) { book ->
                                    RecycleBookCard(
                                        book = book,
                                        selectionMode = batchMode,
                                        selected = selectedBookIds.contains(book.id),
                                        onToggleSelect = {
                                            selectedBookIds = if (selectedBookIds.contains(book.id)) {
                                                selectedBookIds - book.id
                                            } else {
                                                selectedBookIds + book.id
                                            }
                                        },
                                        onRestore = { viewModel.restoreBook(book.id) },
                                        onDelete = { pendingBook = book },
                                    )
                                }
                            }
                            if (chapters.isNotEmpty()) {
                                item(key = "section-chapters") {
                                    SectionHeader(
                                        title = stringResource(R.string.recycle_section_chapters),
                                        count = chapters.size,
                                    )
                                }
                                items(items = chapters, key = { "chapter-${it.chapter.id}" }) { row ->
                                    RecycleChapterCard(
                                        row = row,
                                        selectionMode = batchMode,
                                        selected = selectedChapterIds.contains(row.chapter.id),
                                        onToggleSelect = {
                                            selectedChapterIds = if (selectedChapterIds.contains(row.chapter.id)) {
                                                selectedChapterIds - row.chapter.id
                                            } else {
                                                selectedChapterIds + row.chapter.id
                                            }
                                        },
                                        onRestore = { viewModel.restoreChapter(row) },
                                        onDelete = { pendingChapter = row },
                                    )
                                }
                            }
                            item(key = "bottom-space") {
                                Box(modifier = Modifier.padding(bottom = 24.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmBatchDelete) {
        ExpressiveAlertDialog(
            onDismissRequest = { confirmBatchDelete = false },
            title = { Text(stringResource(R.string.recycle_batch_delete_confirm_title)) },
            text = {
                Text(stringResource(R.string.recycle_batch_delete_confirm_message, selectedCount))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmBatchDelete = false
                        if (selectedBookIds.isNotEmpty()) {
                            viewModel.deleteBooksPermanently(selectedBookIds)
                        }
                        if (selectedChapterIds.isNotEmpty()) {
                            viewModel.deleteChaptersPermanently(chapters, selectedChapterIds)
                        }
                        exitBatchMode()
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBatchDelete = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmEmpty) {
        ExpressiveAlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(stringResource(R.string.recycle_empty_confirm_title)) },
            text = { Text(stringResource(R.string.recycle_empty_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEmpty = false
                        viewModel.emptyRecycleBin()
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingBook?.let { book ->
        ExpressiveAlertDialog(
            onDismissRequest = { pendingBook = null },
            title = { Text(stringResource(R.string.recycle_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.recycle_delete_confirm_message,
                        book.title.ifBlank { stringResource(R.string.novel_untitled) },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingBook = null
                        viewModel.deleteBookPermanently(book.id)
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBook = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingChapter?.let { row ->
        ExpressiveAlertDialog(
            onDismissRequest = { pendingChapter = null },
            title = { Text(stringResource(R.string.recycle_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.recycle_delete_confirm_message,
                        row.chapter.title.ifBlank { stringResource(R.string.novel_untitled) },
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingChapter = null
                        viewModel.deleteChapterPermanently(row)
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingChapter = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/** 批量操作栏：与书架同款位置与密度，提供全选、批量恢复、批量彻底删除与退出。 */
@Composable
private fun RecycleBatchBar(
    selectedCount: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    onExit: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.bookshelf_selected_count, selectedCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onSelectAll) {
                Text(
                    text = stringResource(
                        if (allSelected) R.string.bookshelf_unselect_all else R.string.bookshelf_select_all,
                    ),
                )
            }
            TextButton(onClick = onRestore, enabled = selectedCount > 0) {
                Text(stringResource(R.string.recycle_batch_restore))
            }
            IconButton(onClick = onDelete, enabled = selectedCount > 0) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.recycle_delete_permanently),
                    tint = if (selectedCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            IconButton(onClick = onExit) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.bookshelf_exit_batch),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

@Composable
private fun RecycleBookCard(
    book: NovelEntity,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selectionMode) Modifier.clickable(onClick = onToggleSelect) else Modifier),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                }
                Text(
                    text = book.title.ifBlank { stringResource(R.string.novel_untitled) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(R.string.recycle_book_meta, book.chapterCount, book.wordCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = formatRecycleTime(book.deletedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (!selectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onRestore) {
                        Text(stringResource(R.string.recycle_restore))
                    }
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.recycle_delete_permanently))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecycleChapterCard(
    row: RecycleChapterRow,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selectionMode) Modifier.clickable(onClick = onToggleSelect) else Modifier),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    Checkbox(checked = selected, onCheckedChange = { onToggleSelect() })
                }
                Text(
                    text = row.chapter.title.ifBlank { stringResource(R.string.novel_untitled) },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = stringResource(
                    R.string.recycle_chapter_of,
                    row.bookTitle.ifBlank { stringResource(R.string.novel_untitled) },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                text = formatRecycleTime(row.chapter.deletedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (!selectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onRestore) {
                        Text(stringResource(R.string.recycle_restore))
                    }
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.recycle_delete_permanently))
                    }
                }
            }
        }
    }
}

/** 回收站里的时间只需精确到分钟，避免每张卡片都建 Formatter。 */
private val recycleTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

private fun formatRecycleTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return recycleTimeFormat.format(Date(timestamp))
}