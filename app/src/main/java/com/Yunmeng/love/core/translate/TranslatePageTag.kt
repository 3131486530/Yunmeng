package com.Yunmeng.love.core.translate

/**
 * 额度日志里的「这次请求花在哪一页」。
 *
 * 来源标签只能说明是页面批次、单卡兜底还是话正文，分不出用户当时是在轻小说首页、作品详情
 * 还是某一话的正文里。光知道一屏花了四次，说不清四次是排行榜的目录批还是作品页的简介批，
 * 复盘时就没法判断哪个页面的额度吃得多、哪个页面的正文最慢。
 *
 * 页面名由根组合在返回栈变化时写入，请求在过闸门那一刻取快照写进日志：
 * 请求真正发出后用户可能已经划走，事后读当前页面会把账记到下一页头上。
 */
object TranslatePageTag {

    /** 还没有任何页面写入时的兜底名。 */
    const val UNKNOWN = "未知页"

    @Volatile
    var current: String = UNKNOWN
        private set

    /** 进入某个页面：返回栈变化时由根组合调用，直接覆盖上一个页面名。 */
    fun enter(label: String) {
        current = label.trim().ifEmpty { UNKNOWN }
    }

    /** 退出某个页面：只有当前页面确实是它时才清空，避免子页面返回时把上一层也清掉。 */
    fun leave(label: String) {
        if (current == label) current = UNKNOWN
    }
}
