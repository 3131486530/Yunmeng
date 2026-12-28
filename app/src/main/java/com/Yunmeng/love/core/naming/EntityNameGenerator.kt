package com.Yunmeng.love.core.naming

import kotlin.random.Random

/** 游戏素材大类。 */
enum class NameCategory(val key: String) {
    Character("character"),
    Place("place"),
    Realm("realm"),
    Medicine("medicine"),
    Herb("herb"),
    Material("material"),
    Equipment("equipment"),
    ;

    companion object {
        fun ofKey(raw: String?): NameCategory = entries.firstOrNull { it.key == raw } ?: Character
    }
}

/** 地名细分：地点、场景、副本、势力、技能、光环、魔物。 */
enum class PlaceKind(val key: String) {
    Location("location"),
    Scene("scene"),
    Dungeon("dungeon"),
    Faction("faction"),
    Skill("skill"),
    Aura("aura"),
    Monster("monster"),
    ;

    companion object {
        fun ofKey(raw: String?): PlaceKind = entries.firstOrNull { it.key == raw } ?: Location
    }
}

/** 一条素材：名字 + 供长按查看的说明。 */
data class GeneratedName(val name: String, val description: String)

/**
 * 游戏素材命名，整体走日系异世界幻想风格。
 *
 * 前后缀直接拼接，不用连接词；每类自带说明文案，长按可查看用途。
 */
object EntityNameGenerator {

    // ---------- 地点 ----------
    private val SCENERY_PREFIX = listOf(
        "黄昏", "晨曦", "月影", "苍月", "白雾", "银霜", "苍蓝", "绯红", "翡翠", "琉璃",
        "黄金", "白银", "漆黑", "纯白", "深绿", "暗紫", "星辉", "雷光", "焰心", "冰晶",
        "苍翠", "碧蓝", "暗夜", "破晓", "暮色", "霜降", "翠雨", "赤霞", "幽绿", "霜白",
        "远雷", "薄冰", "砂尘", "潮鸣", "风花", "雪月", "落阳", "流星", "龙脉", "妖精",
        "无声", "微光", "苍古", "沉静", "静谧", "喧嚣", "寂寥", "浮云", "游霞", "残照",
        "遥远", "无声", "轻语", "静谧", "微睡", "余晖", "初雪", "残月", "琉璃", "空色",
        "苍天", "白夜", "黑曜", "红莲", "紫苑", "金木犀", "银莲花", "翡翠绿", "琥珀", "珊瑚",
        "深蓝", "浅葱", "琉璃色", "月白", "猩红", "暗金", "玄青", "素白", "朱砂", "黄栌"
    )

    private val LOCATION_SUFFIX = listOf(
        "森", "湖", "溪谷", "平原", "山脉", "荒野", "丘陵", "湿地", "海岸", "群岛",
        "王都", "港町", "边境", "峡谷", "大河", "火山", "冰原", "密林", "盆地", "裂谷",
        "山地", "溪流", "湖畔", "森林地带", "荒野地带", "岩窟", "雪原", "草原", "沼泽", "断崖",
        "天空岛", "浮游岛", "秘境",
        "盆地边缘", "河谷", "风口", "潮汐带", "熔岩带", "冰封湖"
    )

    private val SCENE_SUFFIX = listOf(
        "冒险者公会", "酒馆", "魔法商店", "炼金工房", "锻造铺", "教会", "孤儿院",
        "魔法学院", "斗技场", "拍卖行", "旅店", "马厩", "药草园", "转移阵", "大门",
        "图书馆", "监狱", "赌场", "浴场", "武具店",
        "杂货店", "面包房", "当铺", "钟表店", "裁缝店", "占卜屋", "花店", "美术馆", "剧场", "会馆",
        "角斗场", "竞技场", "酒窖", "兵器库", "魔法塔", "钟塔"
    )

    private val DUNGEON_SUFFIX = listOf(
        "地下城", "迷宫", "遗迹", "魔物巢穴", "封印之塔", "试炼洞窟", "精灵之森",
        "魔王城", "古代遗迹", "深渊回廊", "水晶洞窟", "亡灵墓所", "天空回廊", "龙巢",
        "沉没神殿", "废弃矿坑", "蚀骨湿地", "断罪间", "无尽阶梯", "终焉祭坛",
        "封印书库", "忘却回廊", "镜之间", "血之祭坛", "灰烬墓园", "废弃教会", "深渊裂隙", "试炼塔", "魔界门", "终末之地",
        "沉睡神殿", "血月祭坛", "极寒洞窟", "熔火深处", "幻梦回廊", "终末钟楼"
    )

    private val FACTION_SUFFIX = listOf(
        "骑士团", "魔法结社", "商会", "教团", "盗贼团", "暗杀组织", "炼金协会",
        "佣兵团", "冒险者公会", "守备队", "神殿", "学派", "骑士队", "商队", "游击队",
        "骑士团分团", "教会支部", "商会分会", "义勇军", "讨伐队", "远征队",
        "评议会", "守望团", "佣兵公会", "盗贼公会"
    )

    // ---------- 技能 ----------
    private val SKILL_PREFIX = listOf(
        "炎", "冰", "雷", "风", "土", "水", "光", "暗", "圣", "魔",
        "火", "霜", "雷光", "疾风", "岩石", "激流", "圣光", "暗影", "爆炎", "冰刃",
        "雷牙", "风刃", "地裂", "水镜", "神圣", "冥暗", "红莲", "苍冰", "紫电", "黄金",
        "毒", "腐", "血", "虚无", "空间", "时间", "幻", "咒", "精霊", "星",
        "裂空", "无音", "破邪", "灭却", "虚数", "镜花", "水月", "霜华", "炎狱", "雷狱",
        "冰狱", "风狱", "地獄", "圣域", "冥府",
        "终焉", "灰烬", "霜蚀", "雷狱", "圣痕", "魔眼", "碎界", "澄空"
    )

    private val SKILL_SUFFIX = listOf(
        "爆裂", "斩", "击", "弹", "刃", "枪", "波", "术", "破", "裂",
        "冲击", "风暴", "突刺", "扫击", "射击", "领域", "召唤", "结界", "斩击", "崩坏",
        "之矢", "之雨", "之枪", "爆炎", "爆破",
        "魔弹", "光弹", "冰锥", "火柱", "雷柱", "风阵", "土墙", "水牢", "圣裁", "魔阵",
        "一闪", "连击", "乱舞", "终曲", "镇魂"
    )

    // ---------- 光环 ----------
    private val AURA_PREFIX = listOf(
        "剑术", "盾术", "枪术", "弓术", "魔术", "体术", "轻业", "看破", "直觉", "幸运",
        "先制", "反击", "吸血", "再生", "耐魔", "耐毒", "耐火", "耐寒", "疾走", "怪力",
        "铁壁", "迅捷", "强运", "狩猎", "采集", "炼成", "精炼", "咏唱", "集中", "精神",
        "回避", "格挡", "连击", "暴击", "魔力效率", "经验", "金钱", "掉宝", "潜行", "探索",
        "采掘", "钓鱼", "料理", "锻造", "裁缝", "调合", "鉴定", "交涉", "领导", "骑乘",
        "水中行动", "夜视", "鹰眼", "听觉", "嗅觉",
        "闪避", "格挡率", "咏唱缩短", "魔力回复", "体力回复", "状态异常抗性", "毒无效", "即死抗性"
    )

    private val AURA_SUFFIX = listOf(
        "加护", "祝福", "耐性", "强化", "增幅", "精通", "心得", "素养", "直觉", "奥义",
        "精通者", "极意", "悟性", "共鸣",
        "适性", "熟达", "领主", "守护", "契约",
        "秘传", "真髓", "境地"
    )

    // ---------- 魔物 ----------
    private val MONSTER_PREFIX = listOf(
        "野良", "凶暴", "上位", "古代", "变异", "腐朽", "火翼", "冰爪", "雷牙", "暗鳞",
        "白银", "黑铁", "赤目", "毒针", "巨躯", "双头", "夜行", "深潭", "岩甲", "暴食",
        "饥渴", "狂暴", "统领", "巢穴主", "幼体", "老练", "魔化", "瘴气", "血染", "咒缚",
        "腐食", "统领者", "古代种", "异界", "咒印", "齿列", "巨腕", "无头", "石化", "溶解",
        "分裂", "吸收", "拟态", "群生", "记录种",
        "深層", "上位种", "群れ", "変異種", "魔族", "不死", "霊体", "古龙"
    )

    private val MONSTER_RACE = listOf(
        "哥布林", "史莱姆", "兽人", "骷髅兵", "亡灵骑士", "飞龙", "狼人", "食人魔",
        "石像鬼", "魅魔", "恶魔", "僵尸", "幽灵", "巨蚁", "大蜘蛛", "蜂群",
        "蜥蜴人", "半兽人", "树精", "独角兽", "奇美拉", "蛇女", "巨魔", "地精",
        "蝙蝠群", "毒蛙", "沙蟲", "雪怪", "炎精灵", "冰精灵",
        "独眼巨人", "狼群", "骸骨法师", "腐败树妖", "岩石巨兵", "炎蜥蜴", "冰蜥蜴", "毒蛾群", "深海鱼人", "沙蝎",
        "炎狼", "冰熊", "风隼", "雷鹰", "泥怪", "腐蚀虫", "骨龙", "魔像"
    )

    // ---------- 境界 ----------
    private val REALM_POOL = listOf(
        "见习", "下级", "中级", "上级", "特级", "英雄级", "传说级", "神话级",
        "冒险者E级", "冒险者D级", "冒险者C级", "冒险者B级", "冒险者A级", "冒险者S级",
        "学徒位阶", "初级魔导士", "中级魔导士", "上级魔导士", "宫廷魔导士", "贤者位阶",
        "白银位阶", "黄金位阶", "秘银位阶", "圣银位阶", "龙骑士位阶", "圣骑士位阶",
        "初位", "中位", "高位", "最高位", "超越者", "觉醒者",
        "特异点", "神域", "究极位阶", "创始者", "裁定者", "观测者",
        "第一阶", "第二阶", "第三阶", "第四阶", "第五阶"
    )

    // ---------- 药品 ----------
    private val MEDICINE_PREFIX = listOf(
        "回复", "高级回复", "魔力", "高级魔力", "解毒", "万能", "苏生", "力量", "防御",
        "敏捷", "知性", "幸运", "经验", "圣", "治愈", "清醒", "护符", "抗魔", "精英", "王级",
        "解毒", "解咒", "麻痹", "睡眠", "石化", "盲目", "沉默", "狂化", "神酒", "秘药",
        "全能", "猛毒", "祝福", "诅咒", "觉醒", "变身", "隐身", "水下呼吸", "夜视", "飞翔",
        "巨人", "妖精", "龙血", "神域", "深渊", "星屑", "月光", "白夜"
    )

    private val MEDICINE_SUFFIX = listOf("药", "药水", "药剂", "圣水", "软膏", "丸药", "灵药", "秘药")

    // ---------- 药材 ----------
    private val HERB_PREFIX = listOf(
        "月见", "龙胆", "精灵", "银叶", "血根", "魔力", "荧光", "星屑", "魔茸", "龙舌",
        "苍耳", "紫阳", "白莲", "火焰", "冰晶", "露草", "夜光", "雾草", "金线", "银线",
        "千年", "妖精", "古树", "神殿", "幻影", "沉眠", "微光", "蜜滴", "苦艾", "甘菊",
        "毒芹", "醉仙", "眠", "炎心", "霜华", "雷纹", "地脉", "月华", "星芒", "血花",
        "糖衣片", "胶囊", "香薰",
        "眠草", "幻梦", "赤蛇", "白蛇", "腐朽", "晶化", "干燥", "新鲜", "野生", "栽培",
        "丸", "水药",
        "苍月", "赤月", "白夜", "星落", "雾隐", "露宿", "风纹", "霜叶"
    )

    private val HERB_SUFFIX = listOf("草", "花", "根", "叶", "苔", "茸", "藤", "实", "藓", "蕊", "果", "皮")

    // ---------- 材料 ----------
    private val MATERIAL_PREFIX = listOf(
        "魔", "龙", "精灵", "古代", "星", "月", "圣", "暗", "炎", "冰",
        "雷", "风", "大地", "深海", "天空", "妖精", "巨人", "恶魔", "神", "魔王",
        "上位", "劣质", "精炼", "纯净", "浑浊", "咒", "血", "骨", "星陨", "神代",
        "茎", "须", "芽", "穗",
        "劣化", "秘宝", "遗物", "王家", "神殿", "异界", "星海", "深渊", "深渊底", "天界",
        "芽", "籽",
        "古代龙", "精灵王", "魔王", "神兽", "星海", "虚空", "幻梦", "月读"
    )

    private val MATERIAL_SUFFIX = listOf(
        "石", "结晶", "鳞", "皮", "骨", "牙", "爪", "羽", "丝", "木",
        "金属", "布", "核", "液", "粉", "砂", "矿", "髓", "筋", "膜",
        "矿石", "结晶体", "纤维", "油脂", "粉末",
        "羽根", "角", "壳", "尾"
    )

    // ---------- 装备 ----------
    private val EQUIPMENT_PREFIX = listOf(
        "铁", "钢", "白银", "黄金", "秘银", "奥利哈钢", "龙鳞", "魔银", "黑铁", "赤铜",
        "圣银", "苍玉", "红玉", "青玉", "星铁", "妖精", "古代", "咒", "圣", "魔",
        "粗糙", "破损", "精制", "名匠", "王赐", "神授", "深渊", "天空", "雷鸣", "霜纹",
        "无名", "传说", "诅咒", "祝福", "双刃", "单刃", "长柄", "短柄", "轻型", "重型",
        "白银之", "黄金之", "苍玉之", "赤铜之", "星陨之", "月影之"
    )

    private val EQUIPMENT_SUFFIX = listOf(
        "剑", "匕首", "长弓", "短弓", "魔杖", "法杖", "轻铠", "板甲", "皮靴", "护腕",
        "盾", "短枪", "护符", "头盔", "腰带", "披风", "手甲", "戒指", "项链", "护腿",
        "大剑", "短剑", "细剑", "双手斧", "战锤", "长柄枪", "飞行靴", "护肩", "手套", "耳环",
        "短杖", "长枪", "皮甲", "锁甲"
    )

    /**
     * 生成一批素材名与说明。
     *
     * @param exclude 调用方传入的近期已生成名字，用于跨批次去重
     */
    fun generate(
        category: NameCategory,
        count: Int,
        exclude: Set<String> = emptySet(),
        place: PlaceKind = PlaceKind.Location,
        customPrefixes: List<String> = emptyList(),
        customSuffixes: List<String> = emptyList(),
        random: Random = Random.Default,
    ): List<GeneratedName> {
        if (count <= 0) return emptyList()

        if (category == NameCategory.Realm) {
            return pickFrom(REALM_POOL, count, exclude, random)
                .map { GeneratedName(it, "实力阶位 · 用于标注角色或冒险者的实力层次") }
        }

        val (prefixes, suffixes) = when (category) {
            NameCategory.Place -> when (place) {
                PlaceKind.Location -> SCENERY_PREFIX to LOCATION_SUFFIX
                PlaceKind.Scene -> SCENERY_PREFIX to SCENE_SUFFIX
                PlaceKind.Dungeon -> SCENERY_PREFIX to DUNGEON_SUFFIX
                PlaceKind.Faction -> SCENERY_PREFIX to FACTION_SUFFIX
                PlaceKind.Skill -> SKILL_PREFIX to SKILL_SUFFIX
                PlaceKind.Aura -> AURA_PREFIX to AURA_SUFFIX
                PlaceKind.Monster -> MONSTER_PREFIX to MONSTER_RACE
            }

            NameCategory.Medicine -> MEDICINE_PREFIX to MEDICINE_SUFFIX
            NameCategory.Herb -> HERB_PREFIX to HERB_SUFFIX
            NameCategory.Material -> MATERIAL_PREFIX to MATERIAL_SUFFIX
            NameCategory.Equipment -> EQUIPMENT_PREFIX to EQUIPMENT_SUFFIX
            NameCategory.Character, NameCategory.Realm -> return emptyList()
        }
        // 自定义词库填了就替换内置池，留空继续用内置
        val usePrefixes = customPrefixes.ifEmpty { prefixes }
        val useSuffixes = customSuffixes.ifEmpty { suffixes }
        return pickCombined(category, place, usePrefixes, useSuffixes, count, exclude, random)
    }

    /**
     * 返回某分类的内置前缀与后缀，供词库编辑器展示与修改。
     *
     * 境界是整词池，没有前后缀之分，前缀返回全部、后缀为空。
     */
    fun builtinPool(category: NameCategory, place: PlaceKind): Pair<List<String>, List<String>> {
        if (category == NameCategory.Realm) return REALM_POOL to emptyList()
        return when (category) {
            NameCategory.Place -> when (place) {
                PlaceKind.Location -> SCENERY_PREFIX to LOCATION_SUFFIX
                PlaceKind.Scene -> SCENERY_PREFIX to SCENE_SUFFIX
                PlaceKind.Dungeon -> SCENERY_PREFIX to DUNGEON_SUFFIX
                PlaceKind.Faction -> SCENERY_PREFIX to FACTION_SUFFIX
                PlaceKind.Skill -> SKILL_PREFIX to SKILL_SUFFIX
                PlaceKind.Aura -> AURA_PREFIX to AURA_SUFFIX
                PlaceKind.Monster -> MONSTER_PREFIX to MONSTER_RACE
            }

            NameCategory.Medicine -> MEDICINE_PREFIX to MEDICINE_SUFFIX
            NameCategory.Herb -> HERB_PREFIX to HERB_SUFFIX
            NameCategory.Material -> MATERIAL_PREFIX to MATERIAL_SUFFIX
            NameCategory.Equipment -> EQUIPMENT_PREFIX to EQUIPMENT_SUFFIX
            NameCategory.Character -> emptyList<String>() to emptyList()
        }
    }

    /**
     * 自定义分类：只用给定的前缀与后缀做组合，规则与素材类一致。
     */
    fun generateCustom(
        prefixes: List<String>,
        suffixes: List<String>,
        count: Int,
        exclude: Set<String> = emptySet(),
        random: Random = Random.Default,
    ): List<GeneratedName> {
        if (count <= 0) return emptyList()
        if (prefixes.isEmpty() || suffixes.isEmpty()) return emptyList()
        val picked = LinkedHashMap<String, String>()
        var attempts = 0
        val limit = count * 60
        while (picked.size < count && attempts < limit) {
            attempts++
            val prefix = prefixes[random.nextInt(prefixes.size)]
            val suffix = suffixes[random.nextInt(suffixes.size)]
            val name = prefix + suffix
            if (name in exclude || picked.containsKey(name)) continue
            picked[name] = "自定义分类 · 前缀加后缀组合"
        }
        return picked.map { (name, desc) -> GeneratedName(name, desc) }
    }

    private fun pickFrom(
        pool: List<String>,
        count: Int,
        exclude: Set<String>,
        random: Random,
    ): List<String> {
        val picked = LinkedHashSet<String>()
        var attempts = 0
        val limit = count * 60
        while (picked.size < count && attempts < limit) {
            attempts++
            val name = pool[random.nextInt(pool.size)]
            if (name in exclude || picked.contains(name)) continue
            picked.add(name)
        }
        return picked.toList()
    }

    private fun pickCombined(
        category: NameCategory,
        place: PlaceKind,
        prefixes: List<String>,
        suffixes: List<String>,
        count: Int,
        exclude: Set<String>,
        random: Random,
    ): List<GeneratedName> {
        val picked = LinkedHashMap<String, String>()
        var attempts = 0
        val limit = count * 60
        while (picked.size < count && attempts < limit) {
            attempts++
            val prefix = prefixes[random.nextInt(prefixes.size)]
            val suffix = suffixes[random.nextInt(suffixes.size)]
            val name = prefix + suffix
            if (name in exclude || picked.containsKey(name)) continue
            picked[name] = describe(category, place, suffix)
        }
        return picked.map { (name, desc) -> GeneratedName(name, desc) }
    }

    /** 说明文案：按类别与后缀给用途，前缀只作为修饰词。 */
    private fun describe(category: NameCategory, place: PlaceKind, suffix: String): String =
        when (category) {
            NameCategory.Place -> when (place) {
                PlaceKind.Location -> "$suffix · 野外地形，适合作为探索或赶路的场景"
                PlaceKind.Scene -> "$suffix · 城镇内的功能性场所，可承载剧情与交易"
                PlaceKind.Dungeon -> "$suffix · 可攻略区域，建议设置层数与首领"
                PlaceKind.Faction -> "$suffix · 阵营组织，可作为委托方或敌对势力"
                PlaceKind.Skill -> "$suffix · 主动技能，消耗魔力造成效果"
                PlaceKind.Aura -> "$suffix · 被动光环，常驻提升某项能力"
                PlaceKind.Monster -> "$suffix · 魔物种族，可作杂兵或精英"
            }

            NameCategory.Medicine -> "$suffix · 消耗品，用于回复或临时增益"
            NameCategory.Herb -> "$suffix · 采集材料，用于炼药或炼成"
            NameCategory.Material -> "$suffix · 素材，用于锻造、炼金或强化"
            NameCategory.Equipment -> "$suffix · 可装备物品，提供属性或特效"
            NameCategory.Character, NameCategory.Realm -> ""
        }
}