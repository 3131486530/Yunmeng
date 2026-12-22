package com.Yunmeng.love.core.kakuyomu

/**
 * 站点短文案的本地中文表。
 *
 * 题材、连载状态、赛事部门名都是站点固定不变的短标签，客户端直接查表换成中文，
 * 不进翻译队列、不发任何请求。表里没有的写法原样保留，不猜、不硬换。
 */

/** 题材：英文路径段、GraphQL 枚举名与日文题材名统统归到同一套中文标签。 */
private val KAKUYOMU_GENRE_LABELS: Map<String, String> = buildMap {
    KakuyomuRankingGenre.entries.forEach { put(it.value, it.label) }
    put("異世界ファンタジー", "异世界幻想")
    put("現代ファンタジー", "现代幻想")
    put("アクション", "动作")
    put("SF", "科幻")
    put("恋愛", "恋爱")
    put("ラブコメ", "恋爱喜剧")
    put("現代ドラマ", "现代剧情")
    put("ホラー", "恐怖")
    put("ホラー・ミステリー", "恐怖·悬疑")
    put("ミステリー", "悬疑")
    put("ノンフィクション", "随笔·纪实")
    put("歴史・時代・伝奇", "历史·时代·传奇")
    put("創作論・評論", "创作论·评论")
    put("詩・童話・その他", "诗·童话·其他")
    put("ロマンス", "恋爱故事")
    put("ライト文芸", "轻文艺")
    put("キャラ文芸", "角色文艺")
    put("学園", "校园")
    put("青春", "青春")
}

/** 查表时不区分大小写，`FANTASY` 与 `fantasy` 都认。 */
private val KAKUYOMU_GENRE_LOOKUP: Map<String, String> =
    KAKUYOMU_GENRE_LABELS.entries.associate { it.key.lowercase() to it.value }

/** 连载状态徽标：日文写法与英文枚举都收，认不出原样保留。 */
private val KAKUYOMU_STATUS_LABELS: Map<String, String> = mapOf(
    "連載中" to "连载中",
    "連載" to "连载中",
    "完結済" to "完结",
    "完結" to "完结",
    "短編" to "短篇",
    "休載中" to "休载中",
    "公開終了" to "公开结束",
    "RUNNING" to "连载中",
    "COMPLETED" to "完结",
    "SUSPENDED" to "休载中",
    "CLOSED" to "公开结束",
)

/**
 * 赛事部门名是站点自己拼的文案，长短不一，只能做词表最长匹配。
 *
 * 顺序按词长降序，保证「スローライフファンタジー」不被拆成「スローライフ」+「ファンタジー」。
 */
private val KAKUYOMU_DEPARTMENT_TERMS: List<Pair<String, String>> = listOf(
    "スローライフファンタジー" to "慢生活幻想",
    "ヒューマンドラマ" to "人文剧",
    "ノンフィクション" to "随笔·纪实",
    "異世界ファンタジー" to "异世界幻想",
    "冒険ファンタジー" to "冒险幻想",
    "ホラー・ミステリー" to "恐怖·悬疑",
    "現代ファンタジー" to "现代幻想",
    "ライト文芸" to "轻文艺",
    "キャラ文芸" to "角色文艺",
    "女性主人公" to "女主角",
    "男性主人公" to "男主角",
    "悪役令嬢" to "反派千金",
    "政略結婚" to "政治联姻",
    "プロ作家" to "职业作家",
    "スローライフ" to "慢生活",
    "ファンタジー" to "幻想",
    "ミステリー" to "悬疑",
    "ラブコメ" to "恋爱喜剧",
    "エンタメ" to "娱乐",
    "ビギナー" to "新人",
    "冒険" to "冒险",
    "恋愛" to "恋爱",
    "溺愛" to "溺爱",
    "ホラー" to "恐怖",
    "コメディ" to "喜剧",
    "バトル" to "战斗",
    "ダーク" to "黑暗",
    "御曹司" to "富家少爷",
    "グルメ" to "美食",
    "スポーツ" to "体育",
    "音楽" to "音乐",
    "動物" to "动物",
    "医療" to "医疗",
    "お仕事" to "职场",
    "文芸" to "文艺",
    "横浜" to "横滨",
    "学園" to "校园",
    "青春" to "青春",
    "日常" to "日常",
    "部門" to "部门",
    "総合" to "综合",
    "短編" to "短篇",
    "長編" to "长篇",
    "中編" to "中篇",
    "時代" to "时代",
    "伝奇" to "传奇",
    "創作論" to "创作论",
    "評論" to "评论",
    "童話" to "童话",
    "その他" to "其他",
    "オトナ" to "成人",
    "官能" to "官能",
    "ホビー" to "爱好",
    "サイエンス" to "科学",
    "SF" to "科幻",
).sortedByDescending { it.first.length }

/** 站点题材转中文；认不出来返回空串，界面上就不显示这一项。 */
fun kakuyomuGenreTextOf(value: String): String {
    val text = value.trim()
    if (text.isEmpty()) return ""
    KAKUYOMU_GENRE_LOOKUP[text.lowercase()]?.let { return it }
    return ""
}

/** 连载状态徽标转中文；表里没有的写法原样返回。 */
fun kakuyomuSerialStatusTextOf(value: String): String {
    val text = value.trim()
    if (text.isEmpty()) return ""
    KAKUYOMU_STATUS_LABELS[text]?.let { return it }
    return kakuyomuTermTextOf(text)
}

/** 赛事部门名转中文；词表覆盖不到的片段保留原文。 */
fun kakuyomuContestDepartmentTextOf(value: String): String {
    val text = value.trim()
    if (text.isEmpty()) return ""
    KAKUYOMU_STATUS_LABELS[text]?.let { return it }
    KAKUYOMU_GENRE_LOOKUP[text.lowercase()]?.let { return it }
    return kakuyomuDepartmentSpacingOf(kakuyomuTermTextOf(text))
}

/**
 * 作品标签转中文，口径与分类一致：先查题材表，再按术语表逐段替换。
 *
 * 标签是作者自己写的自由文本，整句往往翻译不通，所以只换能确定的词，认不出的原样保留。
 */
fun kakuyomuTagTextOf(value: String): String {
    val text = value.trim()
    if (text.isEmpty()) return ""
    KAKUYOMU_GENRE_LOOKUP[text.lowercase()]?.let { return it }
    return kakuyomuDepartmentSpacingOf(kakuyomuTermTextOf(text))
}

/** 部门名里的补充说明写成「【女性主人公】」，中文习惯是「异世界幻想·女主角」，这里统一一下。 */
private val KAKUYOMU_DEPARTMENT_BRACKETS = Regex("""[【［\[]\s*(.*?)\s*[】］\]]""")

/** 连续的分隔点合并成一个，避免出现「··」。 */
private val KAKUYOMU_DEPARTMENT_DOTS = Regex("""[·・]{2,}""")

private fun kakuyomuDepartmentSpacingOf(text: String): String {
    if (text.isEmpty()) return ""
    val merged = KAKUYOMU_DEPARTMENT_BRACKETS.replace(text) { match ->
        val inner = match.groupValues[1].trim()
        if (inner.isEmpty()) "" else "·$inner"
    }
    val unified = merged.replace('・', '·').replace('　', ' ')
    return KAKUYOMU_DEPARTMENT_DOTS.replace(unified, "·").trim('·', ' ')
}

/** 从左到右按词表最长匹配逐段替换，没命中的字符原样带过去。 */
private fun kakuyomuTermTextOf(text: String): String {
    val builder = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val hit = KAKUYOMU_DEPARTMENT_TERMS.firstOrNull { text.startsWith(it.first, index) }
        if (hit != null) {
            builder.append(hit.second)
            index += hit.first.length
        } else {
            // 生僻字可能落在代理对里，按码点整体搬运，不拆半个字
            val codePoint = text.codePointAt(index)
            val size = Character.charCount(codePoint)
            builder.append(text, index, index + size)
            index += size
        }
    }
    return builder.toString()
}