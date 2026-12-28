@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Yunmeng.love.R
import com.Yunmeng.love.YunmengApplication
import com.Yunmeng.love.core.naming.EnemyKind
import com.Yunmeng.love.core.naming.EntityNameGenerator
import com.Yunmeng.love.core.naming.FactionKind
import com.Yunmeng.love.core.naming.NameCategory
import com.Yunmeng.love.core.naming.NameGenSettings
import com.Yunmeng.love.core.naming.NameGender
import com.Yunmeng.love.core.naming.NameGenerator
import com.Yunmeng.love.core.naming.NameRole
import com.Yunmeng.love.core.naming.NameStyle
import com.Yunmeng.love.core.naming.SkillKind
import com.Yunmeng.love.ui.ExpressiveModalBottomSheet
import kotlinx.coroutines.launch
import com.Yunmeng.love.core.database.entity.GeneratedNameEntity
import androidx.compose.material3.ExperimentalMaterial3Api
import com.Yunmeng.love.ui.PillChips
import com.Yunmeng.love.ui.PillSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Box
import com.Yunmeng.love.ui.PillMultiSelector
import com.Yunmeng.love.core.naming.PlaceKind

/**
 * 随机取名面板。
 *
 * 一级分类选命名对象（人物 / 地名 / 势力 / 技能 / 敌人），势力、技能、敌人另有二级分类。
 * 人物保留风格、姓氏、字数、性别、角色定位；其余类别用词库直接组合。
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
    val scope = rememberCoroutineScope()
    val stored by namePreferences.settings.collectAsStateWithLifecycle(
        initialValue = NameGenSettings(),
    )

    var category by remember { mutableStateOf(NameCategory.Character) }
    var placeKind by remember { mutableStateOf(PlaceKind.Location) }
    var factionKind by remember { mutableStateOf(FactionKind.Gang) }
    var skillKind by remember { mutableStateOf(SkillKind.Active) }
    var enemyKind by remember { mutableStateOf(EnemyKind.Monster) }

    var style by remember { mutableStateOf(NameStyle.NearModern) }
    var batch by remember { mutableStateOf<List<String>>(emptyList()) }
    var surname by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(NameGender.Any) }
    var restored by remember { mutableStateOf(false) }

    // 首次打开沿用上次的人物设置，之后每次改动都写回
    LaunchedEffect(stored) {
        if (restored) return@LaunchedEffect
        restored = true
        style = NameStyle.ofKey(stored.styleKey)
        surname = stored.surname
        gender = NameGender.ofKey(stored.genderKey)
    }
    LaunchedEffect(style, surname, gender) {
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
            // 不再把库里全部历史名字当排除集：那样词库组合迟早被耗尽，
            // 表现为点换一批越来越难出、最后干脆空白。批内去重由生成器自己保证。
            val exclude = emptySet<String>()
            val names = if (category == NameCategory.Character) {
                NameGenerator.generate(
                    styles = setOf(style),
                    count = BATCH_SIZE,
                    exclude = exclude,
                    surname = surname,
                    genders = setOf(gender),
                )
            } else {
                EntityNameGenerator.generate(
                    category = category,
                    count = BATCH_SIZE,
                    exclude = exclude,
                    place = placeKind,
                    faction = factionKind,
                    skill = skillKind,
                    enemy = enemyKind,
                )
            }
            if (names.isNotEmpty()) {
                val now = System.currentTimeMillis()
                dao.insertIgnore(
                    names.map { GeneratedNameEntity(name = it, style = category.key, createdAt = now) },
                )
            }
            batch = names
    }

    // 切换分类自动出一批，省得每次都要先点一下按钮
    LaunchedEffect(category, placeKind, factionKind, skillKind, enemyKind) {
        regenerate()
    }

    ExpressiveModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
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
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.name_gen_close))
                }
            }

            // 一级分类：自绘胶囊滑块
            PillSelector(
                options = NameCategory.entries.map { it to stringResource(it.categoryLabelRes()) },
                selected = category,
                onSelect = { category = it },
            )

            // 二级分类
            when (category) {
                NameCategory.Place -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    PillSelector(
                        options = PlaceKind.entries.map { it to stringResource(it.labelRes()) },
                        selected = placeKind,
                        onSelect = { placeKind = it },
                    )
                }

                NameCategory.Faction -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    PillSelector(
                        options = FactionKind.entries.map { it to stringResource(it.labelRes()) },
                        selected = factionKind,
                        onSelect = { factionKind = it },
                        compact = true,
                    )
                }

                NameCategory.Skill -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    PillSelector(
                        options = SkillKind.entries.map { it to stringResource(it.labelRes()) },
                        selected = skillKind,
                        onSelect = { skillKind = it },
                    )
                }

                NameCategory.Enemy -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    PillSelector(
                        options = EnemyKind.entries.map { it to stringResource(it.labelRes()) },
                        selected = enemyKind,
                        onSelect = { enemyKind = it },
                    )
                }

                else -> Unit
            }

            if (category == NameCategory.Character) {
                Spacer(modifier = Modifier.height(12.dp))
                // 性别与风格放在同一行里，各自单选：一行会同时亮一个性别和一个风格
                PillMultiSelector(
                    options = listOf(
                        NameGender.Any.key to stringResource(R.string.name_gen_gender_any),
                        NameGender.Male.key to stringResource(R.string.name_gen_gender_male),
                        NameGender.Female.key to stringResource(R.string.name_gen_gender_female),
                        NameStyle.NearModern.key to stringResource(R.string.name_style_near_modern),
                        NameStyle.Medieval.key to stringResource(R.string.name_style_medieval),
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
                batch.chunked(3).forEach { rowNames ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowNames.forEach { name ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .clickable { onPick(name) }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(3 - rowNames.size) {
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

private fun NameCategory.categoryLabelRes(): Int = when (this) {
    NameCategory.Character -> R.string.name_cat_character
    NameCategory.Place -> R.string.name_cat_place
    NameCategory.Faction -> R.string.name_cat_faction
    NameCategory.Skill -> R.string.name_cat_skill
    NameCategory.Enemy -> R.string.name_cat_enemy
}

private fun PlaceKind.labelRes(): Int = when (this) {
    PlaceKind.Location -> R.string.name_place_location
    PlaceKind.Scene -> R.string.name_place_scene
    PlaceKind.Dungeon -> R.string.name_place_dungeon
}

private fun FactionKind.labelRes(): Int = when (this) {
    FactionKind.Gang -> R.string.name_faction_gang
    FactionKind.Escort -> R.string.name_faction_escort
    FactionKind.Gym -> R.string.name_faction_gym
    FactionKind.Family -> R.string.name_faction_family
    FactionKind.Government -> R.string.name_faction_government
    FactionKind.Sect -> R.string.name_faction_sect
    FactionKind.Order -> R.string.name_faction_order
    FactionKind.HolyLand -> R.string.name_faction_holy_land
}

private fun SkillKind.labelRes(): Int = when (this) {
    SkillKind.Passive -> R.string.name_skill_passive
    SkillKind.Active -> R.string.name_skill_active
}

private fun EnemyKind.labelRes(): Int = when (this) {
    EnemyKind.Monster -> R.string.name_enemy_monster
    EnemyKind.Demon -> R.string.name_enemy_demon
    EnemyKind.Weird -> R.string.name_enemy_weird
}

private fun NameStyle.labelRes(): Int = when (this) {
    NameStyle.NearModern -> R.string.name_style_near_modern
    NameStyle.Medieval -> R.string.name_style_medieval
    NameStyle.Japanese -> R.string.name_style_japanese
}

private const val BATCH_SIZE = 9