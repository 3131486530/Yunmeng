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
    // 按用户要求保持原词，不做意译
    "女性主人公" to "女性主人公",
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

/**
 * 作品标签是作者自己写的自由文本，用词比赛事部门名散得多。
 *
 * 这里只收能确定含义的高频标签词，按词长降序做最长匹配；
 * 认不出的词原样保留，不猜、不硬换。
 */
private val KAKUYOMU_TAG_TERMS: List<Pair<String, String>> = listOf(
    "ハイファンタジー" to "高奇幻",
    "ローファンタジー" to "低奇幻",
    "クラス転移" to "全班转移",
    "ハッピーエンド" to "圆满结局",
    "バッドエンド" to "坏结局",
    "残酷描写有り" to "有残酷描写",
    "暴力描写有り" to "有暴力描写",
    "AI一部利用" to "AI 部分使用",
    "AI補助" to "AI 辅助",
    "俺TUEEEE" to "俺最强",
    "曇らせ" to "阴郁",
    "ダークファンタジー" to "黑暗幻想",
    "異世界ファンタジー" to "异世界幻想",
    "現代ファンタジー" to "现代幻想",
    "スローライフファンタジー" to "慢生活幻想",
    "異世界転生" to "异世界转生",
    "異世界転移" to "异世界转移",
    "主人公最強" to "主角最强",
    "内政チート" to "内政开挂",
    "領地経営" to "领地经营",
    "正体隠し" to "隐藏身份",
    "激重感情" to "沉重情感",
    "婚約破棄" to "解除婚约",
    "幼馴染" to "青梅竹马",
    "群像劇" to "群像剧",
    "成り上がり" to "逆袭",
    "寝取られ" to "NTR",
    "ハーレム" to "后宫",
    "ダンジョン" to "迷宫",
    "シリアス" to "严肃",
    "スローライフ" to "慢生活",
    "現代知識" to "现代知识",
    "残酷描写" to "残酷描写",
    "暴力描写" to "暴力描写",
    "異世界" to "异世界",
    "無自覚" to "无自觉",
    "掲示板" to "论坛",
    "勘違い" to "误会",
    "闇堕ち" to "黑化",
    "ざまぁ" to "打脸",
    "黙らせ" to "让人闭嘴",
    "配信" to "直播",
    "ダーク" to "黑暗",
    "チート" to "开挂",
    "転生" to "转生",
    "転移" to "转移",
    "復讐" to "复仇",
    "後悔" to "后悔",
    "廃嫡" to "废嫡",
    "追放" to "放逐",
    "聖女" to "圣女",
    "ヒロイン" to "女主",
    "主人公" to "主角",
    "男主人公" to "男主角",
    "女主人公" to "女性主人公",
    "悪役令嬢" to "反派千金",
    "御曹司" to "富家少爷",
    "溺愛" to "溺爱",
    "政略結婚" to "政治联姻",
    "婚約者" to "婚约者",
    "冒険" to "冒险",
    "最強" to "最强",
    "無双" to "无双",
    "魔法使い" to "魔法使",
    "剣士" to "剑士",
    "ロボット" to "机器人",
    "エルフ" to "精灵",
    "ドラゴン" to "龙",
    "獣人" to "兽人",
    "スキル" to "技能",
    "レベル" to "等级",
    "ゲーム" to "游戏",
    "歴史" to "历史",
    "戦国" to "战国",
    "和風" to "和风",
    "ほのぼの" to "温馨",
    "エッセイ" to "随笔",
    "一人称" to "第一人称",
    "三人称" to "第三人称",
    "人脈" to "人脉",
    "コメディ" to "喜剧",
    "ラブコメ" to "恋爱喜剧",
    "バトル" to "战斗",
    "ホラー" to "恐怖",
    "ミステリー" to "悬疑",
    "学園" to "校园",
    "青春" to "青春",
    "日常" to "日常",
    "恋愛" to "恋爱",
).sortedByDescending { it.first.length }

/**
 * 标签补充词表：站点上常见的自由标签用语。
 *
 * 作者写标签很随意，能确定含义的都集中到这里；仍认不出的部分在
 * [kakuyomuTagTextOf] 里按假名兜底处理，不再把日文原样摆到界面上。
 */
private val KAKUYOMU_TAG_EXTRA_TERMS: List<Pair<String, String>> = listOf(
    "ヤンデレ" to "病娇",
    "ステータス" to "属性面板",
    "現代迷宮" to "现代迷宫",
    "ドローン" to "无人机",
    "カクヨムオンリー" to "仅 Kakuyomu",
    "おじさん" to "大叔",
    "いずれ最強" to "终将最强",
    "いずれ" to "终将",
    "異世界帰還" to "异世界归来",
    "魔法" to "魔法",
    "ツンデレ" to "傲娇",
    "クーデレ" to "冷娇",
    "デレデレ" to "黏人",
    "いちゃいちゃ" to "亲昵",
    "両片思い" to "双向暗恋",
    "片思い" to "单恋",
    "相思相愛" to "两情相悦",
    "初恋" to "初恋",
    "年の差" to "年龄差",
    "身分差" to "身份差",
    "すれ違い" to "错过",
    "三角関係" to "三角关系",
    "横恋慕" to "暗恋",
    "復縁" to "复合",
    "契約結婚" to "契约结婚",
    "新婚" to "新婚",
    "離婚" to "离婚",
    "結婚" to "结婚",
    "プロポーズ" to "求婚",
    "オフィスラブ" to "办公室恋情",
    "社内恋愛" to "公司内部恋爱",
    "主従" to "主仆",
    "上司と部下" to "上司与部下",
    "兄弟" to "兄弟",
    "姉妹" to "姐妹",
    "親子" to "亲子",
    "家族愛" to "亲情",
    "子育て" to "育儿",
    "師弟" to "师徒",
    "ライバル" to "竞争对手",
    "幼なじみ" to "青梅竹马",
    "おばさん" to "大婶",
    "おっさん" to "大叔",
    "じじい" to "老头",
    "ばばあ" to "老太",
    "中年" to "中年",
    "老人" to "老人",
    "少年" to "少年",
    "少女" to "少女",
    "青年" to "青年",
    "高校生" to "高中生",
    "中学生" to "初中生",
    "大学生" to "大学生",
    "社会人" to "社会人",
    "子ども" to "孩子",
    "人外×人間" to "非人×人类",
    "人外" to "非人",
    "ペット" to "宠物",
    "猫" to "猫",
    "犬" to "狗",
    "もふもふ" to "毛茸茸",
    "執着" to "执着",
    "狂愛" to "狂爱",
    "歪愛" to "扭曲的爱",
    "病的" to "病态",
    "メンヘラ" to "精神不稳",
    "共依存" to "相互依赖",
    "ダークヒーロー" to "黑暗英雄",
    "アンチヒーロー" to "反英雄",
    "復讐劇" to "复仇剧",
    "スカッと" to "爽快",
    "癒し" to "治愈",
    "魔術" to "魔术",
    "錬金術" to "炼金术",
    "召喚" to "召唤",
    "精霊" to "精灵",
    "ドワーフ" to "矮人",
    "吸血鬼" to "吸血鬼",
    "天使" to "天使",
    "悪魔" to "恶魔",
    "女神" to "女神",
    "神様" to "神",
    "魔王" to "魔王",
    "勇者" to "勇者",
    "聖騎士" to "圣骑士",
    "魔女" to "魔女",
    "冒険者" to "冒险者",
    "ギルド" to "公会",
    "迷宮" to "迷宫",
    "魔物" to "魔物",
    "帰還" to "归来",
    "転生者" to "转生者",
    "転生モノ" to "转生类",
    "異世界モノ" to "异世界类",
    "経験値" to "经验值",
    "アイテムボックス" to "道具箱",
    "無限収納" to "无限收纳",
    "収納" to "收纳",
    "鑑定" to "鉴定",
    "薬師" to "药师",
    "商人" to "商人",
    "領主" to "领主",
    "内政" to "内政",
    "追放された" to "被放逐",
    "無能" to "无能",
    "モブ転生" to "路人转生",
    "モブ" to "路人",
    "脇役" to "配角",
    "当て馬" to "炮灰",
    "断罪" to "断罪",
    "冤罪" to "冤案",
    "悪役転生" to "反派转生",
    "憑依転生" to "附身转生",
    "憑依" to "附身",
    "乗っ取り" to "夺舍",
    "性転換" to "性转",
    "転性" to "转性",
    "TS" to "性转",
    "女体化" to "女体化",
    "男体化" to "男体化",
    "異能" to "异能",
    "超能力" to "超能力",
    "魔法少女" to "魔法少女",
    "変身" to "变身",
    "チートスキル" to "开挂技能",
    "スキルチート" to "技能开挂",
    "無自覚チート" to "无自觉开挂",
    "勘違いチート" to "误会式开挂",
    "俺強い" to "我很强",
    "最強主人公" to "最强主角",
    "逆ハーレム" to "逆后宫",
    "ダンジョン配信" to "迷宫直播",
    "配信者" to "主播",
    "VRMMO" to "VRMMO",
    "VR" to "VR",
    "ゲーム世界転生" to "游戏世界转生",
    "ゲーム世界" to "游戏世界",
    "ログアウト不可" to "无法登出",
    "デスゲーム" to "死亡游戏",
    "バトルロイヤル" to "大逃杀",
    "サバイバル" to "生存",
    "終末世界" to "终末世界",
    "終末" to "终末",
    "ポストアポカリプス" to "末日之后",
    "廃墟" to "废墟",
    "ゾンビ" to "丧尸",
    "パンデミック" to "瘟疫",
    "感染" to "感染",
    "ディストピア" to "反乌托邦",
    "サイバーパンク" to "赛博朋克",
    "近未来" to "近未来",
    "未来" to "未来",
    "宇宙船" to "宇宙飞船",
    "宇宙" to "宇宙",
    "惑星" to "行星",
    "異星人" to "外星人",
    "アンドロイド" to "人造人",
    "人工知能" to "人工智能",
    "AI" to "AI",
    "ロボティクス" to "机器人技术",
    "機械" to "机械",
    "兵器" to "兵器",
    "ミリタリー" to "军事",
    "戦争" to "战争",
    "戦記" to "战记",
    "傭兵" to "佣兵",
    "スパイ" to "间谍",
    "タイムリープ" to "时间跳跃",
    "タイムスリップ" to "时间穿越",
    "ループ" to "循环",
    "分岐" to "分支",
    "パラレルワールド" to "平行世界",
    "オカルト" to "灵异",
    "都市伝説" to "都市传说",
    "怪異" to "怪异",
    "ホラーコメディ" to "恐怖喜剧",
    "サスペンス" to "悬疑惊悚",
    "スリラー" to "惊悚",
    "推理" to "推理",
    "法廷" to "法庭",
    "警察" to "警察",
    "犯罪" to "犯罪",
    "ヤクザ" to "黑道",
    "任侠" to "任侠",
    "ハードボイルド" to "硬汉派",
    "バイオレンス" to "暴力",
    "グロ" to "血腥",
    "スプラッタ" to "血腥残虐",
    "虐待" to "虐待",
    "いじめ" to "欺凌",
    "自殺" to "自杀",
    "病死" to "病死",
    "喪失" to "丧失",
    "悲劇" to "悲剧",
    "切ない" to "心酸",
    "泣ける" to "催泪",
    "胸糞" to "憋屈",
    "メリーバッドエンド" to "苦甜坏结局",
    "ビターエンド" to "苦涩结局",
    "残酷な描写あり" to "有残酷描写",
    "暴力描写あり" to "有暴力描写",
    "性描写あり" to "有性描写",
    "R15" to "R15",
    "R18" to "R18",
    "全年齢" to "全年龄",
    "大人向け" to "成人向",
    "純愛" to "纯爱",
    "官能小説" to "官能小说",
    "ロマンス" to "恋爱故事",
    "ラブストーリー" to "爱情故事",
    "アクション" to "动作",
    "剣と魔法" to "剑与魔法",
    "剣戟" to "剑斗",
    "部活" to "社团活动",
    "吹奏楽" to "吹奏乐",
    "陸上" to "田径",
    "バスケ" to "篮球",
    "サッカー" to "足球",
    "野球" to "棒球",
    "テニス" to "网球",
    "バレーボール" to "排球",
    "バンド" to "乐队",
    "アイドル" to "偶像",
    "芸能界" to "艺能界",
    "芸能" to "艺能",
    "演劇" to "戏剧",
    "料理" to "料理",
    "カフェ" to "咖啡店",
    "喫茶店" to "咖啡店",
    "ラーメン" to "拉面",
    "お酒" to "酒",
    "酒" to "酒",
    "のんびり" to "悠然",
    "まったり" to "悠闲",
    "日常系" to "日常系",
    "ギャグ" to "搞笑",
    "パロディ" to "恶搞",
    "クロスオーバー" to "跨界联动",
    "二次創作" to "二次创作",
    "なろう系" to "成为小说家系",
    "異世界グルメ" to "异世界美食",
    "飯テロ" to "美食暴击",
    "会社員" to "公司职员",
    "会社" to "公司",
    "サラリーマン" to "上班族",
    "医者" to "医生",
    "看護師" to "护士",
    "教師" to "教师",
    "保育士" to "保育员",
    "弁護士" to "律师",
    "探偵" to "侦探",
    "作家" to "作家",
    "編集者" to "编辑",
    "芸術" to "艺术",
    "デザイン" to "设计",
    "プログラマ" to "程序员",
    "エンジニア" to "工程师",
    "研究者" to "研究者",
    "発明" to "发明",
    "旅行" to "旅行",
    "留学" to "留学",
    "海外" to "海外",
    "田舎" to "乡下",
    "都会" to "都市",
    "北海道" to "北海道",
    "沖縄" to "冲绳",
    "京都" to "京都",
    "江戸" to "江户",
    "幕末" to "幕末",
    "平安" to "平安",
    "中世" to "中世纪",
    "西洋" to "西洋",
    "中華風" to "中华风",
    "中華" to "中华",
    "和風ファンタジー" to "和风幻想",
    "現代日本" to "现代日本",
    "日本" to "日本",
    "地球" to "地球",
    "歴史改変" to "历史改写",
    "時代小説" to "时代小说",
    "短編集" to "短篇集",
    "掌編" to "掌篇",
    "一話完結" to "单话完结",
    "連作" to "连作",
    "詩" to "诗",
    "ノベライズ" to "小说化",
    "カクヨム" to "Kakuyomu",
    "コンテスト" to "征文比赛",
    "自主企画" to "自主企划",
    "書評" to "书评",
    "レビュー" to "书评",
    "感想" to "感想",
    "挿絵" to "插画",
    "イラスト" to "插画",
    "コミカライズ" to "漫画化",
    "書籍化" to "书籍化",
).sortedByDescending { it.first.length }

/** 标签查表用合并词表：部门词表兜底，再加上标签专用词。 */
private val KAKUYOMU_TAG_LOOKUP_TERMS: List<Pair<String, String>> =
    (KAKUYOMU_DEPARTMENT_TERMS + KAKUYOMU_TAG_TERMS + KAKUYOMU_TAG_EXTRA_TERMS)
        .distinctBy { it.first }
        .sortedByDescending { it.first.length }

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
    KAKUYOMU_STATUS_LABELS[text]?.let { return it }
    val localized = kakuyomuDepartmentSpacingOf(kakuyomuTermTextOf(text, KAKUYOMU_TAG_LOOKUP_TERMS))
    return kakuyomuKanaFreeOf(localized)
}

/** 平假名、片假名、半角片假名与汉字重复符都按日文残留处理。 */
private fun isKakuyomuKanaCodePoint(codePoint: Int): Boolean =
    codePoint in 0x3041..0x309F ||
        codePoint in 0x30A1..0x30FF ||
        codePoint in 0xFF66..0xFF9F ||
        codePoint == 0x3005

/**
 * 词表覆盖不到的日文写法整段去掉，保证标签里不再残留假名。
 *
 * 词表不可能收全作者的自由写法，与其把半句日文摆到界面上，不如只留认得的部分；
 * 整条都认不出时返回空串，界面按空标签跳过。
 */
private fun kakuyomuKanaFreeOf(text: String): String {
    if (text.isEmpty()) return ""
    val builder = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        val size = Character.charCount(codePoint)
        if (!isKakuyomuKanaCodePoint(codePoint)) {
            builder.append(text, index, index + size)
        }
        index += size
    }
    return kakuyomuDepartmentSpacingOf(builder.toString())
        .replace(KAKUYOMU_TAG_BLANK, " ")
        .replace(KAKUYOMU_DEPARTMENT_DOTS, "·")
        .trim(' ', '·', '、', '，', ',', '/', '-')
}

/** 连续空白压成一个空格。 */
private val KAKUYOMU_TAG_BLANK = Regex("\\s+")

/** 部门名里的补充说明写成「【女性主人公】」，这里统一成「异世界幻想·女性主人公」。 */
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
private fun kakuyomuTermTextOf(
    text: String,
    terms: List<Pair<String, String>> = KAKUYOMU_DEPARTMENT_TERMS,
): String {
    val builder = StringBuilder(text.length)
    var index = 0
    while (index < text.length) {
        val hit = terms.firstOrNull { text.startsWith(it.first, index) }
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