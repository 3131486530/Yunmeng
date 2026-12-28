@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import com.Yunmeng.love.core.naming.EntityNameGenerator
import com.Yunmeng.love.core.naming.NameCategory
import com.Yunmeng.love.core.naming.NameGenSettings
import com.Yunmeng.love.core.naming.NameGender
import com.Yunmeng.love.core.naming.NameGenerator
import com.Yunmeng.love.core.naming.NameRole
import com.Yunmeng.love.core.naming.NameStyle
import com.Yunmeng.love.core.naming.PlaceKind
import com.Yunmeng.love.ui.ExpressiveModalBottomSheet
import com.Yunmeng.love.ui.PillChips
import com.Yunmeng.love.ui.PillMultiSelector
import com.Yunmeng.love.ui.PillSelector
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.combinedClickable
import android.widget.Toast
import com.Yunmeng.love.core.naming.GeneratedName
import androidx.compose.ui.unit.sp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import com.Yunmeng.love.core.naming.UserLexicon
import com.Yunmeng.love.core.naming.LexiconEntry
import androidx.compose.ui.text.style.TextAlign

/**
 * 游戏素材取名面板。
 *
 * 一级分类选素材类型，地名、敌人、武者另有二级分类；人物保留风格与性别。
 * 点名字直接插入正文。
 */
@Composable
fun NameGenDialog(
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as YunmengApplication
    val dao = application.container.generatedNameDao
    val namePreferences = application.container.namePreferences
    val userLexicon = application.container.userLexicon
    val scope = rememberCoroutineScope()
    val stored by namePreferences.settings.collectAsStateWithLifecycle(
        initialValue = NameGenSettings(),
    )

    var category by remember { mutableStateOf(NameCategory.Character) }
    var placeKind by remember { mutableStateOf(PlaceKind.Location) }

    var style by remember { mutableStateOf(NameStyle.Medieval) }
    var gender by remember { mutableStateOf(NameGender.Any) }
    var surname by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf<List<GeneratedName>>(emptyList()) }
    var restored by remember { mutableStateOf(false) }
    var showLexiconEditor by remember { mutableStateOf(false) }
    val lexicon by userLexicon.entries.collectAsStateWithLifecycle(initialValue = emptyMap())
    val lexiconKey = UserLexicon.keyOf(category, placeKind)
    val customEntry = lexicon[lexiconKey] ?: LexiconEntry()
    // 编辑器默认展示内置词库；已自定义过则展示自定义内容
    val builtinPool = remember(category, placeKind) {
        EntityNameGenerator.builtinPool(category, placeKind)
    }
    val builtinCharacter = remember(style) { NameGenerator.builtinCharacterPool(style) }

    LaunchedEffect(stored) {
        if (restored) return@LaunchedEffect
        restored = true
        style = NameStyle.ofKey(stored.styleKey)
        gender = NameGender.ofKey(stored.genderKey)
        surname = stored.surname
    }
    LaunchedEffect(style, gender, surname) {
        if (!restored) return@LaunchedEffect
        namePreferences.save(
            NameGenSettings(
                styleKey = style.key,
                surname = surname,
                givenLength = 0,
                genderKey = gender.key,
                roleKey = NameRole.Any.key,
            ),
        )
    }

    suspend fun regenerate() {
        val names = if (category == NameCategory.Character) {
            NameGenerator.generate(
                styles = setOf(style),
                count = BATCH_SIZE,
                surname = surname,
                genders = setOf(gender),
                customSurnames = customEntry.surnames,
                customFirst = customEntry.prefixes,
                customSecond = customEntry.suffixes,
            ).map { GeneratedName(it, "") }
        } else {
            EntityNameGenerator.generate(
                category = category,
                count = BATCH_SIZE,
                place = placeKind,
                customPrefixes = customEntry.prefixes,
                customSuffixes = customEntry.suffixes,
            )
        }
        if (names.isNotEmpty()) {
            val now = System.currentTimeMillis()
            dao.insertIgnore(
                names.map {
                    GeneratedNameEntity(name = it.name, style = category.key, createdAt = now)
                },
            )
        }
        // 只保证同批不重复：跨批允许重复，这样换一批永远点得动
        batch = names
    }

    // 切换分类自动出一批，素材原地替换，不清空避免闪一下
    LaunchedEffect(category, placeKind, customEntry) {
        regenerate()
    }

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.name_gen_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showLexiconEditor = true }) {
                    Text(stringResource(R.string.name_gen_lexicon))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.name_gen_close))
                }
            }

            // 一级分类：九项，放不下一行，用可换行胶囊
            PillSelector(
                options = NameCategory.entries.map { it to stringResource(it.categoryLabelRes()) },
                selected = category,
                onSelect = { category = it },
                compact = true,
            )

            // 二级分类
            if (category == NameCategory.Place) {
                Spacer(modifier = Modifier.height(10.dp))
                PillSelector(
                    options = PlaceKind.entries.map { it to stringResource(it.labelRes()) },
                    selected = placeKind,
                    onSelect = { placeKind = it },
                    compact = true,
                )
            }

            if (category == NameCategory.Character) {
                Spacer(modifier = Modifier.height(12.dp))
                // 性别与风格放在同一行里，各自单选：一行会同时亮一个性别和一个风格
                PillMultiSelector(
                    options = listOf(
                        NameGender.Any.key to stringResource(R.string.name_gen_gender_any),
                        NameGender.Male.key to stringResource(R.string.name_gen_gender_male),
                        NameGender.Female.key to stringResource(R.string.name_gen_gender_female),
                        NameStyle.Medieval.key to stringResource(R.string.name_style_medieval),
                        NameStyle.NearModern.key to stringResource(R.string.name_style_near_modern),
                        NameStyle.Japanese.key to stringResource(R.string.name_style_japanese),
                    ),
                    selected = setOf(gender.key, style.key),
                    onToggle = { key ->
                        when (key) {
                            NameGender.Any.key, NameGender.Male.key, NameGender.Female.key ->
                                gender = NameGender.ofKey(key)

                            else -> style = NameStyle.ofKey(key)
                        }
                    },
                    compact = true,
                )
            }

            if (batch.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.name_gen_batch),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                // 固定三列，九个名字排成三行；点名字直接插入正文
                batch.chunked(2).forEach { rowNames ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowNames.forEach { item ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .combinedClickable(
                                        onClick = { onPick(item.name) },
                                        onLongClick = {
                                            // 长按看说明；人物没有说明，不弹提示
                                            if (item.description.isNotBlank()) {
                                                Toast.makeText(
                                                    context,
                                                    "${item.name}\n${item.description}",
                                                    Toast.LENGTH_LONG,
                                                ).show()
                                            }
                                        },
                                    )
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = item.name,
                                    // 固定 15sp；放不下就换到第二行，名字始终完整显示
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                    maxLines = 2,
                                    softWrap = true,
                                    overflow = TextOverflow.Visible,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        repeat(2 - rowNames.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Button(onClick = { scope.launch { regenerate() } }) {
                    Text(stringResource(R.string.name_gen_regenerate))
                }
            }
        }
    }

    if (showLexiconEditor) {
        LexiconEditorDialog(
            title = stringResource(category.categoryLabelRes()) +
                if (category == NameCategory.Place) " · " + stringResource(placeKind.labelRes()) else "",
            isCharacter = category == NameCategory.Character,
            initialPrefixes = (customEntry.prefixes.ifEmpty {
                if (category == NameCategory.Character) builtinCharacter.second else builtinPool.first
            }).joinToString("\n"),
            initialSuffixes = (customEntry.suffixes.ifEmpty {
                if (category == NameCategory.Character) builtinCharacter.third else builtinPool.second
            }).joinToString("\n"),
            initialSurnames = (customEntry.surnames.ifEmpty { builtinCharacter.first }).joinToString("\n"),
            canReset = !customEntry.isEmpty,
            onReset = {
                scope.launch {
                    userLexicon.save(lexiconKey, "", "", "")
                    showLexiconEditor = false
                }
            },
            onDismiss = { showLexiconEditor = false },
            onConfirm = { prefixes, suffixes, surnames ->
                scope.launch {
                    userLexicon.save(lexiconKey, prefixes, suffixes, surnames)
                    showLexiconEditor = false
                }
            },
        )
    }
}

/** 词库编辑：前缀与后缀各一栏，填了就替换内置词库，留空则用内置。 */
@Composable
private fun LexiconEditorDialog(
    title: String,
    isCharacter: Boolean,
    initialPrefixes: String,
    initialSuffixes: String,
    initialSurnames: String,
    canReset: Boolean,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (prefixes: String, suffixes: String, surnames: String) -> Unit,
) {
    var prefixes by remember(initialPrefixes) { mutableStateOf(initialPrefixes) }
    var suffixes by remember(initialSuffixes) { mutableStateOf(initialSuffixes) }
    var surnames by remember(initialSurnames) { mutableStateOf(initialSurnames) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.name_lexicon_title, title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.name_lexicon_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isCharacter) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = surnames,
                        onValueChange = { surnames = it },
                        label = { Text(stringResource(R.string.name_lexicon_surname)) },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 6,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = prefixes,
                    onValueChange = { prefixes = it },
                    label = {
                        Text(
                            stringResource(
                                if (isCharacter) R.string.name_lexicon_first else R.string.name_lexicon_prefix,
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = suffixes,
                    onValueChange = { suffixes = it },
                    label = {
                        Text(
                            stringResource(
                                if (isCharacter) R.string.name_lexicon_second else R.string.name_lexicon_suffix,
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(prefixes, suffixes, surnames) }) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            Row {
                if (canReset) {
                    TextButton(onClick = onReset) {
                        Text(stringResource(R.string.name_lexicon_reset))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        },
    )
}

/** 每批素材数：两列三行，共六个。 */
private const val BATCH_SIZE = 6

private fun NameCategory.categoryLabelRes(): Int = when (this) {
    NameCategory.Character -> R.string.name_cat_character
    NameCategory.Place -> R.string.name_cat_place
    NameCategory.Realm -> R.string.name_cat_realm
    NameCategory.Medicine -> R.string.name_cat_medicine
    NameCategory.Herb -> R.string.name_cat_herb
    NameCategory.Material -> R.string.name_cat_material
    NameCategory.Equipment -> R.string.name_cat_equipment
}

private fun PlaceKind.labelRes(): Int = when (this) {
    PlaceKind.Location -> R.string.name_place_location
    PlaceKind.Scene -> R.string.name_place_scene
    PlaceKind.Dungeon -> R.string.name_place_dungeon
    PlaceKind.Faction -> R.string.name_place_faction
    PlaceKind.Skill -> R.string.name_place_skill
    PlaceKind.Aura -> R.string.name_place_aura
    PlaceKind.Monster -> R.string.name_place_monster
}
