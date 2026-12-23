package com.Yunmeng.love.feature.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.core.text.TextMetrics
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import kotlinx.coroutines.launch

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
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()

    val editorPreferences = remember(application) { EditorPreferences(application) }
    val editorStyle by editorPreferences.style.collectAsStateWithLifecycle(initialValue = EditorStyle())
    val scope = rememberCoroutineScope()

    var showRename by remember { mutableStateOf(false) }
    var showStyle by remember { mutableStateOf(false) }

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

    val bodyStyle = MaterialTheme.typography.bodyLarge.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = editorStyle.fontSizeSp.sp,
        lineHeight = (editorStyle.fontSizeSp * editorStyle.lineHeightMultiplier).sp,
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier,
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                title = chapterTitleLabel,
                subtitle = metaText,
                onBack = leaveEditor,
                actions = {
                    IconButton(onClick = viewModel::undo, enabled = canUndo) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = stringResource(R.string.editor_undo),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = viewModel::redo, enabled = canRedo) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = stringResource(R.string.editor_redo),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { showRename = true }) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.editor_rename),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    TextButton(onClick = { showStyle = true }) {
                        Text(
                            text = stringResource(R.string.editor_style_short),
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                },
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
                    textStyle = bodyStyle,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { innerTextField ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.editor_placeholder),
                                    style = bodyStyle,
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

    if (showRename) {
        RenameChapterDialog(
            initialTitle = chapterTitleLabel,
            onDismiss = { showRename = false },
            onConfirm = { title ->
                viewModel.renameChapter(title)
                showRename = false
            },
        )
    }

    if (showStyle) {
        EditorStyleDialog(
            style = editorStyle,
            onStepFontSize = { delta -> scope.launch { editorPreferences.stepFontSize(delta) } },
            onStepLineHeight = { delta -> scope.launch { editorPreferences.stepLineHeight(delta) } },
            onReset = { scope.launch { editorPreferences.reset() } },
            onDismiss = { showStyle = false },
        )
    }
}

@Composable
private fun RenameChapterDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_rename_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text(stringResource(R.string.editor_rename_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
            ) {
                Text(stringResource(R.string.editor_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_rename_cancel))
            }
        },
    )
}

@Composable
private fun EditorStyleDialog(
    style: EditorStyle,
    onStepFontSize: (Int) -> Unit,
    onStepLineHeight: (Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_style_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_font_size, style.fontSizeSp),
                    canDecrease = style.fontSizeSp > EditorStyle.MIN_FONT_SIZE,
                    canIncrease = style.fontSizeSp < EditorStyle.MAX_FONT_SIZE,
                    onDecrease = { onStepFontSize(-1) },
                    onIncrease = { onStepFontSize(1) },
                )
                StyleStepperRow(
                    label = stringResource(R.string.editor_style_line_height, style.lineHeightMultiplier),
                    canDecrease = style.lineHeightMultiplier > EditorStyle.MIN_LINE_HEIGHT + 0.001f,
                    canIncrease = style.lineHeightMultiplier < EditorStyle.MAX_LINE_HEIGHT - 0.001f,
                    onDecrease = { onStepLineHeight(-EditorStyle.LINE_HEIGHT_STEP) },
                    onIncrease = { onStepLineHeight(EditorStyle.LINE_HEIGHT_STEP) },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.editor_style_reset))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.editor_style_close))
            }
        },
    )
}

@Composable
private fun StyleStepperRow(
    label: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDecrease, enabled = canDecrease) {
                Text(stringResource(R.string.editor_style_decrease))
            }
            TextButton(onClick = onIncrease, enabled = canIncrease) {
                Text(stringResource(R.string.editor_style_increase))
            }
        }
    }
}
