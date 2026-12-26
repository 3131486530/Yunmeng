package com.Yunmeng.love.feature.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.Yunmeng.love.core.benchmark.BenchmarkTags
import com.Yunmeng.love.core.database.entity.ChapterEntity
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveAlertDialog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter



@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WriterScreen(
    novelId: Long,
    onBack: () -> Unit,
    onOpenChapter: (Long) -> Unit,
    onReadChapter: (Long) -> Unit,
    onOpenOutline: () -> Unit,
    onOpenGraph: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val container = application.container
    val viewModel: WriterViewModel = viewModel(
        key = "writer-$novelId",
        factory = viewModelFactory {
            initializer {
                WriterViewModel(
                    novelDao = container.novelDao,
                    chapterDao = container.chapterDao,
                    novelId = novelId,
                )
            }
        },
    )
    val novel by viewModel.novel.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var chapterTitle by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ChapterEntity?>(null) }

    val totalWords = remember(chapters) { chapters.sumOf { it.wordCount } }
    val untitledLabel = stringResource(R.string.novel_untitled)
    val novelTitleLabel = novel?.title?.takeIf { it.isNotBlank() } ?: untitledLabel

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
        floatingActionButton = {
            FloatingActionButton(onClick = {
                // 直接把按规则算好的「第 N 章 」带进输入框，看一眼就知道会叫什么名字
                chapterTitle = viewModel.defaultChapterTitle()
                showAddDialog = true
            }) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.writer_new_chapter),
                )
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = novelTitleLabel,
                subtitle = stringResource(R.string.novel_meta, chapters.size, totalWords),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenGraph) {
                        Icon(
                            imageVector = Icons.Filled.Hub,
                            contentDescription = stringResource(R.string.graph_entry),
                        )
                    }
                    IconButton(onClick = onOpenOutline) {
                        Icon(
                            imageVector = Icons.Filled.AccountTree,
                            contentDescription = stringResource(R.string.outline_entry),
                        )
                    }
                },
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (chapters.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.writer_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.writer_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(innerPadding).fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(items = chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                            ChapterCard(
                                chapter = chapter,
                                displayIndex = index + 1,
                                onClick = { onOpenChapter(chapter.id) },
                                onRead = { onReadChapter(chapter.id) },
                                onDelete = { pendingDelete = chapter },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ExpressiveAlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(text = stringResource(R.string.writer_new_chapter)) },
            text = {
                OutlinedTextField(
                    value = chapterTitle,
                    onValueChange = { chapterTitle = it },
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.writer_chapter_title_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val title = chapterTitle
                    showAddDialog = false
                    viewModel.addChapter(title) { createdId -> onOpenChapter(createdId) }
                }) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        ExpressiveAlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(text = stringResource(R.string.writer_delete_chapter)) },
            text = {
                val targetTitle = deleteTarget.title.takeIf { it.isNotBlank() } ?: untitledLabel
                Text(
                    text = stringResource(R.string.writer_delete_chapter_message, targetTitle),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    viewModel.deleteChapter(deleteTarget.id)
                }) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ChapterCard(
    chapter: ChapterEntity,
    displayIndex: Int,
    onClick: () -> Unit,
    onRead: () -> Unit,
    onDelete: () -> Unit,
) {
    val untitledLabel = stringResource(R.string.novel_untitled)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            // 压测锚点：macrobenchmark 用 By.res 点进第一张章节卡片
            .testTag(BenchmarkTags.CHAPTER_CARD),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = displayIndex.toString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chapter.title.takeIf { it.isNotBlank() } ?: untitledLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.writer_chapter_meta, chapter.wordCount, formatTime(chapter.updatedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onRead) {
                Icon(
                    imageVector = Icons.Filled.MenuBook,
                    contentDescription = stringResource(R.string.reader_read_chapter),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.writer_delete_chapter),
                )
            }
        }
    }
}

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatTime(epochMillis: Long): String =
    TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
