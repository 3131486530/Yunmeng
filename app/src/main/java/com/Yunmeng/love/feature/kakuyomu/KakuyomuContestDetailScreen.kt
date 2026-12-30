@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi

/**
 * 赛事要项。
 *
 * 报名前真正要看的一页：件数、截止、募集部门按站点顺序摆；站点正文（奖金、资格、评选方法等）
 * 不再铺在这一页，留在站点页里看。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuContestDetailScreen(
    slug: String,
    initialTitle: String,
    closed: Boolean,
    onBack: () -> Unit,
    onOpenWorks: (slug: String, title: String, category: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuContestDetailViewModel = viewModel(
        key = "contest-detail-$slug",
        factory = KakuyomuContestDetailViewModelFactory(
            slug = slug,
            initialTitle = initialTitle,
            closed = closed,
        ),
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val detail = state.detail

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = modifier.fillMaxSize(),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
            KakuyomuCompactTopBar(
                // 顶栏显示赛事本身的标题，不再挂固定的「赛事详情」
                title = rememberCardText(
                    contestDetailTitleKey(detail?.slug ?: slug),
                    detail?.title?.takeIf { it.isNotBlank() } ?: initialTitle,
                ),
                onBack = onBack,
            )
            // 赛事名排在这批的第一条：顶栏和正文标题都用它，先翻这一条
            CardTextTranslator(items = contestDetailCardTexts(detail), priorityCount = 1)
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    when {
                        state.loading -> item(key = "loading") { LoadingRow() }
                        detail == null -> item(key = "error") {
                            ErrorRow(
                                message = state.error.ifEmpty { stringResource(R.string.kakuyomu_contest_detail_failed) },
                                onRetry = viewModel::retry,
                            )
                        }
                        else -> {
                            item(key = "head") {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    if (detail.coverUrl.isNotEmpty()) {
                                        ContestPoster(url = detail.coverUrl)
                                        Spacer(Modifier.height(12.dp))
                                    }
                                    Text(
                                        text = rememberCardText(
                                            contestDetailTitleKey(detail.slug),
                                            detail.title,
                                        ).ifEmpty { initialTitle },
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        detail.statuses.forEach { status ->
                                            ContestStatusBadge(status)
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        if (detail.hasWorkCount) {
                                            Text(
                                                text = stringResource(R.string.kakuyomu_contest_work_count, detail.workCountText),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (detail.hasDeadline) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(
                                                R.string.kakuyomu_contest_detail_deadline,
                                                rememberCardText(
                                                    contestDetailDeadlineKey(detail.slug),
                                                    detail.deadlineLabel,
                                                ),
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    if (detail.hasHeadline) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = rememberCardText(
                                                contestDetailHeadlineKey(detail.slug),
                                                detail.headline,
                                            ),
                                            style = MaterialTheme.typography.titleMedium,
                                        )
                                    }
                                    detail.intro.forEachIndexed { index, line ->
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = rememberCardText(
                                                contestDetailIntroKey(detail.slug, index),
                                                line,
                                            ),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                            if (detail.hasDepartments) {
                                item(key = "departments-title") {
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_detail_departments),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                }
                                item(key = "departments-hint") {
                                    Text(
                                        text = stringResource(R.string.kakuyomu_contest_detail_department_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                                items(detail.departments, key = { "dept-${it.number}" }) { department ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(12.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clickable { onOpenWorks(detail.slug, detail.title, department.number) }
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = rememberCardText(
                                                        contestDepartmentNameKey(detail.slug, department.number),
                                                        department.name,
                                                    ),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                                if (department.description.isNotEmpty()) {
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = rememberCardText(
                                                            contestDepartmentDescKey(
                                                                detail.slug,
                                                                department.number,
                                                            ),
                                                            department.description,
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 3,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
