@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.Yunmeng.love.feature.kakuyomu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.Yunmeng.love.R
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationDetail
import com.Yunmeng.love.core.kakuyomu.KakuyomuPublicationGenre
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi


/**
 * 书籍化详情页。
 *
 * 与原作页来回跳：这里的「阅读原作」回到作品页，相关书籍则替换成本页的另一本书。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KakuyomuPublicationScreen(
    slug: String,
    initialTitle: String,
    onBack: () -> Unit,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    /** 点出版信息里的题材行：跳到书籍化列表的同一题材。 */
    onOpenGenre: (KakuyomuPublicationGenre) -> Unit = {},
    /** 点出版信息里的书系行：跳到书籍化列表的同一书系。 */
    onOpenLabel: (id: String, name: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val viewModel: KakuyomuPublicationViewModel =
        viewModel(key = slug, factory = kakuyomuPublicationViewModelFactory(slug = slug))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize()) {
        val headerTitleSource = when (val headerCurrent = state) {
            is KakuyomuPublicationUiState.Content -> headerCurrent.detail.title
            else -> initialTitle
        }
        val headerTitleKey = when (val headerCurrent = state) {
            is KakuyomuPublicationUiState.Content -> publicationTitleKey(headerCurrent.detail.slug)
            else -> ""
        }
        // 顶部书名走头部同一个书名键（按 slug 建，和列表、相关书籍横排完全同键），
        // 外面翻好的书名这里直接换字；详情还没翻好时先用列表传进来的书名，不掉回日文
        val translatedHeaderTitle = rememberCardText(headerTitleKey, headerTitleSource)
        val headerPublicationTitle = when {
            translatedHeaderTitle.isNotBlank() && translatedHeaderTitle != headerTitleSource -> translatedHeaderTitle
            initialTitle.isNotBlank() -> initialTitle
            else -> translatedHeaderTitle
        }.ifBlank { stringResource(R.string.kakuyomu_publications) }
            KakuyomuCompactTopBar(
                title = headerPublicationTitle,
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize(),
                ) {
                    when (val current = state) {
                        is KakuyomuPublicationUiState.Loading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }

                        is KakuyomuPublicationUiState.Failure -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = current.message.ifBlank {
                                    stringResource(R.string.kakuyomu_publication_failed)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            TextButton(onClick = viewModel::load) {
                                Text(text = stringResource(R.string.kakuyomu_retry))
                            }
                        }

                        is KakuyomuPublicationUiState.Content -> PublicationBody(
                            detail = current.detail,
                            onOpenWork = onOpenWork,
                            onOpenPublication = onOpenPublication,
                            onOpenGenre = onOpenGenre,
                            onOpenLabel = onOpenLabel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PublicationBody(
    detail: KakuyomuPublicationDetail,
    onOpenWork: (workId: String, title: String) -> Unit,
    onOpenPublication: (slug: String, title: String) -> Unit,
    onOpenGenre: (KakuyomuPublicationGenre) -> Unit = {},
    onOpenLabel: (id: String, name: String) -> Unit = { _, _ -> },
) {
    // 书名排在这批第一条：顶栏与正文大标题都用它，先翻这一条
    CardTextTranslator(items = publicationDetailTexts(detail), priorityCount = 1)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            PublicationHeader(detail = detail)
        }
        if (detail.introduction.isNotBlank()) {
            item(key = "intro") {
                PublicationIntro(introduction = detail.introduction, slug = detail.slug)
            }
        }
        if (detail.hasProductInfo) {
            item(key = "product") {
                ProductInfoCard(
                    detail = detail,
                    onOpenGenre = onOpenGenre,
                    onOpenLabel = onOpenLabel,
                )
            }
        }
        if (detail.hasSourceWork) {
            item(key = "source") {
                SourceWorkCard(detail = detail, onOpenWork = onOpenWork)
            }
        }
        if (detail.hasRelated) {
            item(key = "related") {
                RelatedSection(
                    publications = detail.relatedPublications,
                    onOpenPublication = onOpenPublication,
                )
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String, trailing: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (trailing.isNotBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
