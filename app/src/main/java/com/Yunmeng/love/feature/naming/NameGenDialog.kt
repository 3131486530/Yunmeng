@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import com.Yunmeng.love.core.naming.EntityNameGenerator
import com.Yunmeng.love.core.naming.GeneratedName
import com.Yunmeng.love.core.naming.LexiconCategory
import com.Yunmeng.love.core.naming.NameCategory
import com.Yunmeng.love.core.naming.NameGenSettings
import com.Yunmeng.love.core.naming.NameGender
import com.Yunmeng.love.core.naming.NameGenerator
import com.Yunmeng.love.core.naming.NameRole
import com.Yunmeng.love.core.naming.NameStyle
import com.Yunmeng.love.core.naming.PlaceKind
import com.Yunmeng.love.core.naming.TopCategory
import com.Yunmeng.love.core.naming.UserLexicon
import com.Yunmeng.love.core.naming.toTopCategories
import com.Yunmeng.love.ui.ExpressiveModalBottomSheet
import com.Yunmeng.love.ui.PillMultiSelector
import com.Yunmeng.love.ui.PillSelector
import kotlinx.coroutines.launch

/**
 * 游戏素材取名面板。
 *
 * 一级、二级分类都从词库分类表里读，用户在编辑器里增删改排序后，这里会跟着变。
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

    val categories by userLexicon.categories.collectAsStateWithLifecycle(
        initialValue = emptyList<LexiconCategory>(),
    )
    val tops = remember(categories) { categories.toTopCategories() }

    var topId by remember { mutableStateOf<String?>(null) }
    var leafId by remember { mutableStateOf<String?>(null) }
    val top: TopCategory? = tops.firstOrNull { it.id == topId } ?: tops.firstOrNull()
    val leaf: LexiconCategory? = top?.let { t ->
        t.children.firstOrNull { it.id == leafId } ?: t.children.firstOrNull()
    }
    /** 实际参与生成的分类：有子分类取子分类，否则用一级自身。 */
    val active: LexiconCategory? = leaf ?: categories.firstOrNull { it.id == top?.id }

    var style by remember { mutableStateOf(NameStyle.Medieval) }
    var gender by remember { mutableStateOf(NameGender.Any) }
    var surname by remember { mutableStateOf("") }
    var batch by remember { mutableStateOf<List<GeneratedName>>(emptyList()) }
    var restored by remember { mutableStateOf(false) }
    var showManager by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<LexiconCategory?>(null) }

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
        val target = active ?: return
        val names: List<GeneratedName> = if (target.id == "character") {
            NameGenerator.generate(
                styles = setOf(style),
                count = BATCH_SIZE,
                surname = surname,
                genders = setOf(gender),
                customSurnames = target.let { emptyList() },
                customFirst = target.prefixes,
                customSecond = target.suffixes,
            ).map { GeneratedName(it, "") }
        } else {
            val builtin = builtinOf(target.id)
            if (builtin != null) {
                EntityNameGenerator.generate(
                    category = builtin.first,
                    count = BATCH_SIZE,
                    place = builtin.second,
                    customPrefixes = target.prefixes,
                    customSuffixes = target.suffixes,
                )
            } else {
                // 自定义分类：和素材类一样用前缀 + 后缀组合
                EntityNameGenerator.generateCustom(
                    prefixes = target.prefixes,
                    suffixes = target.suffixes,
                    count = BATCH_SIZE,
                )
            }
        }
        if (names.isNotEmpty()) {
            val now = System.currentTimeMillis()
            dao.insertIgnore(
                names.map { GeneratedNameEntity(name = it.name, style = target.id, createdAt = now) },
            )
        }
        batch = names
    }

    LaunchedEffect(active?.id, active?.prefixes, active?.suffixes) {
        regenerate()
    }

    val editing = editingCategory
    if (editing != null) {
        LexiconContentEditor(
            category = editing,
            onDismiss = { prefixes, suffixes ->
                val updated = categories.map {
                    if (it.id == editing.id) it.copy(prefixes = prefixes, suffixes = suffixes) else it
                }
                scope.launch {
                    userLexicon.save(updated)
                    editingCategory = null
                }
            },
        )
        return
    }

    if (showManager) {
        LexiconManagerScreen(
            categories = categories,
            onCategoriesChanged = { updated ->
                scope.launch { userLexicon.save(updated) }
            },
            onEditContent = { editingCategory = it },
            onDismiss = { showManager = false },
        )
        return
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
                TextButton(onClick = { showManager = true }) {
                    Text(stringResource(R.string.name_gen_lexicon))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.name_gen_close))
                }
            }

            if (tops.isNotEmpty()) {
                PillSelector(
                    options = tops.map { it.id to it.title },
                    selected = top?.id ?: tops.first().id,
                    onSelect = { id ->
                        topId = id
                        leafId = null
                    },
                    compact = true,
                )
            }

            val children = top?.children.orEmpty()
            if (children.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                PillSelector(
                    options = children.map { it.id to it.title },
                    selected = leaf?.id ?: children.first().id,
                    onSelect = { id -> leafId = id },
                    compact = true,
                )
            }

            if (active?.id == "character") {
                Spacer(modifier = Modifier.height(12.dp))
                // 性别与风格放在同一行里，各自单选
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
                                    .clickable { onPick(item.name) }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = item.name,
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
}

/** 内置分类 id 映射回生成器参数；自定义分类返回 null。 */
private fun builtinOf(id: String): Pair<NameCategory, PlaceKind>? = when {
    id.startsWith("place_") -> {
        val kind = PlaceKind.ofKey(id.removePrefix("place_"))
        NameCategory.Place to kind
    }

    id == "realm" -> NameCategory.Realm to PlaceKind.Location
    id == "medicine" -> NameCategory.Medicine to PlaceKind.Location
    id == "herb" -> NameCategory.Herb to PlaceKind.Location
    id == "material" -> NameCategory.Material to PlaceKind.Location
    id == "equipment" -> NameCategory.Equipment to PlaceKind.Location
    else -> null
}

/** 每批素材数：两列三行，共六个。 */
private const val BATCH_SIZE = 6