package com.Yunmeng.love.feature.recycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.recycle_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (books.isNotEmpty() || chapters.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) {
                            Text(stringResource(R.string.recycle_empty_action))
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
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

    if (confirmEmpty) {
        AlertDialog(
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
        AlertDialog(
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
        AlertDialog(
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
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = book.title.ifBlank { stringResource(R.string.novel_untitled) },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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

@Composable
private fun RecycleChapterCard(
    row: RecycleChapterRow,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = row.chapter.title.ifBlank { stringResource(R.string.novel_untitled) },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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

/** 回收站里的时间只需精确到分钟，避免每张卡片都建 Formatter。 */
private val recycleTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

private fun formatRecycleTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return recycleTimeFormat.format(Date(timestamp))
}