package com.Yunmeng.love.feature.kakuyomu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.Yunmeng.love.core.kakuyomu.KakuyomuClient
import com.Yunmeng.love.core.kakuyomu.KakuyomuContest
import com.Yunmeng.love.core.kakuyomu.KakuyomuContestStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 后台补页的上限：站点实测结果公布共 4 页 141 场，留足余量防止站点改版后无限翻。 */
private const val MAX_CLOSED_FILL_PAGES = 12

/** 结果公布按年分段：老赛事一年比一年多，段头点一下就能收起不看的年份。 */
data class KakuyomuContestYearGroup(
    val year: String,
    val contests: List<KakuyomuContest>,
)

/**
 * 赛事总览的状态。
 *
 * 两栏各自独立取数：进行中那一栏挂了不该连着结果公布一起白屏，
 * 结果公布翻页失败也只影响页脚，不让已经看到的名单消失。
 */
data class KakuyomuContestsState(
    val keyword: String = "",
    val open: List<KakuyomuContest> = emptyList(),
    val openLoading: Boolean = false,
    val openError: String = "",
    val closed: List<KakuyomuContest> = emptyList(),
    val closedPage: Int = 0,
    val closedHasNext: Boolean = false,
    val closedLoading: Boolean = false,
    val closedLoadingMore: Boolean = false,
    val closedError: String = "",
    val closedMoreError: String = "",
    val year: Int = 0,
    val collapsedYears: Set<String> = emptySet(),
) {
    val keywordActive: Boolean get() = keyword.isNotBlank()

    /**
     * 进行中的赛事：还能报名的排在前面，评选中（已经报不上名）的靠后。
     * 同一段内保持站点给的顺序，段内没有值得再排的依据。
     */
    val visibleOpen: List<KakuyomuContest>
        get() {
            val kept = open.filter { matches(it) }
            if (kept.size < 2) return kept
            return kept.sortedBy { if (it.inApplicationPeriod) 0 else 1 }
        }

    /** 关键词只筛结果公布这一栏之后剩下的年份分组，空年份不占位。 */
    val closedGroups: List<KakuyomuContestYearGroup>
        get() {
            val kept = closed.filter { matches(it) }
                .filter { year == 0 || it.closedDate?.year == year }
            if (kept.isEmpty()) return emptyList()
            return kept
                .sortedWith(compareByDescending<KakuyomuContest> { it.closedDate?.toEpochDay() ?: Long.MIN_VALUE })
                .groupBy { it.closedYear.ifEmpty { "—" } }
                .map { (yearKey, items) -> KakuyomuContestYearGroup(yearKey, items) }
        }

    /** 年份快捷筛选：站点已结束赛事的全部年份，后台补页拉全，不只看首页那两年。 */
    val years: List<Int>
        get() = closed.mapNotNull { it.closedDate?.year }.distinct().sortedDescending()

    /** 两栏都筛空才给「换个词」的说明；只是一栏空就只在该栏里说。 */
    val openEmpty: Boolean get() = !openLoading && openError.isEmpty() && visibleOpen.isEmpty()

    val closedEmpty: Boolean get() = !closedLoading && closedError.isEmpty() && closedGroups.isEmpty()

    val openMatched: Int get() = visibleOpen.size

    val closedMatched: Int get() = closedGroups.sumOf { it.contests.size }

    fun matches(item: KakuyomuContest): Boolean {
        val key = keyword.trim()
        if (key.isEmpty()) return true
        val lower = key.lowercase()
        return listOf(item.title, item.catchphrase, item.slug).any { it.lowercase().contains(lower) }
    }

    fun isCollapsed(yearKey: String): Boolean = collapsedYears.contains(yearKey)

    /** 状态标签排序：报名中在最前，评选中其次，结果公布没有第三段的必要。 */
    fun statusesOf(item: KakuyomuContest): List<KakuyomuContestStatus> = item.statuses
}

class KakuyomuContestsViewModel : ViewModel() {

    private val _state = MutableStateFlow(KakuyomuContestsState())
    val state: StateFlow<KakuyomuContestsState> = _state.asStateFlow()

    private var openJob: Job? = null
    private var closedJob: Job? = null
    private var fillJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loadOpen()
        loadClosed()
    }

    fun retryOpen() {
        loadOpen()
    }

    fun retryClosed() {
        loadClosed()
    }

    fun setKeyword(raw: String) {
        _state.update { it.copy(keyword = raw) }
    }

    fun clearKeyword() {
        _state.update { it.copy(keyword = "") }
    }

    fun setYear(year: Int) {
        _state.update { it.copy(year = if (it.year == year) 0 else year) }
    }

    fun toggleYearGroup(yearKey: String) {
        _state.update {
            val next = it.collapsedYears.toMutableSet()
            if (!next.add(yearKey)) next.remove(yearKey)
            it.copy(collapsedYears = next)
        }
    }

    fun loadMoreClosed() {
        fillJob?.cancel()
        val snapshot = _state.value
        if (snapshot.closedLoading || snapshot.closedLoadingMore || !snapshot.closedHasNext) return
        val nextPage = snapshot.closedPage + 1
        _state.update { it.copy(closedLoadingMore = true, closedMoreError = "") }
        closedJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchClosedContests(page = nextPage) }
                .onSuccess { feed ->
                    _state.update { current ->
                        current.copy(
                            closed = mergeClosed(current.closed, feed.contests),
                            closedPage = feed.page,
                            closedHasNext = feed.hasNextPage,
                            closedLoadingMore = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            closedLoadingMore = false,
                            closedMoreError = error.message.orEmpty().ifEmpty { "后面的赛事没取到" },
                        )
                    }
                }
        }
    }

    private fun loadOpen() {
        openJob?.cancel()
        _state.update { it.copy(openLoading = true, openError = "") }
        openJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchOpenContests() }
                .onSuccess { list ->
                    _state.update { it.copy(open = list, openLoading = false) }
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            openLoading = false,
                            openError = error.message.orEmpty().ifEmpty { "取不到进行中的赛事" },
                        )
                    }
                }
        }
    }

    private fun loadClosed() {
        closedJob?.cancel()
        fillJob?.cancel()
        _state.update {
            it.copy(
                closedLoading = true,
                closedError = "",
                closedMoreError = "",
                closed = emptyList(),
                closedPage = 0,
                closedHasNext = false,
                closedLoadingMore = false,
            )
        }
        closedJob = viewModelScope.launch {
            runCatching { KakuyomuClient.fetchClosedContests(page = 1) }
                .onSuccess { feed ->
                    _state.update {
                        it.copy(
                            closed = feed.contests,
                            closedPage = feed.page,
                            closedHasNext = feed.hasNextPage,
                            closedLoading = false,
                        )
                    }
                    // 首页只够两年，年份芯片要列全站，剩下的页在后台补完
                    if (feed.hasNextPage) fillClosed()
                }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            closedLoading = false,
                            closedError = error.message.orEmpty().ifEmpty { "取不到已结束的赛事" },
                        )
                    }
                }
        }
    }

    /**
     * 后台把结果公布的剩余页补齐。
     *
     * 站点没有按年份查询的参数、也不给总数，首页只有最近两年，
     * 年份芯片若只按已加载赛事来列就会漏掉早年的赛事，所以这里静默翻到底。
     * 不置 closedLoadingMore，避免页脚在用户没点的情况下自己转圈。
     */
    private fun fillClosed() {
        fillJob?.cancel()
        fillJob = viewModelScope.launch {
            repeat(MAX_CLOSED_FILL_PAGES) {
                val snapshot = _state.value
                if (!snapshot.closedHasNext || snapshot.closedLoading) return@launch
                val nextPage = snapshot.closedPage + 1
                val feed = try {
                    KakuyomuClient.fetchClosedContests(page = nextPage)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    _state.update {
                        it.copy(closedMoreError = error.message.orEmpty().ifEmpty { "后面的赛事没取到" })
                    }
                    return@launch
                }
                // 站点到底后偶尔还留着下一页入口，翻到重复内容就收手，别空转
                val known = snapshot.closed.mapTo(mutableSetOf()) { it.slug }
                if (feed.contests.none { it.slug !in known }) return@launch
                _state.update { current ->
                    current.copy(
                        closed = mergeClosed(current.closed, feed.contests),
                        closedPage = feed.page,
                        closedHasNext = feed.hasNextPage,
                    )
                }
            }
        }
    }

    /** 翻页按 slug 去重：站点在结果公布里偶尔把上一页末尾再带一次。 */
    private fun mergeClosed(
        current: List<KakuyomuContest>,
        next: List<KakuyomuContest>,
    ): List<KakuyomuContest> {
        if (next.isEmpty()) return current
        val seen = current.mapTo(mutableSetOf()) { it.slug }
        return current + next.filter { seen.add(it.slug) }
    }
}