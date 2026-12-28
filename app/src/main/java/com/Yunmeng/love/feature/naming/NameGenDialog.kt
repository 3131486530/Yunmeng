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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
    var factionKind by remember { mutableStateOf(FactionKind.Gang) }
    var skillKind by remember { mutableStateOf(SkillKind.Active) }
    var enemyKind by remember { mutableStateOf(EnemyKind.Monster) }

    var style by remember { mutableStateOf(NameStyle.Classic) }
    var batch by remember { mutableStateOf<List<String>>(emptyList()) }
    var surname by remember { mutableStateOf("") }
    var givenLength by remember { mutableIntStateOf(0) }
    var gender by remember { mutableStateOf(NameGender.Any) }
    var role by remember { mutableStateOf(NameRole.Any) }
    var restored by remember { mutableStateOf(false) }

    // 首次打开沿用上次的人物设置，之后每次改动都写回
    LaunchedEffect(stored) {
        if (restored) return@LaunchedEffect
        restored = true
        style = NameStyle.ofKey(stored.styleKey)
        surname = stored.surname
        givenLength = stored.givenLength
        gender = NameGender.ofKey(stored.genderKey)
        role = NameRole.ofKey(stored.roleKey)
    }
    LaunchedEffect(style, surname, givenLength, gender, role) {
        if (!restored) return@LaunchedEffect
        namePreferences.save(
            NameGenSettings(
                styleKey = style.key,
                surname = surname,
                givenLength = givenLength,
                genderKey = gender.key,
                roleKey = role.key,
            ),
        )
    }

    suspend fun regenerate() {
            val exclude = dao.listNames().toSet()
            val names = if (category == NameCategory.Character) {
                NameGenerator.generate(
                    style = style,
                    count = BATCH_SIZE,
                    exclude = exclude,
                    surname = surname,
                    givenLength = givenLength,
                    gender = gender,
                    role = role,
                )
            } else {
                EntityNameGenerator.generate(
                    category = category,
                    count = BATCH_SIZE,
                    exclude = exclude,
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
    LaunchedEffect(category, factionKind, skillKind, enemyKind) {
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

            // 一级分类
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                NameCategory.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = category == item,
                        onClick = {
                            category = item
                            batch = emptyList()
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = NameCategory.entries.size,
                        ),
                        label = {
                            Text(
                                text = stringResource(item.categoryLabelRes()),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                }
            }

            // 二级分类
            when (category) {
                NameCategory.Faction -> KindsRow(
                    options = FactionKind.entries.map { it to stringResource(it.labelRes()) },
                    selected = factionKind,
                    onSelect = { factionKind = it; batch = emptyList() },
                )

                NameCategory.Skill -> KindsRow(
                    options = SkillKind.entries.map { it to stringResource(it.labelRes()) },
                    selected = skillKind,
                    onSelect = { skillKind = it; batch = emptyList() },
                )

                NameCategory.Enemy -> KindsRow(
                    options = EnemyKind.entries.map { it to stringResource(it.labelRes()) },
                    selected = enemyKind,
                    onSelect = { enemyKind = it; batch = emptyList() },
                )

                else -> Unit
            }

            if (category == NameCategory.Character) {
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NameStyle.entries.forEach { item ->
                        FilterChip(
                            selected = style == item,
                            onClick = { style = item },
                            label = { Text(stringResource(item.labelRes())) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = surname,
                    onValueChange = { input -> surname = input.take(4) },
                    label = { Text(stringResource(R.string.name_gen_surname)) },
                    placeholder = { Text(stringResource(R.string.name_gen_surname_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.name_gen_given_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to R.string.name_gen_given_any,
                        1 to R.string.name_gen_given_one,
                        2 to R.string.name_gen_given_two,
                    ).forEach { (value, labelRes) ->
                        FilterChip(
                            selected = givenLength == value,
                            onClick = { givenLength = value },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.name_gen_gender_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        NameGender.Any to R.string.name_gen_gender_any,
                        NameGender.Male to R.string.name_gen_gender_male,
                        NameGender.Female to R.string.name_gen_gender_female,
                    ).forEach { (value, labelRes) ->
                        FilterChip(
                            selected = gender == value,
                            onClick = { gender = value },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.name_gen_role_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        NameRole.Any to R.string.name_gen_role_any,
                        NameRole.Elder to R.string.name_gen_role_elder,
                        NameRole.Villain to R.string.name_gen_role_villain,
                        NameRole.Youth to R.string.name_gen_role_youth,
                        NameRole.FemaleElder to R.string.name_gen_role_female_elder,
                    ).forEach { (value, labelRes) ->
                        FilterChip(
                            selected = role == value,
                            onClick = { role = value },
                            label = { Text(stringResource(labelRes)) },
                        )
                    }
                }
            }

            if (batch.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.name_gen_batch),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    batch.forEach { name ->
                        AssistChip(
                            // 点名字直接插入正文，比复制粘贴少一步
                            onClick = { onPick(name) },
                            label = { Text(name) },
                        )
                    }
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

/** 二级分类一行内的分段按钮。 */
@Composable
private fun <T> KindsRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Spacer(modifier = Modifier.height(10.dp))
    // 势力有八项，分两行排，避免挤出屏幕
    options.chunked(4).forEach { rowItems ->
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            rowItems.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = rowItems.size),
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                        )
                    },
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}

private fun NameCategory.categoryLabelRes(): Int = when (this) {
    NameCategory.Character -> R.string.name_cat_character
    NameCategory.Place -> R.string.name_cat_place
    NameCategory.Faction -> R.string.name_cat_faction
    NameCategory.Skill -> R.string.name_cat_skill
    NameCategory.Enemy -> R.string.name_cat_enemy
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
    NameStyle.Classic -> R.string.name_style_classic
    NameStyle.Elegant -> R.string.name_style_elegant
    NameStyle.Japanese -> R.string.name_style_japanese
    NameStyle.Fantasy -> R.string.name_style_fantasy
    NameStyle.Modern -> R.string.name_style_modern
}

private const val BATCH_SIZE = 12