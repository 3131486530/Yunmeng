package com.Yunmeng.love.core.naming

import kotlin.random.Random

/** 名字性别倾向。 */
enum class NameGender(val key: String) {
    Any("any"),
    Male("male"),
    Female("female"),
    ;

    companion object {
        fun ofKey(raw: String?): NameGender = entries.firstOrNull { it.key == raw } ?: Any
    }
}

/** 角色定位：比性别更贴近写作场景，同样只影响候选字优先级。 */
enum class NameRole(val key: String) {
    Any("any"),

    /** 长者、师傅一类，字面偏稳重。 */
    Elder("elder"),

    /** 反派，字面偏凌厉阴冷。 */
    Villain("villain"),

    /** 少年主角一类，字面清爽。 */
    Youth("youth"),

    /** 女性长辈，字面偏温厚。 */
    FemaleElder("female_elder"),
    ;

    companion object {
        fun ofKey(raw: String?): NameRole = entries.firstOrNull { it.key == raw } ?: Any
    }
}

/** 各角色定位的倾向用字。 */
private val ROLE_CHARS: Map<NameRole, String> = mapOf(
    NameRole.Elder to "德仁厚重恒伯翁公长元明清正守承朴远山松鹤",
    NameRole.Villain to "枭煞厉戾屠戮幽冥鬼邪狂傲寒刺锋shadow",
    NameRole.Youth to "轩宇晨风清朗阳光逸飞扬帆初行野舟",
    NameRole.FemaleElder to "淑贤惠慈蓉嬷嬷婉和顺贞静兰芝",
)

/** 偏男性用字，用于在词池里优先挑选。 */
private const val MALE_CHARS =
    "伟强军磊勇毅刚峰豪杰斌鹏浩然的轩泽宇俊天佑嘉昊越铭轩霆毅锋震宇"

/** 偏女性用字。 */
private const val FEMALE_CHARS =
    "芳娟敏静丽艳娜秀霞玲桂兰凤洁梅琳雪琴思雨欣怡雅梦瑶佳颖诗芷若婉清语嫣萱"

/** 取名风格：近现代、中世纪、日式三档。 */
enum class NameStyle(val key: String) {
    NearModern("near_modern"),
    Medieval("medieval"),
    Japanese("japanese"),
    ;

    companion object {
        /** 兼容旧键：原古典、雅致、现代一律归到近现代，奇幻归到中世纪。 */
        fun ofKey(raw: String?): NameStyle = when (raw) {
            "japanese" -> Japanese
            "fantasy", "medieval" -> Medieval
            else -> NearModern
        }
    }
}

/** 单个风格的取词池：姓氏、双字名首字、双字名末字。 */
internal class NamePool(
    val surnames: List<String>,
    val first: List<String>,
    val second: List<String>,
)

/**
 * 本地取名词库。
 *
 * 纯离线，不依赖网络与模型；每个风格给出姓氏池、双字名首字池与双字名末字池，
 * 覆盖古风、雅致、日式、西幻、现代五类，复姓只出现在古风池。
 */
internal object NamePools {

    val classic = NamePool(
        surnames = listOf(
            "沈", "谢", "顾", "陆", "苏", "宋", "江", "萧", "温", "裴",
            "洛", "晏", "程", "崔", "薛", "宁", "秦", "傅", "卫", "岑",
            "欧阳", "上官", "南宫", "慕容", "司徒", "独孤", "东方", "夏侯",
            "林", "赵", "周", "吴", "郑", "冯", "陈", "褚", "卫", "蒋"),
        first = listOf(
            "云", "青", "长", "无", "子", "怀", "景", "承", "知", "望",
            "清", "临", "疏", "瑾", "琉", "晚", "听", "南", "非", "若",
            "书", "虞", "澈", "砚", "容", "寒", "砚", "鹤",
            "文", "武", "守", "承", "立", "敬", "怀", "思", "志", "念"),
        second = listOf(
            "舟", "辞", "之", "澜", "韬", "影", "枝", "衣", "客", "山",
            "川", "雪", "月", "生", "年", "棠", "溪", "尘", "弦", "夜",
            "之", "年", "川", "山", "堂", "庭", "书", "墨", "言", "礼"),
    )

    val elegant = NamePool(
        surnames = listOf(
            "林", "苏", "沈", "温", "白", "许", "叶", "安", "孟", "柳",
            "闻", "容", "冉", "舒", "曲", "岑", "沐", "微", "祝", "简",
            "苏", "柳", "沈", "顾", "白", "温", "谢", "裴", "崔", "薛"),
        first = listOf(
            "婉", "清", "静", "知", "如", "忆", "初", "月", "语", "书",
            "念", "柔", "依", "望", "未", "枕", "栖", "浅", "悠", "棠",
            "锦", "素", "轻", "疏", "清", "温", "知", "书", "闻", "画"),
        second = listOf(
            "宁", "玉", "微", "书", "音", "柔", "晚", "南", "眠", "白",
            "青", "吟", "葭", "若", "亦", "栎", "潇", "砚", "语", "归",
            "年", "音", "辞", "颜", "歌", "月", "霜", "雪", "棠", "桐"),
    )

    val japanese = NamePool(
        surnames = listOf(
            "佐藤", "铃木", "高桥", "田中", "渡边", "伊藤", "山本", "中村",
            "小林", "加藤", "吉田", "山田", "佐佐木", "山口", "松本", "井上",
            "木村", "清水", "山崎", "森田", "池田", "桥本", "石川", "前田",
            "橘", "源", "藤原", "九条", "西园寺", "鹰司", "三条", "德大寺"),
        first = listOf(
            "樱", "凛", "葵", "结", "千", "雪", "春", "夏", "秋", "美",
            "优", "真", "阳", "花", "莉", "柚", "枫", "澪", "栞", "遥",
            "千", "结", "凛", "葵", "haru", "遥", "奏", "澪", "紬", "枫"),
        second = listOf(
            "衣", "乃", "夏", "月", "希", "奈", "子", "绪", "叶", "音",
            "织", "莉", "香", "爱", "凛", "花", "澄", "奈", "帆", "菜",
            "叶", "月", "乃", "花", "音", "琉", "树", "真", "希", "沙"),
    )

    val fantasy = NamePool(
        surnames = listOf(
            "罗兰", "温特", "布莱克", "格雷", "诺曼", "塞西尔", "阿尔文",
            "埃文斯", "杜兰", "卡文迪许", "蒙塔古", "斯特林", "维斯特",
            "奥斯本", "林德", "费舍尔", "霍尔", "兰斯", "伯德", "卡莱尔",
            "艾尔文", "布莱克", "格雷", "罗斯", "维尔德", "卡特", "斯通", "诺斯"),
        first = listOf(
            "艾", "伊", "塞", "薇", "奥", "莉", "诺", "安", "凯", "米",
            "索", "菲", "德", "维", "希", "莱", "缪", "瑟", "娜", "黛",
            "塞尔", "艾德", "路卡", "菲恩", "诺亚", "伊恩", "雷恩", "奥托"),
        second = listOf(
            "琳", "恩", "娅", "德", "尔", "丽丝", "娜", "斯", "温", "菲",
            "洛", "文", "兰", "希", "拉", "妮", "雅", "莎", "娅", "克",
            "斯", "特", "德", "恩", "尔", "亚", "顿", "克"),
    )

    val modern = NamePool(
        surnames = listOf(
            "王", "李", "张", "刘", "陈", "杨", "黄", "赵", "吴", "周",
            "徐", "孙", "马", "朱", "胡", "郭", "何", "高", "林", "罗",
            "陆", "许", "韩", "殷", "简", "程", "邵", "温", "顾", "江"),
        first = listOf(
            "子", "雨", "晨", "思", "宇", "嘉", "梓", "心", "一", "知",
            "亦", "沐", "清", "若", "安", "逸", "锦", "南", "书", "星",
            "知", "言", "清", "语", "望", "知", "向", "未", "南", "屿"),
        second = listOf(
            "涵", "宁", "辰", "然", "阳", "嘉", "萱", "恒", "瑶", "斐",
            "桐", "言", "凡", "朵", "舟", "梁", "朗", "泽", "嫣", "辰",
            "屿", "川", "野", "言", "沫", "白", "舟", "渡", "岚", "禾"),
    )

    fun poolOf(style: NameStyle): NamePool = when (style) {
        // 近现代合并了原来的古典、雅致、现代三套词池
        NameStyle.NearModern -> merge(classic, elegant, modern)
        NameStyle.Medieval -> fantasy
        NameStyle.Japanese -> japanese
    }

    /** 合并多个词池，去重后作为一套使用。 */
    private fun merge(vararg pools: NamePool): NamePool = NamePool(
        surnames = pools.flatMap { it.surnames }.distinct(),
        first = pools.flatMap { it.first }.distinct(),
        second = pools.flatMap { it.second }.distinct(),
    )
}

/**
 * 离线随机取名。
 *
 * 生成规则：七成双字名、三成单字名；批次内不重复，并避开调用方传入的已有序号。
 * 随机源可注入，便于测试或复现同一批姓名。
 */
object NameGenerator {

    /** 返回某风格的内置姓氏、首字、末字，供词库编辑器展示。 */
    fun builtinCharacterPool(style: NameStyle): Triple<List<String>, List<String>, List<String>> {
        val pool = NamePools.poolOf(style)
        return Triple(pool.surnames, pool.first, pool.second)
    }


    private const val MAX_ATTEMPTS_PER_NAME = 40

    /** 按角色定位挑候选字，同样命中不到就退回原词池。 */
    private fun preferRole(pool: List<String>, role: NameRole): List<String> {
        if (role == NameRole.Any) return pool
        val chars = ROLE_CHARS[role] ?: return pool
        val preferred = pool.filter { it in chars }
        return preferred.ifEmpty { pool }
    }

    /** 按性别倾向挑候选字：命中不到就退回完整词池，保证还能生成。 */
    private fun preferGender(pool: List<String>, gender: NameGender): List<String> {
        val chars = when (gender) {
            NameGender.Any -> return pool
            NameGender.Male -> MALE_CHARS
            NameGender.Female -> FEMALE_CHARS
        }
        val preferred = pool.filter { it in chars }
        return preferred.ifEmpty { pool }
    }

    /**
     * 生成人名。
     *
     * @param surname 指定姓氏，留空则从词池随机取
     * @param givenLength 名的字数：0 不限、1 单字、2 双字
     * @param gender 性别倾向，只影响候选字的优先级，词池不足时仍可回退
     */
    /**
     * 生成人名。
     *
     * @param styles 可多选风格，每个名字随机从选中的风格里取词池
     * @param genders 可多选性别倾向，每个名字随机取一种
     */
    fun generate(
        styles: Set<NameStyle>,
        count: Int,
        exclude: Set<String> = emptySet(),
        surname: String? = null,
        givenLength: Int = 0,
        genders: Set<NameGender> = setOf(NameGender.Any),
        role: NameRole = NameRole.Any,
        customSurnames: List<String> = emptyList(),
        customFirst: List<String> = emptyList(),
        customSecond: List<String> = emptyList(),
        random: Random = Random.Default,
    ): List<String> {
        if (count <= 0) return emptyList()
        val styleList = styles.ifEmpty { setOf(NameStyle.NearModern) }.toList()
        val genderList = genders.filter { it != NameGender.Any }.ifEmpty { listOf(NameGender.Any) }
        // 先校验每个选中的风格都有可用词池，避免混进空池
        // 自定义词库填了就替换对应池，留空用内置
        val pools = styleList.map { NamePools.poolOf(it) }.map { pool ->
            NamePool(
                surnames = customSurnames.ifEmpty { pool.surnames },
                first = customFirst.ifEmpty { pool.first },
                second = customSecond.ifEmpty { pool.second },
            )
        }.filter {
            it.surnames.any { s -> s.isNotBlank() } &&
                it.first.any { c -> c.isNotBlank() } &&
                it.second.any { c -> c.isNotBlank() }
        }
        if (pools.isEmpty()) return emptyList()
        val fixedSurname = surname?.trim()?.takeIf { it.isNotEmpty() }

        val picked = LinkedHashSet<String>()
        var attempts = 0
        val limit = count * MAX_ATTEMPTS_PER_NAME
        while (picked.size < count && attempts < limit) {
            attempts++
            val pool = pools[random.nextInt(pools.size)]
            val surnames = fixedSurname?.let { listOf(it) }
                ?: pool.surnames.filter { it.isNotBlank() }
            val gender = genderList[random.nextInt(genderList.size)]
            val firstPool = preferRole(preferGender(pool.first.filter { it.isNotBlank() }, gender), role)
            val secondPool = preferRole(preferGender(pool.second.filter { it.isNotBlank() }, gender), role)
            if (firstPool.isEmpty() || secondPool.isEmpty()) continue
            val pickedSurname = surnames[random.nextInt(surnames.size)]
            val given = when (givenLength) {
                1 -> firstPool[random.nextInt(firstPool.size)]
                2 -> firstPool[random.nextInt(firstPool.size)] + secondPool[random.nextInt(secondPool.size)]
                else -> if (random.nextInt(10) < 3) {
                    firstPool[random.nextInt(firstPool.size)]
                } else {
                    firstPool[random.nextInt(firstPool.size)] + secondPool[random.nextInt(secondPool.size)]
                }
            }
            val name = pickedSurname + given
            if (name in exclude || picked.contains(name)) continue
            picked.add(name)
        }
        return picked.toList()
    }
}
