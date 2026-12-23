package com.Yunmeng.love.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.text.TextMetrics
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun EditorScreen(
    novelId: Long,
    chapterId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val application = LocalContext.current.applicationContext as YunmengApplication
    val container = application.container
    val viewModel: EditorViewModel = viewModel(
        key = "editor-$novelId-$chapterId",
        factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    novelDao = container.novelDao,
                    chapterDao = container.chapterDao,
                    novelId = novelId,
                    chapterId = chapterId,
                )
            }
        },
    )
    val chapter by viewModel.chapter.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val saveState by viewModel.saveState.collectAsStateWithLifecycle()

    val wordCount = remember(draft) { TextMetrics.countWords(draft) }
    val wordCountLabel = stringResource(R.string.editor_word_count, wordCount)
    val statusText = when (saveState) {
        SaveState.Idle -> ""
        SaveState.Pending -> stringResource(R.string.editor_status_pending)
        SaveState.Saving -> stringResource(R.string.editor_status_saving)
        SaveState.Saved -> stringResource(R.string.editor_status_saved)
    }
    val metaText = remember(wordCountLabel, statusText) {
        listOf(wordCountLabel, statusText).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val editorTitleLabel = stringResource(R.string.editor_title)
    val chapterTitleLabel = chapter?.title?.takeIf { it.isNotBlank() } ?: editorTitleLabel

    val leaveEditor = {
        viewModel.saveNow()
        onBack()
    }
    BackHandler(onBack = leaveEditor)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = chapterTitleLabel,
                subtitle = metaText,
                onBack = leaveEditor,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val scrollState = rememberScrollState()
                BasicTextField(
                    value = draft,
                    onValueChange = viewModel::onDraftChange,
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxWidth()
                        .imePadding()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 30.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.editor_placeholder),
                                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 30.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }
        }
    }
}