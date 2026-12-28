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

/**
 * 游戏素材命名，整体走日系异世界幻想风格。
 *
 * 每类用自己的前后缀池，避免各类之间串味；组合规模都在数百到上千，配合去重不容易撞名。
 */
object EntityNameGenerator {

    // ---------- 意象前缀：地名、场景、副本、势力共用 ----------
    private val SCENERY_PREFIX = listOf(
        "黄昏", "晨曦", "月影", "苍月", "白雾", "银霜", "苍蓝", "绯红", "翡翠", "琉璃",
        "黄金", "白银", "漆黑", "纯白", "深绿", "暗紫", "星辉", "雷光", "焰心", "冰晶",
        "苍翠", "碧蓝", "暗夜", "破晓", "暮色", "霜降", "翠雨", "赤霞", "幽绿", "霜白",
        "远雷", "薄冰", "砂尘", "潮鸣", "风花", "雪月", "落阳", "流星", "龙脉", "妖精",
    )

    private val LOCATION_SUFFIX = listOf(
        "之森", "之湖", "之溪谷", "之平原", "之山脉", "之荒野", "之丘陵", "之湿地",
        "之海岸", "之群岛", "之王都", "之港町", "之边境", "之峡谷", "之大河",
    )

    private val SCENE_SUFFIX = listOf(
        "冒险者公会", "酒馆", "魔法商店", "炼金工房", "锻造铺", "教会", "孤儿院",
        "魔法学院", "斗技场", "拍卖行", "旅店", "马厩", "药草园", "转移阵", "大门",
    )

    private val DUNGEON_SUFFIX = listOf(
        "地下城", "迷宫", "遗迹", "魔物巢穴", "封印之塔", "试炼洞窟", "精灵之森",
        "魔王城", "古代遗迹", "深渊回廊", "水晶洞窟", "亡灵墓所", "天空回廊", "龙巢",
    )

    private val FACTION_SUFFIX = listOf(
        "骑士团", "魔法结社", "商会", "教团", "盗贼团", "暗杀组织", "炼金协会",
        "佣兵团", "冒险者公会", "守备队", "神殿", "学派",
    )

    // ---------- 技能（主动） ----------
    private val SKILL_PREFIX = listOf(
        "炎", "冰", "雷", "风", "土", "水", "光", "暗", "圣", "魔",
        "火", "霜", "雷光", "疾风", "岩石", "激流", "圣光", "暗影", "爆炎", "冰刃",
        "雷牙", "风刃", "地裂", "水镜", "神圣", "冥暗", "红莲", "苍冰", "紫电", "黄金",
    )

    private val SKILL_SUFFIX = listOf(
        "爆裂", "斩", "击", "弹", "刃", "枪", "波", "术", "破", "裂",
        "冲击", "风暴", "突刺", "扫击", "射击", "领域", "召唤", "结界", "斩击", "崩坏",
    )

    // ---------- 光环（被动） ----------
    private val AURA_PREFIX = listOf(
        "剑术", "盾术", "枪术", "弓术", "魔术", "体术", "轻业", "看破", "直觉", "幸运",
        "先制", "反击", "吸血", "再生", "耐魔", "耐毒", "耐火", "耐寒", "疾走", "怪力",
        "铁壁", "迅捷", "强运", "狩猎", "采集", "炼成", "精炼", "咏唱", "集中", "精神",
    )

    private val AURA_SUFFIX = listOf(
        "加护", "祝福", "耐性", "强化", "增幅", "精通", "心得", "素养", "直觉", "奥义",
    )

    // ---------- 魔物 ----------
    private val MONSTER_PREFIX = listOf(
        "野良", "凶暴", "上位", "古代", "变异", "腐朽", "火翼", "冰爪", "雷牙", "暗鳞",
        "白银", "黑铁", "赤目", "毒针", "巨躯", "双头", "夜行", "深潭", "岩甲", "暴食",
    )

    private val MONSTER_RACE = listOf(
        "哥布林", "史莱姆", "兽人", "骷髅兵", "亡灵骑士", "飞龙", "狼人", "食人魔",
        "石像鬼", "魅魔", "恶魔", "僵尸", "幽灵", "巨蚁", "大蜘蛛", "蜂群",
        "蜥蜴人", "半兽人", "树精", "独角兽", "奇美拉", "蛇女",
    )

    // ---------- 境界 ----------
    private val REALM_POOL = listOf(
        "见习", "下级", "中级", "上级", "特级", "英雄级", "传说级", "神话级",
        "冒险者E级", "冒险者D级", "冒险者C级", "冒险者B级", "冒险者A级", "冒险者S级",
        "学徒位阶", "初级魔导士", "中级魔导士", "上级魔导士", "宫廷魔导士", "贤者位阶",
        "白银位阶", "黄金位阶", "秘银位阶", "圣银位阶", "龙骑士位阶", "圣骑士位阶",
    )

    // ---------- 药品 ----------
    private val MEDICINE_PREFIX = listOf(
        "回复", "高级回复", "魔力", "高级魔力", "解毒", "万能", "苏生", "力量", "防御",
        "敏捷", "知性", "幸运", "经验", "圣", "治愈", "清醒", "护符", "抗魔", "精英", "王级",
    )

    private val MEDICINE_SUFFIX = listOf("药", "药水", "药剂", "圣水", "软膏", "丸药", "灵药")

    // ---------- 药材 ----------
    private val HERB_PREFIX = listOf(
        "月见", "龙胆", "精灵", "银叶", "血根", "魔力", "荧光", "星屑", "魔茸", "龙舌",
        "苍耳", "紫阳", "白莲", "火焰", "冰晶", "露草", "夜光", "雾草", "金线", "银线",
        "千年", "妖精", "古树", "神殿", "幻影", "沉眠", "微光", "蜜滴", "苦艾", "甘菊",
    )

    private val HERB_SUFFIX = listOf("草", "花", "根", "叶", "苔", "茸", "藤", "实", "藓", "蕊")

    // ---------- 材料 ----------
    private val MATERIAL_PREFIX = listOf(
        "魔", "龙", "精灵", "古代", "星", "月", "圣", "暗", "炎", "冰",
        "雷", "风", "大地", "深海", "天空", "妖精", "巨人", "恶魔", "神", "魔王",
    )

    private val MATERIAL_SUFFIX = listOf(
        "石", "结晶", "鳞", "皮", "骨", "牙", "爪", "羽", "丝", "木",
        "金属", "布", "核", "液", "粉", "砂",
    )

    // ---------- 装备 ----------
    private val EQUIPMENT_PREFIX = listOf(
        "铁", "钢", "白银", "黄金", "秘银", "奥利哈钢", "龙鳞", "魔银", "黑铁", "赤铜",
        "圣银", "苍玉", "红玉", "青玉", "星铁", "妖精", "古代", "咒", "圣", "魔",
    )

    private val EQUIPMENT_SUFFIX = listOf(
        "剑", "匕首", "长弓", "短弓", "魔杖", "法杖", "轻铠", "板甲", "皮靴", "护腕",
        "盾", "短枪", "护符", "头盔", "腰带", "披风",
    )

    /**
     * 生成一批素材名。
     *
     * @param exclude 调用方传入的近期已生成名字，用于跨批次去重
     */
    fun generate(
        category: NameCategory,
        count: Int,
        exclude: Set<String> = emptySet(),
        place: PlaceKind = PlaceKind.Location,
        random: Random = Random.Default,
    ): List<String> {
        if (count <= 0) return emptyList()

        if (category == NameCategory.Realm) {
            return pickFrom(REALM_POOL, count, exclude, random)
        }

        val (prefixes, suffixes, joiner) = when (category) {
            NameCategory.Place -> when (place) {
                PlaceKind.Location -> Triple(SCENERY_PREFIX, LOCATION_SUFFIX, "")
                PlaceKind.Scene -> Triple(SCENERY_PREFIX, SCENE_SUFFIX, "之")
                PlaceKind.Dungeon -> Triple(SCENERY_PREFIX, DUNGEON_SUFFIX, "之")
                PlaceKind.Faction -> Triple(SCENERY_PREFIX, FACTION_SUFFIX, "")
                PlaceKind.Skill -> Triple(SKILL_PREFIX, SKILL_SUFFIX, "")
                PlaceKind.Aura -> Triple(AURA_PREFIX, AURA_SUFFIX, "之")
                PlaceKind.Monster -> Triple(MONSTER_PREFIX, MONSTER_RACE, "之")
            }

            NameCategory.Medicine -> Triple(MEDICINE_PREFIX, MEDICINE_SUFFIX, "")
            NameCategory.Herb -> Triple(HERB_PREFIX, HERB_SUFFIX, "")
            NameCategory.Material -> Triple(MATERIAL_PREFIX, MATERIAL_SUFFIX, "")
            NameCategory.Equipment -> Triple(EQUIPMENT_PREFIX, EQUIPMENT_SUFFIX, "")
            NameCategory.Character, NameCategory.Realm -> return emptyList()
        }
        return pickCombined(prefixes, suffixes, joiner, count, exclude, random)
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
        prefixes: List<String>,
        suffixes: List<String>,
        joiner: String,
        count: Int,
        exclude: Set<String>,
        random: Random,
    ): List<String> {
        val picked = LinkedHashSet<String>()
        var attempts = 0
        val limit = count * 60
        while (picked.size < count && attempts < limit) {
            attempts++
            val name = prefixes[random.nextInt(prefixes.size)] +
                joiner +
                suffixes[random.nextInt(suffixes.size)]
            if (name in exclude || picked.contains(name)) continue
            picked.add(name)
        }
        return picked.toList()
    }
}