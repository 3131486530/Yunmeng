@file:OptIn(ExperimentalMaterial3Api::class)

package com.Yunmeng.love.feature.naming

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.foundation.layout.size

/**
 * 词库分类管理：像大纲那样维护分类树。
 *
 * 每行是分类名（点击编辑它的词条），右侧可以升级、降级、删除；
 * 顶栏「新建」新增一个一级分类。层级只由 [LexiconCategory.parent] 决定。
 */
@Composable
fun LexiconManagerScreen(
    categories: List<LexiconCategory>,
    onCategoriesChanged: (List<LexiconCategory>) -> Unit,
    onEditContent: (LexiconCategory) -> Unit,
    onDismiss: () -> Unit,
) {
    val byId = remember(categories) { categories.associateBy { it.id } }
    // 在组合上下文先取好文案，供点击回调使用
    val newCategoryTitle = stringResource(R.string.name_lexicon_new_category)
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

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

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.fillMaxSize(),
        topBar = {
            KakuyomuCompactTopBar(
                title = stringResource(R.string.name_gen_lexicon),
                onBack = onDismiss,
                actions = {
                    TextButton(
                        onClick = {
                            val id = "c_" + System.currentTimeMillis()
                            onCategoriesChanged(
                                categories + LexiconCategory(
                                    id = id,
                                    title = newCategoryTitle,
                                ),
                            )
                        },
                    ) {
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = 24.dp,
            ),
        ) {
            items(items = categories.filter { isVisible(it) }, key = { it.id }) { category ->
                val depth = depthOf(category)
                val children = hasChildren(category)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (depth == 0) {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                        )
                        .clickable { onEditContent(category) }
                        .padding(
                            start = 12.dp + (depth * 16).dp,
                            end = 4.dp,
                            top = 8.dp,
                            bottom = 8.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (children) {
                        IconButton(
                            onClick = {
                                expanded = if (category.id in expanded) {
                                    expanded - category.id
                                } else {
                                    expanded + category.id
                                }
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = if (category.id in expanded) {
                                    Icons.Filled.ArrowUpward
                                } else {
                                    Icons.Filled.ArrowDownward
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.bodyMedium,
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
                    // 降级：挂到前面最近的同级分类下
                    IconButton(
                        onClick = {
                            val index = categories.indexOfFirst { it.id == category.id }
                            if (index <= 0) return@IconButton
                            val newParent = categories
                                .take(index)
                                .lastOrNull { it.parent == category.parent }
                                ?: return@IconButton
                            onCategoriesChanged(
                                categories.map {
                                    if (it.id == category.id) it.copy(parent = newParent.id) else it
                                },
                            )
                            expanded = expanded + newParent.id
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowDownward,
                            contentDescription = stringResource(R.string.name_lexicon_indent),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    // 升级：抬到父级的同级
                    IconButton(
                        onClick = {
                            val parentId = category.parent
                            if (parentId == null) return@IconButton
                            val parent = byId[parentId] ?: return@IconButton
                            onCategoriesChanged(
                                categories.map {
                                    if (it.id == category.id) it.copy(parent = parent.parent) else it
                                },
                            )
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ArrowUpward,
                            contentDescription = stringResource(R.string.name_lexicon_outdent),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            // 删除自身与全部后代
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
                        },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val id = "c_" + System.currentTimeMillis()
                            onCategoriesChanged(
                                categories + LexiconCategory(
                                    id = id,
                                    title = newCategoryTitle,
                                ),
                            )
                        }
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
                    Text(
                        text = stringResource(R.string.name_lexicon_new_category),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}