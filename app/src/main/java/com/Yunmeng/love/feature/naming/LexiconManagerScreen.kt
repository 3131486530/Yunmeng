@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.naming.LexiconCategory
import com.Yunmeng.love.feature.kakuyomu.KakuyomuCompactTopBar
import com.Yunmeng.love.ui.ExpressiveMenuGroup
import com.Yunmeng.love.ui.ExpressiveMenuItem
import com.Yunmeng.love.ui.ExpressiveMenuItemShape
import com.Yunmeng.love.ui.ExpressiveMenuSheet

/**
 * 词库分类管理：像大纲那样维护分类树。
 *
 * 点击分类名进入内容编辑；长按弹出底部面板，做改名、上移、下移、新建子分类、升级、降级、删除。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LexiconManagerScreen(
    categories: List<LexiconCategory>,
    onCategoriesChanged: (List<LexiconCategory>) -> Unit,
    onEditContent: (LexiconCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    val byId = remember(categories) { categories.associateBy { it.id } }
    val newCategoryTitle = stringResource(R.string.name_lexicon_new_category)
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var menuTarget by remember { mutableStateOf<LexiconCategory?>(null) }
    var renameTarget by remember { mutableStateOf<LexiconCategory?>(null) }
    var renameText by remember { mutableStateOf("") }

    fun depthOf(category: LexiconCategory): Int {
        var depth = 0
        var parent = category.parent
        while (parent != null) {
            depth++
            parent = byId[parent]?.parent
        }
        return depth
    }

    fun isVisible(category: LexiconCategory): Boolean {
        var parent = category.parent
        while (parent != null) {
            if (parent !in expanded) return false
            parent = byId[parent]?.parent
        }
        return true
    }

    fun hasChildren(category: LexiconCategory): Boolean = categories.any { it.parent == category.id }

    fun addCategory(parent: String? = null) {
        val id = "c_" + System.currentTimeMillis()
        val created = LexiconCategory(id = id, title = newCategoryTitle, parent = parent)
        val updated = if (parent == null) {
            categories + created
        } else {
            val lastChild = categories.indexOfLast { it.parent == parent }
            val insertAt = if (lastChild >= 0) {
                lastChild + 1
            } else {
                categories.indexOfFirst { it.id == parent }.let { if (it >= 0) it + 1 else categories.size }
            }
            categories.toMutableList().apply { add(insertAt, created) }
        }
        onCategoriesChanged(updated)
        if (parent != null) expanded = expanded + parent
    }

    fun indent(category: LexiconCategory) {
        val index = categories.indexOfFirst { it.id == category.id }
        if (index <= 0) return
        val newParent = categories.take(index).lastOrNull { it.parent == category.parent } ?: return
        onCategoriesChanged(
            categories.map { if (it.id == category.id) it.copy(parent = newParent.id) else it },
        )
        expanded = expanded + newParent.id
    }

    fun outdent(category: LexiconCategory) {
        val parentId = category.parent ?: return
        val parent = byId[parentId] ?: return
        onCategoriesChanged(
            categories.map { if (it.id == category.id) it.copy(parent = parent.parent) else it },
        )
    }

    fun delete(category: LexiconCategory) {
        val toRemove = mutableSetOf(category.id)
        var changed = true
        while (changed) {
            changed = false
            categories.forEach { item ->
                val parent = item.parent
                if (parent != null && parent in toRemove && item.id !in toRemove) {
                    toRemove += item.id
                    changed = true
                }
            }
        }
        onCategoriesChanged(categories.filterNot { it.id in toRemove })
    }

    /** 同级之间上移或下移：整块（自身 + 子孙）一起挪。 */
    fun moveSibling(category: LexiconCategory, delta: Int) {
        val parentId = category.parent
        val siblings = categories.filter { it.parent == parentId }
        val index = siblings.indexOfFirst { it.id == category.id }
        val targetIndex = index + delta
        if (index < 0 || targetIndex !in siblings.indices) return
        val other = siblings[targetIndex]

        fun blockOf(id: String): List<LexiconCategory> {
            val start = categories.indexOfFirst { it.id == id }
            if (start < 0) return emptyList()
            val ids = mutableSetOf(id)
            var end = start
            var i = start + 1
            while (i < categories.size) {
                val p = categories[i].parent
                if (p != null && p in ids) {
                    ids += categories[i].id
                    end = i
                    i++
                } else {
                    break
                }
            }
            return categories.subList(start, end + 1).toList()
        }

        val blockA = blockOf(category.id)
        val blockB = blockOf(other.id)
        if (blockA.isEmpty() || blockB.isEmpty()) return

        val result = categories.toMutableList()
        val startA = result.indexOfFirst { it.id == category.id }
        val startB = result.indexOfFirst { it.id == other.id }
        if (startA < startB) {
            result.subList(startA, startA + blockA.size).clear()
            val newStartB = result.indexOfFirst { it.id == other.id }
            result.addAll(newStartB + blockB.size, blockA)
        } else {
            result.subList(startB, startB + blockB.size).clear()
            val newStartA = result.indexOfFirst { it.id == category.id }
            result.addAll(newStartA, blockB)
        }
        onCategoriesChanged(result.toList())
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.fillMaxSize(),
        topBar = {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.name_gen_lexicon),
                onBack = onDismiss,
                actions = {
                    TextButton(onClick = { addCategory() }) {
                        Text(stringResource(R.string.name_lexicon_new))
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
        ) {
            items(items = categories.filter { isVisible(it) }, key = { it.id }) { category ->
                val depth = depthOf(category)
                val children = hasChildren(category)
                val shape = RoundedCornerShape(if (depth == 0) 14.dp else 10.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 缩进放在形状外面：层级越深卡片越窄，与大纲的多级节点一致
                        .padding(start = (depth * 18).dp, top = 3.dp, bottom = 3.dp)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            width = 1.dp,
                            color = if (depth == 0) {
                                MaterialTheme.colorScheme.outlineVariant
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            },
                            shape = shape,
                        )
                        .combinedClickable(
                            onClick = { onEditContent(category) },
                            onLongClick = { menuTarget = category },
                        )
                        .padding(
                            start = 12.dp,
                            end = 6.dp,
                            top = if (depth == 0) 12.dp else 9.dp,
                            bottom = if (depth == 0) 12.dp else 9.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.title,
                            style = if (depth == 0) {
                                MaterialTheme.typography.bodyLarge
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            fontWeight = if (depth == 0) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.name_lexicon_count,
                                category.prefixes.size,
                                category.suffixes.size,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (children) {
                        IconButton(
                            onClick = {
                                expanded = if (category.id in expanded) {
                                    expanded - category.id
                                } else {
                                    expanded + category.id
                                }
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = if (category.id in expanded) {
                                    Icons.Filled.KeyboardArrowDown
                                } else {
                                    Icons.Filled.KeyboardArrowRight
                                },
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { addCategory() }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(text = newCategoryTitle, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }

    // 长按弹出的操作面板
    val target = menuTarget
    if (target != null) {
        val siblings = categories.filter { it.parent == target.parent }
        val siblingIndex = siblings.indexOfFirst { it.id == target.id }
        val actions = buildList {
            add(stringResource(R.string.name_lexicon_rename) to {
                renameTarget = target
                renameText = target.title
                menuTarget = null
            })
            if (siblingIndex > 0) {
                add(stringResource(R.string.name_lexicon_move_up) to {
                    moveSibling(target, -1)
                    menuTarget = null
                })
            }
            if (siblingIndex >= 0 && siblingIndex < siblings.lastIndex) {
                add(stringResource(R.string.name_lexicon_move_down) to {
                    moveSibling(target, 1)
                    menuTarget = null
                })
            }
            add(stringResource(R.string.name_lexicon_add_child) to {
                addCategory(parent = target.id)
                menuTarget = null
            })
            if (siblingIndex > 0) {
                add(stringResource(R.string.name_lexicon_indent) to {
                    indent(target)
                    menuTarget = null
                })
            }
            if (target.parent != null) {
                add(stringResource(R.string.name_lexicon_outdent) to {
                    outdent(target)
                    menuTarget = null
                })
            }
            add(stringResource(R.string.action_delete) to {
                delete(target)
                menuTarget = null
            })
        }

        ExpressiveMenuSheet(expanded = true, onDismissRequest = { menuTarget = null }) {
            ExpressiveMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                actions.forEachIndexed { index, (label, action) ->
                    ExpressiveMenuItem(
                        onClick = action,
                        text = { Text(label) },
                        shape = ExpressiveMenuItemShape(index, actions.size),
                    )
                }
            }
        }
    }

    // 改名对话框
    val renaming = renameTarget
    if (renaming != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.name_lexicon_rename)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = renameText.trim()
                        if (name.isNotEmpty()) {
                            onCategoriesChanged(
                                categories.map {
                                    if (it.id == renaming.id) it.copy(title = name) else it
                                },
                            )
                        }
                        renameTarget = null
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}