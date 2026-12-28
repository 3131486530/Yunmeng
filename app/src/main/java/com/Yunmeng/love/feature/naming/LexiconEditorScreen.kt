package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.core.editor.EditorFontCatalog
import com.Yunmeng.love.core.editor.EditorPreferences
import com.Yunmeng.love.core.editor.EditorStyle
import com.Yunmeng.love.feature.editor.rememberEditorBodyTextStyle
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import androidx.compose.ui.res.stringResource

/**
 * 词库编辑全屏页。
 *
 * 编辑区直接用章节编辑器的正文样式与同一个 BasicTextField 写法，字体、字号、行高、字间距、
 * 缩进都跟写作台一致，不再另起一套弹窗样式。
 * 词条之间用顿号分隔，保存时按顿号或换行切分。
 */
@Composable
fun LexiconEditorScreen(
    title: String,
    isCharacter: Boolean,
    initialPrefixes: String,
    initialSuffixes: String,
    initialSurnames: String,
    onDismiss: () -> Unit,
    onSave: (prefixes: String, suffixes: String, surnames: String) -> Unit,
) {
    val context = LocalContext.current
    val editorPreferences = remember(context) { EditorPreferences(context) }
    val editorStyle by editorPreferences.style.collectAsStateWithLifecycle(initialValue = EditorStyle())
    val fontFamily = remember(context, editorStyle.fontId) {
        EditorFontCatalog.familyOf(context, editorStyle.fontId)
    }
    val bodyStyle: TextStyle = rememberEditorBodyTextStyle(
        style = editorStyle,
        fontFamily = fontFamily,
        color = MaterialTheme.colorScheme.onSurface,
    )

    var surnames by remember(initialSurnames) { mutableStateOf(TextFieldValue(initialSurnames)) }
    var prefixes by remember(initialPrefixes) { mutableStateOf(TextFieldValue(initialPrefixes)) }
    var suffixes by remember(initialSuffixes) { mutableStateOf(TextFieldValue(initialSuffixes)) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.fillMaxSize(),
        topBar = {
            KakuyomuCompactTopBar(
                title = title,
                onBack = onDismiss,
                actions = {
                    TextButton(
                        onClick = { onSave(prefixes.text, suffixes.text, surnames.text) },
                    ) {
                        Text(stringResource(R.string.action_confirm))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = editorStyle.horizontalPaddingDp.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.name_lexicon_separator_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isCharacter) {
                LexiconField(
                    label = stringResource(R.string.name_lexicon_surname),
                    value = surnames,
                    onValueChange = { surnames = it },
                    bodyStyle = bodyStyle,
                )
            }
            LexiconField(
                label = stringResource(
                    if (isCharacter) R.string.name_lexicon_first else R.string.name_lexicon_prefix,
                ),
                value = prefixes,
                onValueChange = { prefixes = it },
                bodyStyle = bodyStyle,
            )
            LexiconField(
                label = stringResource(
                    if (isCharacter) R.string.name_lexicon_second else R.string.name_lexicon_suffix,
                ),
                value = suffixes,
                onValueChange = { suffixes = it },
                bodyStyle = bodyStyle,
            )
        }
    }
}

@Composable
private fun LexiconField(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    bodyStyle: TextStyle,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(12.dp),
                )
                .padding(12.dp),
            textStyle = bodyStyle,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
        )
    }
}