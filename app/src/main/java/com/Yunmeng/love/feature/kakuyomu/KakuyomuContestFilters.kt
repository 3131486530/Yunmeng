package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestOrder
import com.Yunmeng.love.core.kakuyomu.kakuyomuContestDepartmentTextOf
import com.Yunmeng.love.ui.ExpressiveFilterIconButton
import com.Yunmeng.love.ui.ExpressiveFilterSheet
import com.Yunmeng.love.ui.ExpressiveSectionTitle
import com.Yunmeng.love.ui.ExpressiveSheetChoiceRow

@Composable
internal fun ContestSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 关键词只在这台机器上筛已加载的赛事，站点没有搜索参数，所以边打边筛、不发请求
    KakuyomuCompactSearchField(
        value = value,
        onValueChange = onValueChange,
        placeholder = stringResource(R.string.kakuyomu_contest_search_hint),
        onClear = onClear,
        modifier = modifier,
    )
}
/** 顶栏年份筛选：点击后在顶部工具栏下方展开年份弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContestYearFilter(
    years: List<Int>,
    year: Int,
    onPick: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_year),
        active = year != 0,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_year),
        onDismissRequest = { expanded = false },
    ) {
        ExpressiveSheetChoiceRow(
            label = stringResource(R.string.kakuyomu_contest_year_all),
            selected = year == 0,
            onClick = {
                expanded = false
                onPick(0)
            },
        )
        years.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(R.string.kakuyomu_contest_year_header, item.toString()),
                selected = year == item,
                onClick = {
                    expanded = false
                    onPick(item)
                },
            )
        }
    }
}
/** 顶栏排序与部门筛选：点击后在顶部工具栏下方展开弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContestWorksFilter(
    order: KakuyomuContestOrder,
    onOrder: (KakuyomuContestOrder) -> Unit,
    category: Int,
    departments: List<Pair<Int, String>>,
    onCategory: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExpressiveFilterIconButton(
        onClick = { expanded = true },
        contentDescription = stringResource(R.string.kakuyomu_filter_order),
        active = category != 0,
    )
    ExpressiveFilterSheet(
        visible = expanded,
        title = stringResource(R.string.kakuyomu_filter_order),
        onDismissRequest = { expanded = false },
    ) {
        ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_order))
        KakuyomuContestOrder.entries.forEach { item ->
            ExpressiveSheetChoiceRow(
                label = stringResource(contestOrderLabelRes(item)),
                selected = order == item,
                onClick = { onOrder(item) },
            )
        }
        if (departments.isNotEmpty()) {
            ExpressiveSectionTitle(stringResource(R.string.kakuyomu_filter_department))
            ExpressiveSheetChoiceRow(
                label = stringResource(R.string.kakuyomu_contest_department_all),
                selected = category == 0,
                onClick = {
                    expanded = false
                    onCategory(0)
                },
            )
            departments.forEach { item ->
                ExpressiveSheetChoiceRow(
                    label = kakuyomuContestDepartmentTextOf(item.second),
                    selected = category == item.first,
                    onClick = {
                        expanded = false
                        onCategory(item.first)
                    },
                )
            }
        }
    }
}
