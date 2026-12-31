package com.Yunmeng.love.core.translate

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import com.Yunmeng.love.core.database.dao.TranslationCacheDao
import com.Yunmeng.love.core.database.entity.TranslationCacheEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * 轻小说阅读的自动翻译：只对非简体内容生效，译文直接替换原文，不弹任何面板。
 *
 * 判断口径：日文假名、韩文、繁体中文、非中文正文都算「非简体」，需要翻成设置里的目标语言；
 * 简体正文原样显示，不会触发任何请求。
 *
 * 请求口径：一话只发一次请求，标题与整章正文在同一个请求里翻完；作品标题与简介同理，
 * 一次请求拿到三段译文。翻好当前话后由界面层提前翻译下一话，形成「读一话、译下一话」的循环。
 */
object AutoTranslate {

    /** 一条评论译文：原文与译文成对存，界面按原文命中，不依赖顺序。 */
    data class TranslatedComment(
        val source: String,
        val text: String,
    )

    /** 一话译文：标题、整章正文，以及随整章一起翻好的本话评论。 */
    data class TranslatedEpisode(
        val title: String,
        val text: String,
        val comments: List<TranslatedComment> = emptyList(),
    )

    /** 作品头部译文：标题、宣传语、简介。 */
    data class TranslatedHeader(
        val title: String,
        val catchphrase: String,
        val introduction: String,
    )

    /** 标题行最长的合理长度，超过就当模型把正文并进了第一行，整段按正文处理。 */
    private const val TITLE_MAX_CHARS = 80

    /** 多段内容之间让模型原样保留的分隔行，要求独立成行。 */
    private const val SECTION_SEPARATOR = "<<<>>>"

    private const val MAX_CACHE_ENTRIES = 8

    /** 标题很短，缓存条数放宽，目录与榜单长期能拿到译文。 */
    private const val MAX_TITLE_ENTRIES = 256

    /** 作品头部三段一起存，条数比正文放宽。 */
    private const val MAX_HEADER_ENTRIES = 64

    /**
     * 卡片短文本热层的条数上限。
     *
     * 以前写死 256 条：列表滚两屏就把前面的挤出内存，回到上面只能重新回灌。
     * 现在条数放宽，内存由 [HOT_SHORT_CHARS] 的字符预算封顶。
     */
    private const val MAX_SHORT_ENTRIES = 4096

    /** 短文本热层的字符预算：一条短文本几十字，这个预算放得下上万条。 */
    private const val HOT_SHORT_CHARS = 1_000_000L

    /**
     * 一批短文本最多几条：卡住单次请求的体量，一屏翻一次就够。界面层按同一口径切批。
     *
     * 从 48 提到 96：一屏榜单的标题、作者名、卷名加起来常常七八十条，48 条的口径会让一屏
     * 拆成两次请求；短文本一条才几十字，96 条的合计字数和一屏简介差不多，写成一批不会
     * 明显拉长单次耗时，却能把额度从两次压到一次。
     */
    internal const val MAX_SHORT_BATCH = 96

    /**
     * 整段正文热层的条数上限。
     *
     * 以前只留 12 条：一屏榜单简介二十几条，滚一屏就把前面的挤掉，回到上面还要重新回灌甚至重翻。
     * 全量译文在库里按 cache_key 与原文指纹都能命中，热层放宽只是省掉一次回灌。
     */
    private const val MAX_BODY_ENTRIES = 512

    /** 正文热层的字符预算：约 300 万字，够放十几屏简介，内存占用封顶。 */
    private const val HOT_BODY_CHARS = 3_000_000L

    /** 「原文 → 译文」索引的字符预算：跨页面复用同一段原文，是命中率最关键的一层。 */
    private const val HOT_SOURCE_CHARS = 3_000_000L

    /** 回灌合并窗口：一屏几十条键攒一小会儿合成一次查询，不逐条打库。 */
    private const val HYDRATE_DELAY_MS = 24L

    /** 一次回灌什么都没查到时的退避上限：页面上确实没有译文时，别每 24ms 就打一次库。 */
    private const val HYDRATE_MAX_DELAY_MS = 300L

    /** 单次回灌查询最多带多少个参数：SQLite 变量上限之内，查询计划也稳。 */
    private const val HYDRATE_CHUNK = 200

    /** 待回灌键的登记上限：界面反复重组时不至于把集合撑爆。 */
    private const val MAX_WANTED_KEYS = 512

    /** 待回灌原文的登记上限：原文本身较长，压得更紧。 */
    private const val MAX_WANTED_SOURCES = 128

    /** 一次重画节拍：同一批译文落在同一帧里，避免一屏几十条各触发一次重组。 */
    private const val REVISION_COALESCE_MS = 32L

    /** 缓存统计的复用时长：库里有几百万行时，SUM 全表不该每次进设置页都跑。 */
    private const val STATS_TTL_MS = 10_000L

    /**
     * 一次请求最多带几段正文。
     *
     * 以前给到 24，一屏榜单简介一次发二十几段，模型很容易少给一段或并掉一个分隔行，
     * 整批校验不过就全部退回原文。条数压到 8：单次请求快，段数少也更不容易错对齐。
     */
    private const val MAX_BODY_BATCH = 8

    /** 批内对齐失败后逐条补翻的上限：条数太多就等下一轮窗口，不在这里死磕额度。 */
    private const val MAX_SINGLE_RETRY = 12

    /**
     * 每分钟额度低于这个数就算「额度紧张」。
     *
     * 一整窗只有九个名额：一次失败如果按「整批 → 拆半 → 逐条」连环重试，
     * 会一口气烧掉三四个名额，用户这一屏反而更慢，还容易被服务端判超频。
     * 这种情况下失败就认，等界面下一次请求再重来，把额度留给首屏。
     */
    private const val TIGHT_QUOTA_LIMIT = 12

    /** 这一份配置是不是额度紧张（每分钟次数很少）。 */
    private fun tightQuota(settings: TranslateSettings): Boolean =
        settings.rateLimited && settings.requestsPerMinute <= TIGHT_QUOTA_LIMIT

    /**
     * 上下文窗口折算成一次能送多少字。
     *
     * 中文按 1 字约 1.6 token 估（tokens * 5 / 16 就是字数），窗口只给输入一半，
     * 另一半留给系统提示词与译文输出。默认 512K 折出十六万字，远大于整屏口径，
     * 所以不动默认设置时切块行为与之前完全一致；把窗口调小才会真的把块切小。
     */
    private fun contextCharsLimit(settings: TranslateSettings): Int {
        val tokens = settings.contextWindowTokens.coerceAtLeast(1)
        return (tokens / 2 * 5 / 16).coerceAtLeast(MIN_CONTEXT_CHARS)
    }

    /**
     * 按原文共享的译文索引容量：跨页面复用同一段原文，不跟键走。
     *
     * 条数放宽到 4096，实际占用由 [HOT_SOURCE_CHARS] 的字符预算封顶，长简介不会撑爆内存。
     */
    private const val MAX_SOURCE_ENTRIES = 4096

    /** 一批正文合计字数上限：条数不是关键，一屏几百字的简介和一屏几千字的说明，耗时差一个量级。 */
    private const val BODY_BATCH_CHARS = 8000

    /** 上下文窗口折算出来的字数下限：窗口填得再小，也别退到一段一段地发。 */
    private const val MIN_CONTEXT_CHARS = 4_000

    /**
     * 短文本通道与正文通道的汇合窗口。
     *
     * 一屏的标题、作者名走短文本，简介、说明走正文，两路几乎同时提交；
     * 以前各发一次请求，一屏固定两个名额。等这么一小会儿把两路装进同一次请求，
     * 一屏就只花一个名额；窗口只等「静默」，比一个来回（一两秒）短得多，首屏不会被拖慢。
     */
    private const val MERGE_QUIET_MILLIS = 240L

    /**
     * 汇合窗口的上限：静默期一直不到也最多等这么久。
     *
     * 以前窗口从第一次入队起算、固定 200ms，两路各自先按键、按原文查一遍库，
     * 库里条目一多，一边查完另一边还没入队，窗口早过了，一屏照样发两次请求。
     * 现在改成「静默期」：只要有新内容进来就重新计时，两路挨近了才合得上；
     * 上限保证首屏不被无限等下去。
     */
    private const val MERGE_MAX_WINDOW_MILLIS = 520L

    /** 汇合窗口的检查节拍：两边都到齐就立刻发出去，不等满窗口。 */
    private const val MERGE_TICK_MILLIS = 40L

    /**
     * 队列里只剩几条极短内容时的字数口径：不超过这个字数不算「一屏」，值得多等一会儿。
     *
     * 实机日志里单话正文页最后一条「短1/正0 段=1 字=7」单独花掉一个名额、五百八十一毫秒
     * 就回来了：一条七个字的短文本占掉九分之一的名额，比多等半秒贵得多。
     * 二十四字的上限放得太低，5.13.74 日志里还有「短4/正0 段=4 字=40」与
     * 「短2/正0 段=2 字=24」两批照发，四十字与二十四字各占一个名额；
     * 上面那窗九个名额正好被这两批顶满，企划列表第四块因此干等二十八秒才发出。
     * 5.13.75 提到六十个字、静默期放到七百毫秒，5.13.75 的实机日志证明还是不够：
     * 「短4/正0 段=4 字=40」与「短2/正0 段=2 字=71」照样各花一个名额，两批合计一百一十一字
     * 顶掉一窗里最后两个空位，企划列表块二、块三两块因此整整干等二十七点五秒。
     * 静默期只是「多等一会儿」，页面本来就没有后续内容可等，等满照样单发。
     * 现在口径放宽到两百字、八段，并且名额紧张时不再单发、攥着等后面那一批一起走；
     * 5.13.87 单话页那条「短5/正0 段=5 字=82」正是被四条段数上限挡在外面单发掉的。
     */
    private const val MERGE_TINY_CHARS = 200

    /**
     * 算作「小微批」的段数上限。
     *
     * 以前卡在四条：5.13.87 单话页那条「短5/正0 段=5 字=82」正好五段，落在口径外，
     * 二百四十毫秒就单发出去，用九分之一的名额换了八十二个字。放到八段，这类滚动加载
     * 一小截的批才等得起后面的内容。
     */
    private const val MERGE_TINY_SECTIONS = 8

    /**
     * 极短小批的静默期：比常规静默期长，给同屏后续内容留出赶上来一起走的时间。
     *
     * 只影响「队列里就几条两百字以内的短文本」这一种情形，整屏内容照旧两百四十毫秒就发。
     * 5.13.88 起由七百毫秒放到一秒二：单话页滚动加载时一小截一小截地到，
     * 一秒二足够把相邻两截挨进同一个请求，比各花一个名额便宜得多。
     */
    private const val MERGE_TINY_QUIET_MILLIS = 1_200L

    /**
     * 名额紧张时极短小批的持有上限：不再「等一会儿就发」，而是攥着等同一窗口里后来那批一起走。
     *
     * 一窗九个名额，几十个字的小尾巴占掉一个，代价常常是同一屏的大块整窗干等六十一秒；
     * 5.13.75 日志里那两块干等二十七点五秒就是这么来的。这些碎片本来就不值一个名额，
     * 二十秒内只要有别的内容进队就会被一起带走，真的什么都没有才单发一次。
     */
    private const val MERGE_TINY_HOLD_MILLIS = 20_000L

    /**
     * 窗口里剩余名额不超过这个数才算紧张：极短小批此时不单独发，留着搭后面那批的车。
     *
     * 5.13.88 定成四，实机日志 #8 就露了馅：那一窗还剩两个名额，两席本来就要作废，
     * 八十二字的五段小批照旧被攥了二十秒，二十秒等待换到的额度收益是零。
     * 收紧到一：只有本窗真到最后一个名额（或已经用完）才攥着等，其余情况按常规静默期发。
     */
    private const val MERGE_TINY_TIGHT_REMAINING = 1

    /**
     * 同时在跑的合批批次数：上一批还在生成时，队列里新到的内容不该干等着它回来。
     *
     * 5.13.92 实机日志 #26「整屏 3984字」队内等了 33.5 秒，等的既不是名额也不是静默期，
     * 是同一屏上一批（#25 一万零一百零一字）还在飞——合批泵一次只装一批，第二批只能排在它后面。
     * #11 那 11.2 秒同理：窗2 最后一个名额就在干等的时候作废了。
     * 放到两批同时在跑，队伍不再被前一批堵住；额度仍然由闸门把关，并发不会因此多发一次。
     */
    private const val MERGED_BATCH_PARALLEL = 2

    /**
     * 整页内容不多时，首屏那几条不必单独发：不值得为几段内容多花一个名额。
     *
     * 超过这两个口径（段数或字数）才把首屏条目切出来先发一次，
     * 让顶栏标题不用等最后一段正文生成完。
     */
    private const val FAST_HEAD_SECTIONS = 6

    private const val FAST_HEAD_CHARS = 1_200

    /**
     * 首屏块里最多带多长的正文。
     *
     * 作品简介常常上千字，生成要十几秒；把它塞进首屏块，顶栏标题就跟着一起等，
     * 又会变成「标题比简介晚」。只有短说明才跟着首屏块走，长简介留给第二次请求。
     */
    private const val FAST_HEAD_BODY_CHARS = 400

    /** 额度日志里的来源标注：页面级的正常提交。 */
    private const val MERGE_ORIGIN_PAGE = "页面"

    /** 额度日志里的来源标注：单张卡片自己兜底补翻。 */
    private const val MERGE_ORIGIN_FALLBACK = "单卡兜底"

    /**
     * 单卡兜底每个额度窗口最多发几次。
     *
     * 一屏十几张卡各兜一次，九个名额的窗口一进页面就被吃光、接着整屏退回原文，
     * 这正是「翻不出内容却耗了约五次」最常见的来源。页面批次已经提交过就应该等它回，
     * 卡片级兜底只留最后一次机会给真漏掉的那一张。
     */
    private const val FALLBACK_PER_WINDOW = 1

    /** 页面批次刚提交后这段时间内不接单卡兜底：页面批回来翻好的卡自然就不缺了。 */
    private const val FALLBACK_GRACE_MILLIS = 6_000L

    /**
     * 一次合批最多几块内容。
     *
     * 短文本一条几十字、正文一条上千字，块数太多模型容易数错分隔行；
     * 数错一个分隔行整批就退回来重发，在九个名额的一窗里等于白扔一个。
     */
    private const val MAX_MERGED_SECTIONS = 48

    /**
     * 纯短文本合批（批里一条正文都没有）的段数上限。
     *
     * 榜单、目录、书籍列表一屏常五六十条标题，四十八段就把一屏劈成两次请求：
     * 实机日志里书籍列表、赛事作品榜每次进页都是「块1/2 短48 + 块2/2 短12~15」两次。
     * 短文本一条才几十字，六十四条合起来一两千字，比一屏简介还短，生成并不慢。
     * 混了正文的批仍守四十八段：正文长，块太大被拒会连累同批标题。
     */
    private const val MAX_MERGED_SHORT_ONLY_SECTIONS = 64

    /**
     * 首屏块自己得够分量才值得单开一次请求：至少这么多字、且至少这么多条。
     *
     * 正文超长被挡在首屏块外面时，首屏块往往只剩一条标题。实机日志里出现过为
     * 「一段三个字」和「一段四十四个字」各开一次请求，两个都瞬间返回，纯属白花名额；
     * 这点内容并回整批，跟着下一次请求一起回来，用户几乎看不出差别。
     */
    private const val MIN_FAST_HEAD_CHARS = 120

    /**
     * 合批代次：队列见底一次就换一代，首屏块资格按代发（见 [claimFastHead]）。
     *
     * 队列排空说明「这一屏的内容已经发完」，之后新到的是新一屏，该切首屏块就还能切；
     * 同一代里第一块已经切过，后续块一律整批发。
     */
    @Volatile
    private var mergeGeneration = 0L

    /** 最近一次切首屏块时所在的代次与页面：同代同页不再切第二次。 */
    @Volatile
    private var fastHeadGeneration = -1L

    @Volatile
    private var fastHeadPage = ""

    /**
     * 一次合批的输入字数上限：输出被截断一处，整批都会对不齐，宁可拆成两次请求。
     *
     * 从九千降到四千二：实机日志里一屏四十六段六千多字整批被模型直接拒绝生成，
     * 同一屏四千多字的两块却都成功。四千二是「能过」的实测区间，块小一点被拒也只废一块，
     * 不会把同批几十条短文本一起拖回原文。块数多了靠并发发出去，总时长不跟着涨。
     */
    private const val MERGED_BATCH_CHARS = 4_200

    /**
     * 合批第一刀的上限：一屏内容按这个尺寸切，比标准块大一截。
     *
     * 5.13.79 实机日志里轻小说首页同批五十九段一万三千三百九十字，被四千二的上限整除成四块，
     * 一进页面就是四次请求、再加后续滚进来的两条，一共六次。用户质疑「首页用六次额度根本不合理」，
     * 这笔账首先就来自切块：内容量除以块上限，块数只可能这么来。
     * 四千二不是模型给的上限，是从「六千零八十九字整批被拒」倒推回来的保守值，
     * 而同一屏四千四百七十五字、四千一百七十字都过了，说明四千二到六千这段其实没人试过。
     * 这里把第一刀放到七千：一万三千三字一屏只需两块，两块并发等最慢那块，
     * 一屏二十七秒左右回来，比一块四十多秒快。
     * 七千不是输出能力的上限——模型的输出上限是 65,536 token，七千字连两成都用不到，
     * 这个数字是拿「一屏切成几块」和「一块生成多久」折出来的。
     * 万一被拒或对不齐，立刻按四千二重切（见 retryBigChunk），并把大块口径关掉，不反复试探。
     */
    private const val BIG_FIRST_CHARS = 7_000
    private const val BIG_FIRST_SECTIONS = 96

    /**
     * 额度见底时的第一刀：整屏一刀发出去，一屏内容基本都装得下，只花一个名额。
     *
     * 模型给的口径是上下文 512K、单次输出 65,536 token。一万三千字中文约一万八千 token，
     * 占输出上限三成不到，一段装得下，不会因为输出被截断而对不齐。
     * 这条以前是被误解卡住的：四千二、七千都是从「六千零八十九字整批被拒」倒推回来的长度，
     * 而拒答跟长度没有严格分界（同一屏四千四百七十五字、四千二百多字都过了），
     * 是内容被拒、不是输出不够长。既然装得下，额度紧的时候就别切成两块。
     * 代价是时间：一万三千字一块要生成四十多秒，比切两块的二十七秒慢一倍。
     * 这一版按用户的口径取舍——额度比那二十秒更值钱，默认就走整屏一刀；
     * 首屏那几条标题仍然单独先发，顶栏不至于陪着等四十秒。
     * 整屏被拒或对不齐，就退到七千两块（见 bigLevel 第二档），再过硬才退回四千二。
     */
    private const val HUGE_FIRST_CHARS = 18_000

    /**
     * 输出去上限被服务端按 4,096 截时的整屏字数。
     *
     * 按 5.13.83 日志的量纲（4,096 token 换来 48 段约 11,242 字）反推，九千字留有余量。
     */
    private const val HUGE_FIRST_CHARS_TRUNCATED = 9_000
    private const val HUGE_FIRST_SECTIONS = 200

    /**
     * 窗口还剩几个名额就算紧张：少于这个数就整屏一刀，也不再为首屏单开一次请求。
     *
     * 一窗九个名额，剩下不到四个的时候，一次请求能翻完就别切两块：
     * 切两块要两个名额，后面滚进来的卡片就得干等下一个窗口。
     */
    private const val TIGHT_MERGE_REMAINING = 4

    /**
     * 整屏大块被模型拒过或对不齐，就在本进程内关掉这条通道。
     *
     * 只在「大块」被拒时关：标准块被拒跟块大小无关，不该连坐。
     * 关掉之后这个进程里所有合批都按四千二走，不再拿用户的等待去反复试探。
     */
    @Volatile
    private var bigChunkBanned = false

    /**
     * 整屏一刀那一档是不是也被拒过。
     *
     * 两档分开记：一万三千字被拒说明整屏这块挤不进一个请求，不等于七千也过不去；
     * 合成一个开关的话，整屏被拒会把七千一起关掉，之后每屏退回四千二切四块，比原来还费额度。
     */
    @Volatile
    private var hugeChunkBanned = false

    /**
     * 整屏一刀当前允许的字数：正常是 [HUGE_FIRST_CHARS]。
     *
     * 5.13.84 起请求会显式要 8,192 token 输出，一万三千字整屏应当一次装得下。
     * 若某次仍然回来「完成原因=length」，说明服务端没按客户端要的上限给、自己按 4,096 截了，
     * 那就降到 [HUGE_FIRST_CHARS_TRUNCATED]（按 4,096 token 反推约九千字）——
     * 与其每次整屏白丢一整截尾部再靠补漏去追，不如一开始就按能装下的量切。
     */
    @Volatile
    private var hugeCharsLimit = HUGE_FIRST_CHARS

    /**
     * 合批各块同时发几条：名额在一分钟里够用，串行等只会把一屏拖成三四十秒。
     *
     * 从三条提到四条：实机日志里轻小说首页一屏五十九段、一万三千三百九十字切成四块，
     * 前三条占满并发槽后第四块干等了十二秒才动（#4 比 #1 晚十二点二秒发出），
     * 整屏被拖到二十五秒。一屏四块是最常见的形态，四条一起飞整屏就是最慢那一块的时间。
     */
    private const val MERGED_SEND_PARALLEL = 4

    /** 漏掉的内容少于这个字数、又只有一两条时，不单开补漏请求：几个字不值得占一窗一个名额。 */
    private const val REFILL_MIN_CHARS = 120

    /** 单条漏段至少要这么长才进补漏批：五个字的片段补不回也看不出差别，不该占掉一个窗口名额。 */
    private const val MIN_REFILL_CHARS = 12

    /**
     * 本窗还剩 [REFILL_LOOSE_REMAINING] 席以上时，单条漏段的门槛降到三个字。
     *
     * 5.13.91 实机 #45 那条「かしけん」只有四个字，本窗还剩五席，却被十二字门槛挡在外面，
     * 日志只写「过滤后没有可补内容」，看上去像压根没有可补的东西。那几个字补回来正好落在
     * 用户一眼能看到的地方，席位本来也要作废，门槛跟着余席降下来才是真把空转席位用掉。
     */
    private const val MIN_REFILL_CHARS_LOOSE = 3

    /**
     * 本窗还剩这么多席时，一两条零星漏段也补。
     *
     * 零星不补的判据是「几个字不值得占一窗一个名额」，但名额本就要作废时这句话反过来了：
     * 5.13.90 实机 #11/#12/#19 各漏一两条，日志写「零星未补」，那几席随后照样空转。
     * 剩余够多就补一次，补不回来也不亏；剩余不多仍不补，把席位留给真正在等的内容。
     */
    private const val REFILL_LOOSE_REMAINING = 4

    /**
     * 「在飞」登记的存活时间：比一次请求最长耗时再长一点。
     *
     * 到点自动失效，不靠成对登记与注销：请求被取消、抛异常、走进补救分支都留不下永久挡板，
     * 最坏只是漏挡一次重复提交（内容没翻成时由界面重排再来）。
     */
    private const val INFLIGHT_TTL_MILLIS = 90_000L

    /**
     * 原文回显里，单条多长以内、最多几条可以按「同形免翻」收尾。
     *
     * 以前是给整批一个额度（5%、最少 2 条）：作品详情 20 条短章名漏 4 条，4 超过 maxOf(2,1)=2，
     * 于是一个都不给免，四条「第一章、第二章」全被记成漏翻，界面还挂着下次再补。
     * 改成看这一条本身——短、且没有假名谚文繁体特征字，就是中日写法一致，模型原样返回是对的。
     */
    private const val SAME_FORM_MAX_CHARS = 30

    /** 同形免翻的条数天花板：回显成片出现说明模型整体没干活，不能靠这条近路把账抹平。 */
    private const val SAME_FORM_MAX_ITEMS = 12

    /** 被模型拒绝生成后重发正文时按多少字切：切小才过得去，六千字整批重发只会再被拒一次。 */
    private const val REFUSED_BODY_CHARS = 3_000

    /**
     * 被模型拒绝生成后重发短文本时按多少条、多少字切。
     *
     * 短文本被拒以前是原样整批再发一次，等于拿同一份请求再撞一次：实机日志里
     * 二十九段九百九十七字被拒，补救「短文本批」还是二十九段九百九十七字，六百毫秒后又被拒。
     * 拆成两小批再发，内容变了才有过关机会；二十九段按十六条切正好两批，不至于把一窗名额烧光。
     */
    private const val REFUSED_SHORT_SECTIONS = 16
    private const val REFUSED_SHORT_CHARS = 600

    /**
     * 合批失败过的原文记多少条。
     *
     * 记下来是为了让这些内容下次单独走自己的通道：一条内容把整批带歪过一次，
     * 就别再让它把同一屏的标题、作者名一起拖回原文；条目有限，滚出去以后又可以再试。
     */
    private const val MERGE_QUARANTINE_LIMIT = 128

    /** 常见繁体字特征集，用来把繁体正文和简体正文区分开。 */
    private const val TRADITIONAL_MARKS =
        "這個們來時說為對麼樣國學實現發覺開關會過還進讓從見聽問題語讀書頁東車門長應與點種動當後經頭給帶話詞無變親錢麗兩"

    private val episodeCache = object : LinkedHashMap<String, TranslatedEpisode>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, TranslatedEpisode>,
        ): Boolean = size > MAX_CACHE_ENTRIES
    }

    private val headerCache = object : LinkedHashMap<String, TranslatedHeader>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, TranslatedHeader>,
        ): Boolean = size > MAX_HEADER_ENTRIES
    }

    /** 话标题单独存：正文译文只留最近几条，标题却要让目录、榜单一直显示译文。 */
    private val episodeTitleCache = object : LinkedHashMap<String, String>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, String>,
        ): Boolean = size > MAX_TITLE_ENTRIES
    }

    /** 卡片短文本热层：赛事名、宣传语、出版物标题这类不跟正文走的文本，键带前缀区分来源。 */
    private val shortTextCache = TranslateHotCache(HOT_SHORT_CHARS, MAX_SHORT_ENTRIES)

    /** 企划说明这类整段正文热层：一段几千字，不能和短文本挤同一份预算。 */
    private val bodyTextCache = TranslateHotCache(HOT_BODY_CHARS, MAX_BODY_ENTRIES)

    /**
     * 短文本的「原文 → 译文」索引。
     *
     * 同一个作品宣传语在榜单卡、参赛作品卡、作者页、作品详情页各自有一套键，
     * 只按键查的话换一个页面就查不到，于是同一段日文被翻两遍，两处译文还常不一样。
     * 翻好时顺手按原文登记一份，任何页面拿同一段原文来读都能命中同一份译文。
     */
    private val shortSourceCache = TranslateHotCache(HOT_SOURCE_CHARS, MAX_SOURCE_ENTRIES)

    /** 整段正文的「原文 → 译文」索引：作品简介在榜单、详情、书架键不同，靠它共用一份译文。 */
    private val bodySourceCache = TranslateHotCache(HOT_SOURCE_CHARS, MAX_SOURCE_ENTRIES)

    /** 已经排队等着翻的键：界面反复重组、来回滚动时不再重复排队。 */
    private val queuedShortKeys = mutableSetOf<String>()

    private val queuedBodyKeys = mutableSetOf<String>()

    /**
     * 跨通道合批的汇合队列：短文本与正文各自一段，等对方跟上就合成一次请求。
     *
     * 键做键位，同一屏反复提交不会在队列里叠出重复条目；
     * [mergeRunning] 保证同一时刻只有一个合批泵在跑，不会两次请求装同一批内容。
     */
    private val mergeLock = Any()

    private val mergeShorts = LinkedHashMap<String, Pair<String, String>>()

    private val mergeBodies = LinkedHashMap<String, Pair<String, String>>()

    /** 汇合队列里有没有首屏内容：有就整批标高优先级去抢名额。 */
    private var mergePriority = false

    /**
     * 汇合队列里首屏条目的条数：这几条整页内容多的时候要单独先发一次。
     *
     * 顶栏标题、作者名就这几条，字数很少，模型几秒就能生成完；
     * 让它们跟着整页几十条目录一起等最长的那段正文生成完，用户第一眼就只能看日文。
     */
    private var mergeHeadShorts = 0

    private var mergeHeadBodies = 0

    /**
     * 这批内容是谁提交的：页面批次、单卡兜底还是预取。
     *
     * 单卡兜底是最容易悄悄多花名额的一条路径（每张卡都可能在页面批次之后单独补一次），
     * 额度日志里必须能一眼看出这次请求是不是它花的。
     */
    private var mergeOrigin = MERGE_ORIGIN_PAGE

    /** 页面级正文批次最近一次提交的时刻：单卡兜底在这之后一小段时间内不插队。 */
    @Volatile
    private var pageBodySubmittedAt = 0L

    /** 单卡兜底的窗口计数：每个额度窗口只放一次，把名额留给页面批次。 */
    private val fallbackLock = Any()

    private var fallbackWindowStart = 0L

    private var fallbackCount = 0

    /** 上次有新内容进汇合队列的时刻：静默期从这里起算。 */
    private var mergeTouchedAt = 0L

    /** 这一批第一条内容进队的时刻：攥着不发时，日志里要说清到底等了多久。 */
    private var mergeFirstTouchedAt = 0L

    /** 攥着不发的这段时间里又进队几次：等到内容一起走，还是一条都没等到。 */
    private var mergeArrivalsDuringHold = 0

    private var mergeRunning = false

    /** 合批泵里同时在飞的批次数上限：见 [MERGED_BATCH_PARALLEL]。 */
    private val mergeBatchGate = Semaphore(MERGED_BATCH_PARALLEL)

    /** 上一批合批收尾的时刻：队内等待里「等前批」那一段靠它算出来。 */
    @Volatile
    private var mergeLastSendEndedAt = 0L

    /** 上次合批把整批带歪过的原文指纹：这些内容下次只走自己的通道，不合批。 */
    private val mergeQuarantine = LinkedHashSet<String>()

    /**
     * 译文版本号：有译文落缓存就自增。
     *
     * 目录、榜单这些列表页不持有译文对象，读这个值就能在回到列表时重新取到译文标题。
     */
    val revision = mutableIntStateOf(0)

    /** 正在翻译中的话，避免同一个下一话被重复请求。 */
    private val inFlight = mutableSetOf<String>()

    /**
     * 一组缓存键的「正在翻译」状态：短文本与整段正文各一份，逻辑共用。
     *
     * 只记在翻的键，不记失败：失败不再冷却，下一次进页面或者滚动回来就照常重排。
     */
    private class KeyStatus(private val onChange: () -> Unit) {

        private val pending = mutableSetOf<String>()

        fun isPending(key: String): Boolean = synchronized(pending) { key in pending }

        fun pendingCount(): Int = synchronized(pending) { pending.size }

        fun begin(keys: Collection<String>) {
            if (keys.isEmpty()) return
            synchronized(pending) { pending.addAll(keys) }
            onChange()
        }

        fun end(keys: Collection<String>) {
            if (keys.isEmpty()) return
            val unique = keys.toSet()
            synchronized(pending) { pending.removeAll(unique) }
            onChange()
        }

        fun clear() {
            synchronized(pending) { pending.clear() }
            onChange()
        }
    }

    /**
     * 翻译状态版本号：有键进入/退出「正在翻译」时自增。
     *
     * 界面读这个值就能在下一帧显示「正在翻译」，不需要改缓存读取口径。
     */
    val statusRevision = mutableIntStateOf(0)

    private fun bumpStatus() {
        statusRevision.intValue = statusRevision.intValue + 1
    }

    private val shortStatus = KeyStatus { bumpStatus() }

    private val bodyStatus = KeyStatus { bumpStatus() }

    /**
     * 正在翻的评论原文。
     *
     * 同一话被两个入口同时打开时（5.13.86 日志里 #4 与 #7 都是「话评论 段=8 字=432」），
     * 两边各自查缓存都是空的，于是同一批评论各花一个名额翻两遍。这里给在飞的原文挂个记号，
     * 后到的那批看到已经在飞就跳过——省下的就是实打实一个窗口名额。
     */
    private val commentInflight: MutableSet<String> =
        java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** 这条卡片短文本是否正在翻译。 */
    fun isShortPending(key: String): Boolean = shortStatus.isPending(key.trim())

    /** 这段整段正文是否正在翻译。 */
    fun isBodyPending(key: String): Boolean = bodyStatus.isPending(key.trim())

    /** 当前一共还有多少条在翻。 */
    fun pendingCount(): Int = shortStatus.pendingCount() + bodyStatus.pendingCount()

    /**
     * 这批短文本里是否还有「该翻、还没翻过」的条目。
     *
     * 状态提示只看它，页面本身没有日文或者已经翻完时就该立刻闭嘴，
     * 不再用全局 pending 计数判断，免得别的页面在排队这里一直显示正在翻译。
     */
    fun hasUntranslatedShort(items: List<Pair<String, String>>): Boolean =
        items.any { (key, source) ->
            val k = key.trim()
            val s = source.trim()
            k.isNotEmpty() && s.isNotEmpty() &&
                needsShortTranslation(s) &&
                cachedShortText(k) == null &&
                cachedShortTextBySource(s) == null
        }

    // ---------- 读缓存的基础设施 ----------

    private val wantedShortKeys = ConcurrentHashMap.newKeySet<String>()

    private val wantedBodyKeys = ConcurrentHashMap.newKeySet<String>()

    private val wantedShortSources = ConcurrentHashMap.newKeySet<String>()

    private val wantedBodySources = ConcurrentHashMap.newKeySet<String>()

    /** 有回灌任务在等合并窗口，避免每读一次就起一个协程。 */
    @Volatile
    private var hydrateScheduled = false

    /** 下一次回灌的等待时长：连续查空就逐步拉长，查到东西后立刻回到最灵敏的窗口。 */
    @Volatile
    private var hydrateDelay = HYDRATE_DELAY_MS

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var bumpPending = false

    private val bumpOnMain = Runnable {
        bumpPending = false
        revision.intValue = revision.intValue + 1
    }

    /** 缓存统计快照：库大了以后 SUM / COUNT 都不便宜。 */
    @Volatile
    private var statsCache: Pair<Int, Int>? = null

    @Volatile
    private var statsAt = 0L

    /**
     * 去掉首尾空白，只是能不复制就不复制。
     *
     * 以前每次读缓存都对整段原文 trim：一段几千字的简介每帧复制一份，
     * 复制出来的新字符串还要重算 hashCode，列表滚动时白白吃掉主线程时间。
     * 首尾本来就干净的字符串直接返回原对象，哈希缓存也能一直复用。
     */
    private fun normalizeText(value: String): String? {
        if (value.isEmpty()) return null
        return if (!value[0].isWhitespace() && !value[value.length - 1].isWhitespace()) {
            value
        } else {
            value.trim().ifEmpty { null }
        }
    }

    /**
     * 原文指纹：长度 + 64 位 FNV-1a。
     *
     * 入库时存这一列并按 (kind, source_hash) 建索引，按原文查译文就是一次索引命中；
     * 整段原文不当 SQL 参数，也就不会把上千字的字符串塞进查询语句。
     */
    private fun sourceFingerprint(source: String): String {
        var hash = -3750763034362895579L
        for (index in source.indices) {
            hash = hash xor source[index].code.toLong()
            hash *= 1099511628211L
        }
        hash = hash xor (source.length.toLong() shl 32)
        return source.length.toString() + ":" + java.lang.Long.toHexString(hash)
    }

    /** 内存里没有这条键：登记一下，后台合并成一次查询回灌。 */
    private fun wantShortKey(key: String) {
        if (cacheDaoProvider == null) return
        if (wantedShortKeys.size >= MAX_WANTED_KEYS) return
        if (wantedShortKeys.add(key)) scheduleHydrate()
    }

    private fun wantBodyKey(key: String) {
        if (cacheDaoProvider == null) return
        if (wantedBodyKeys.size >= MAX_WANTED_KEYS) return
        if (wantedBodyKeys.add(key)) scheduleHydrate()
    }

    private fun wantShortSource(source: String) {
        if (cacheDaoProvider == null) return
        if (wantedShortSources.size >= MAX_WANTED_SOURCES) return
        if (wantedShortSources.add(source)) scheduleHydrate()
    }

    private fun wantBodySource(source: String) {
        if (cacheDaoProvider == null) return
        if (wantedBodySources.size >= MAX_WANTED_SOURCES) return
        if (wantedBodySources.add(source)) scheduleHydrate()
    }

    private fun scheduleHydrate() {
        synchronized(this) {
            if (hydrateScheduled) return
            hydrateScheduled = true
        }
        ioScope.launch {
            delay(hydrateDelay)
            hydrateScheduled = false
            runCatching { hydrateFromDisk() }
        }
    }

    private fun drainWanted(set: MutableSet<String>): List<String> {
        if (set.isEmpty()) return emptyList()
        val out = ArrayList<String>(set.size)
        val iterator = set.iterator()
        while (iterator.hasNext()) {
            out += iterator.next()
            iterator.remove()
        }
        return out
    }

    /**
     * 把库里已经翻好的译文灌回热层。
     *
     * 全量译文在库，热层只留最近看的；读不到时登记，攒一小会儿合成一次 IN 查询，
     * 译文到了再靠 [bumpRevision] 让界面重画。整个过程不占主线程，也不会因为缓存很大而变慢。
     */
    private suspend fun hydrateFromDisk() {
        val dao = cacheDao ?: return
        val shortKeys = drainWanted(wantedShortKeys)
        val bodyKeys = drainWanted(wantedBodyKeys)
        val shortSources = drainWanted(wantedShortSources)
        val bodySources = drainWanted(wantedBodySources)
        if (shortKeys.isEmpty() && bodyKeys.isEmpty() && shortSources.isEmpty() && bodySources.isEmpty()) {
            return
        }
        var loaded = false
        val wanted = ArrayList<String>(shortKeys.size + bodyKeys.size)
        shortKeys.forEach { wanted += "$KIND_SHORT:$it" }
        bodyKeys.forEach { wanted += "$KIND_EVENT_BODY:$it" }
        for (part in wanted.chunked(HYDRATE_CHUNK)) {
            val rows = runCatching { dao.findByKeys(part) }.getOrNull().orEmpty()
            for (row in rows) {
                val text = row.translated
                if (text.isBlank()) continue
                when (row.kind) {
                    KIND_SHORT -> {
                        val key = row.cacheKey.removePrefix("$KIND_SHORT:")
                        if (key.isNotEmpty()) {
                            shortTextCache.put(key, text)
                            loaded = true
                        }
                    }

                    KIND_EVENT_BODY -> {
                        val key = row.cacheKey.removePrefix("$KIND_EVENT_BODY:")
                        if (key.isNotEmpty()) {
                            bodyTextCache.put(key, text)
                            loaded = true
                        }
                    }
                }
            }
        }
        val byShortSource = hydrateSourceIndex(dao, shortSources, KIND_SHORT, shortSourceCache)
        val byBodySource = hydrateSourceIndex(dao, bodySources, KIND_EVENT_BODY, bodySourceCache)
        if (loaded || byShortSource || byBodySource) {
            hydrateDelay = HYDRATE_DELAY_MS
            bumpRevision()
        } else {
            hydrateDelay = (hydrateDelay * 2).coerceAtMost(HYDRATE_MAX_DELAY_MS)
        }
    }

    /** 按原文指纹回灌「原文 → 译文」索引：跨页面、冷启动都靠这一层，不重翻。 */
    private suspend fun hydrateSourceIndex(
        dao: TranslationCacheDao,
        sources: List<String>,
        kind: String,
        target: TranslateHotCache,
    ): Boolean {
        if (sources.isEmpty()) return false
        val byFingerprint = LinkedHashMap<String, String>(sources.size)
        sources.forEach { source -> byFingerprint[sourceFingerprint(source)] = source }
        var loaded = false
        for (part in byFingerprint.keys.toList().chunked(HYDRATE_CHUNK)) {
            val rows = runCatching { dao.findBySourceHashes(kind, part) }.getOrNull().orEmpty()
            for (row in rows) {
                val fingerprint = row.sourceHash
                if (fingerprint.isEmpty()) continue
                val source = byFingerprint[fingerprint] ?: continue
                val text = row.translated
                if (text.isBlank()) continue
                target.put(source, text)
                loaded = true
            }
        }
        return loaded
    }

    /**
     * 译文到了要让界面重画，但一屏几十条译文不该触发几十次重组。
     *
     * 主线程调用立刻生效；后台写缓存时合并到同一个 32ms 节拍，一屏只重画一次。
     */
    private fun bumpRevision() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            revision.intValue = revision.intValue + 1
            return
        }
        if (bumpPending) return
        bumpPending = true
        mainHandler.postDelayed(bumpOnMain, REVISION_COALESCE_MS)
    }

    // ---------- 持久化 ----------

    private const val KIND_TITLE = "episode_title"
    private const val KIND_BODY = "episode_body"
    private const val KIND_COMMENT = "episode_comment"
    private const val KIND_HEADER = "work_header"
    private const val KIND_WORK_TITLE = "work_title"
    private const val KIND_SHORT = "short_text"
    private const val KIND_EVENT_BODY = "event_body"

    /** 正文切片长度：远离 SQLite 单行 2MB 上限，又不会碎得太厉害。 */
    private const val BODY_CHUNK = 12_000

    /**
     * 阅读页正文分块尺寸：一次请求只让模型生成这么多字，几十秒的等待就压到几秒。
     *
     * 从四千降到三千：实机日志里单话正文五千八百零二字仍然一块发，「话正文块1/1」生成
     * 二十点五秒，是整份日志里最慢的一屏。分块阈值（本值的一点五倍）随之下移到四千五，
     * 五千八百字切成两块并发，等最慢的三千字那一块，二十秒压到十几秒。
     */
    private const val EPISODE_CHUNK_CHARS = 3_000

    /** 一话最多切几块：块越多越吃每分钟额度，三块是速度与额度的平衡点。 */
    private const val EPISODE_MAX_CHUNKS = 3

    /** 同一话的几块同时发，等最慢的一块，而不是一块接一块排队。 */
    private const val EPISODE_PARALLEL = 3

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** DAO 的提供方：由 Application 注入容器的取法，注入本身不碰数据库。 */
    @Volatile
    private var cacheDaoProvider: (() -> TranslationCacheDao?)? = null

    @Volatile
    private var resolvedCacheDao: TranslationCacheDao? = null

    /**
     * 取缓存表 DAO：第一次真正要读写译文时才向容器要，容器再懒建 Room 实例。
     *
     * 启动时注入的是取法而不是实例——以前在 Application.onCreate 里直接传
     * container.translationCacheDao，会在首帧之前把数据库构建（schema 校验、
     * 打开辅助器）串到主线程上；而首屏根本不用翻译缓存。
     */
    private val cacheDao: TranslationCacheDao?
        get() = resolvedCacheDao ?: cacheDaoProvider?.invoke()?.also { resolvedCacheDao = it }

    /** 由 Application 在启动时注入 DAO 的取法，之后所有译文都会落库。 */
    fun init(provider: () -> TranslationCacheDao?) {
        cacheDaoProvider = provider
    }

    private fun episodeOrigin(episodeId: String) = "episode:$episodeId"

    private fun workOrigin(workId: String) = "work:$workId"

    fun cachedEpisode(episodeId: String): TranslatedEpisode? =
        synchronized(episodeCache) { episodeCache[episodeId] }

    fun storeEpisode(episodeId: String, value: TranslatedEpisode) {
        putEpisodeMemory(episodeId, value)
        persistEpisode(episodeId, value)
        bumpRevision()
    }

    /** 只放内存，不写库：从库里读回来的数据用它，避免又写一遍。 */
    private fun putEpisodeMemory(episodeId: String, value: TranslatedEpisode) {
        synchronized(episodeCache) { episodeCache[episodeId] = value }
        val translatedTitle = value.title.trim()
        if (translatedTitle.isNotEmpty()) {
            synchronized(episodeTitleCache) { episodeTitleCache[episodeId] = translatedTitle }
        }
    }

    /** 一话标题的译名：没有译文就是站点原标题。 */
    fun episodeTitle(episodeId: String, fallback: String): String {
        synchronized(episodeTitleCache) { episodeTitleCache[episodeId] }
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        return cachedEpisode(episodeId)?.title?.takeIf { it.isNotBlank() } ?: fallback
    }

    /** 本话评论译文，按原文文本取值，取不到就用原文。 */
    fun commentText(episodeId: String, source: String): String? {
        val key = source.trim()
        if (key.isEmpty()) return null
        return cachedEpisode(episodeId)?.comments
            ?.firstOrNull { it.source == key }
            ?.text
            ?.takeIf { it.isNotBlank() }
    }

    fun cachedHeader(workId: String): TranslatedHeader? =
        synchronized(headerCache) { headerCache[workId] }

    fun storeHeader(workId: String, value: TranslatedHeader) {
        // 整块翻译与分段降级可能先后落库，空段不要抹掉已经翻好的旧译文
        val previous = cachedHeader(workId)
        val merged = TranslatedHeader(
            title = value.title.ifBlank { previous?.title.orEmpty() },
            catchphrase = value.catchphrase.ifBlank { previous?.catchphrase.orEmpty() },
            introduction = value.introduction.ifBlank { previous?.introduction.orEmpty() },
        )
        synchronized(headerCache) { headerCache[workId] = merged }
        persistHeader(workId, merged)
        bumpRevision()
    }

    /**
     * 一条缓存值能不能当译文用：空串不算，和原文一字不差也不算。
     *
     * 翻译失败时会把原文写回缓存当兜底，这种值再被当成译文读出来，
     * 顶栏就会一直停在日文，后面翻好了也换不回来。这里统一挡掉。
     */
    private fun translatedOrNull(candidate: String?, fallback: String): String? {
        if (candidate == null || candidate.isEmpty()) return null
        // 首尾干净的字符串不做复制，长简介在列表里每帧都要比一次
        val value = normalizeText(candidate) ?: return null
        val source = normalizeText(fallback) ?: return value
        return value.takeIf { it != source }
    }

    /**
     * 作品标题的译名：按原文索引 → 作品头部译文 → 榜单键缓存 → 原文。
     *
     * 原文索引排在最前：同一句标题在榜单、详情、书架可能是三个键、甚至两份不同译法，
     * 按原文取到的那一份才是全站统一的；头部译文放在后面，
     * 因为老版本存过整块头部译文，里面的旧译名不该压过后来按原文翻好的新译名。
     */
    fun workTitle(workId: String, fallback: String): String =
        translatedOrNull(cachedShortTextBySource(fallback), fallback)
            ?: translatedOrNull(cachedHeader(workId)?.title, fallback)
            ?: translatedOrNull(cachedBodyTextBySource(fallback), fallback)
            ?: fallback

    /** 作品简介的译名：没有译文就是原文。 */
    fun workIntroduction(workId: String, fallback: String): String =
        translatedOrNull(cachedBodyTextBySource(fallback), fallback)
            ?: translatedOrNull(cachedHeader(workId)?.introduction, fallback)
            ?: translatedOrNull(cachedShortTextBySource(fallback), fallback)
            ?: fallback

    /** 作品宣传语的译名：没有译文就是原文。 */
    fun workCatchphrase(workId: String, fallback: String): String =
        translatedOrNull(cachedShortTextBySource(fallback), fallback)
            ?: translatedOrNull(cachedHeader(workId)?.catchphrase, fallback)
            ?: translatedOrNull(cachedBodyTextBySource(fallback), fallback)
            ?: fallback

    /**
     * 卡片上一条短文本的译名：按原文索引 → 按键缓存 → 正文通道 → 原文。
     *
     * 按键缓存排第二：同一个键被另一段原文写过（书籍列表与详情标题字段不完全一致时会发生），
     * 先按原文取才不会把别人的译名显示出来。原文索引在前面，同一段原文全站只有一份译法。
     */
    fun shortText(key: String, fallback: String): String =
        translatedOrNull(cachedShortTextBySource(fallback), fallback)
            ?: translatedOrNull(cachedShortText(key), fallback)
            // 同一段原文可能先在正文通道翻过（企划里的参加作品简介就是），这里也认那份译文
            ?: translatedOrNull(cachedBodyTextBySource(fallback), fallback)
            ?: fallback

    /** 已经翻好的卡片短文本；内存里没有就登记一次后台回灌，返回值仍是 null 不阻塞这一帧。 */
    fun cachedShortText(key: String): String? {
        val trimmed = normalizeText(key) ?: return null
        shortTextCache.get(trimmed)?.takeIf { it.isNotBlank() }?.let { return it }
        wantShortKey(trimmed)
        return null
    }

    /**
     * 按原文查短文本译文：不管这段原文在别的页面用的是哪个键，翻过就能命中。
     *
     * 卡片、详情、榜单各页各建键，只按键查会让同一段日文被反复送去翻译，
     * 翻出来的两份译文还会不一样；按原文兜一层，全站同一段原文只有一份译文。
     */
    fun cachedShortTextBySource(source: String): String? {
        val trimmed = normalizeText(source) ?: return null
        shortSourceCache.get(trimmed)?.takeIf { it.isNotBlank() }?.let { return it }
        wantShortSource(trimmed)
        return null
    }

    /**
     * 一屏卡片的短文本合成一次请求：赛事名、宣传语、出版物标题都走这里。
     *
     * 只翻还没有译文、并且确实不是简体的那些；条数对不上就整批放弃，卡片继续显示原文。
     * 一次调用只花一次请求额度，和正文翻译共用同一个每分钟限额，超了由 TranslateClient 排队。
     */
    suspend fun translateShortTexts(
        client: TranslateClient,
        settings: TranslateSettings,
        items: List<Pair<String, String>>,
        /** 首屏那几条（顶部标题、赛事名）标记成高优先级，额度紧张时能插队先发。 */
        priority: Boolean = false,
        /** 写进额度日志的来源标注：补救重发要能和自己单独区分开。 */
        label: String = "短文本批",
    ): Result<Map<String, String>> {
        val pending = items
            .map { (key, source) -> key.trim() to source.trim() }
            .filter { (key, source) -> key.isNotEmpty() && source.isNotEmpty() }
            .filter { (key, source) ->
                cachedShortText(key) == null &&
                    cachedShortTextBySource(source) == null &&
                    cachedBodyTextBySource(source) == null
            }
            .filter { (_, source) -> needsShortTranslation(source) || needsTranslation(source) }
            .distinctBy { it.first }
        if (pending.isEmpty()) return Result.success(emptyMap())
        val pendingKeys = pending.map { it.first }
        shortStatus.begin(pendingKeys)
        return try {
            // 一屏条目数超过单批上限时分批继续翻，别把后半屏一直留在原文
            if (pending.size > MAX_SHORT_BATCH) {
                return runShortBatches(client, settings, pending, priority, label)
            }
            val whole = runShortBatch(client, settings, pending, pendingKeys, priority, label)
            if (whole.isSuccess || pending.size <= 1) return whole
            // 额度很紧：拆半 + 逐条要再吃两三个名额，还不如这次认输、等界面下次再翻
            if (tightQuota(settings)) return whole
            // 整批失败通常是模型少给或并了分隔行：拆成两半各发一次，别让一条坏文本废掉一整屏
            val half = pending.size / 2
            val merged = LinkedHashMap<String, String>()
            var lastError: Throwable? = whole.exceptionOrNull()
            listOf(pending.subList(0, half), pending.subList(half, pending.size)).forEach { part ->
                val keys = part.map { it.first }
                shortStatus.begin(keys)
                try {
                    runShortBatch(client, settings, part, keys, priority, label)
                        .onSuccess { merged.putAll(it) }
                        .onFailure { lastError = it }
                } finally {
                    shortStatus.end(keys)
                }
            }
            if (merged.isEmpty() && pending.size <= MAX_SINGLE_RETRY) {
                // 拆半还错对齐：逐条补翻，一屏里个别坏文本不会把整批拖回原文
                pending.forEach { item ->
                    val keys = listOf(item.first)
                    shortStatus.begin(keys)
                    try {
                        runShortBatch(client, settings, listOf(item), keys, priority)
                            .onSuccess { merged.putAll(it) }
                            .onFailure { lastError = it }
                    } finally {
                        shortStatus.end(keys)
                    }
                }
            }
            if (merged.isEmpty()) Result.failure(lastError ?: TranslateException("译文分段没有对齐"))
            else Result.success(merged)
        } finally {
            shortStatus.end(pendingKeys)
        }
    }

    /**
     * 界面提交一批短文本：立刻返回，请求跑在 [ioScope] 里。
     *
     * 以前界面在自己的 LaunchedEffect 里等请求，滚动一屏就换一次签名，正在跑的请求被连着取消，
     * 一屏长一点的内容永远翻不完（榜单简介一直停在日文就是这么来的）。
     * 现在入队之后就不再受界面重组、滚动、离屏影响，只按每分钟额度排队，翻完直接落缓存。
     */
    fun requestShortTexts(
        client: TranslateClient,
        settings: TranslateSettings,
        items: List<Pair<String, String>>,
        priorityCount: Int = 0,
    ) {
        if (items.isEmpty()) return
        val wanted = items
            .map { (key, source) -> key.trim() to source.trim() }
            .filter { (key, source) -> key.isNotEmpty() && source.isNotEmpty() }
            .distinctBy { it.first }
        if (wanted.isEmpty()) return
        val prioritySize = priorityCount.coerceIn(0, wanted.size)
        ioScope.launch {
            val queued = mutableListOf<Pair<String, String>>()
            try {
                // 先把库里翻好的读回内存：翻过的条目不再排队，也不为它再花一次额度
                preloadShortTexts(wanted.map { it.first })
                // 按原文查库放在合批发出前统一做（见 sendMergedBatch）：
                // 两路各自在入口查一遍，查完的时间差会把汇合窗口顶掉，一屏又变成两次请求
                // 排在最前面的几条是用户正盯着的那一段（作品页头部标题、赛事名）：
                // 以前和目录、卡片一起排在队尾，一屏几十条时最该翻的那一条反而最后才轮到，
                // 顶栏就一直停在日文。现在它们排在批首，并且所在那一批标成高优先级去抢名额。
                val head = mutableListOf<Pair<String, String>>()
                val tail = mutableListOf<Pair<String, String>>()
                wanted.forEachIndexed { index, pair ->
                    val (key, source) = pair
                    val cached =
                        cachedShortText(key) != null ||
                            cachedShortTextBySource(source) != null ||
                            cachedBodyTextBySource(source) != null
                    if (cached || shortStatus.isPending(key)) return@forEachIndexed
                    if (!needsShortTranslation(source) && !needsTranslation(source)) return@forEachIndexed
                    if (index < prioritySize) {
                        head += pair
                    } else {
                        tail += pair
                    }
                }
                // 滚动会让同一屏反复提交，这里只让第一次排进队列
                val freshHead = synchronized(queuedShortKeys) { head.filter { queuedShortKeys.add(it.first) } }
                val fresh = synchronized(queuedShortKeys) { tail.filter { queuedShortKeys.add(it.first) } }
                queued += freshHead
                queued += fresh
                // 名额比速度更稀缺：短文本与正文不再各发一次请求。
                // 一屏的标题、作者名与简介几乎是同时提交的，两路合一次请求，
                // 一屏就从两次额度压到一次；汇合窗口只有 200ms，比一个来回短得多。
                // 以前 head（首屏那 1~4 条）单独一批、tail 再一批，一屏固定烧两次额度；
                // 现在按顺序整块进汇合队列，第一块天然含首屏条目并标成高优先级去抢名额。
                stageMergedBatch(
                    client = client,
                    settings = settings,
                    shorts = freshHead + fresh,
                    priority = freshHead.isNotEmpty(),
                    // 批首这几条是用户第一眼看的标题、作者名：整页内容多时单独先发一次
                    headShorts = freshHead.size,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // 失败不在这里再抛：界面下一次重组时会把这条内容重新排进来
                synchronized(queuedShortKeys) { queued.forEach { queuedShortKeys.remove(it.first) } }
            }
        }
    }

    /**
     * 单卡兜底能不能发：页面批刚提交不久先不发，本窗口已经兜过一次也不再发。
     *
     * 返回 true 才允许插队，这样一屏最多被兜底拿走一个名额，剩下的全给页面批次。
     */
    private fun takeFallbackSlot(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (pageBodySubmittedAt > 0 && now - pageBodySubmittedAt < FALLBACK_GRACE_MILLIS) return false
        synchronized(fallbackLock) {
            if (fallbackWindowStart == 0L || now - fallbackWindowStart >= TRANSLATE_WINDOW_MILLIS) {
                fallbackWindowStart = now
                fallbackCount = 0
            }
            if (fallbackCount >= FALLBACK_PER_WINDOW) return false
            fallbackCount += 1
            return true
        }
    }

    /** 界面提交一批整段正文（简介、企划说明）：语义同 [requestShortTexts]，不随界面取消。 */
    fun requestBodyTexts(
        client: TranslateClient,
        settings: TranslateSettings,
        items: List<Pair<String, String>>,
        /** 头部这几条排在批首并整批标高优先级：整屏一起等模型回时，首屏正文不会跟着最后一条上桌。 */
        priorityCount: Int = 0,
        /** 是不是单张卡片自己兜底补翻：兜底名额单独限流，不许把一屏的额度吃光。 */
        fallback: Boolean = false,
    ) {
        if (items.isEmpty()) return
        if (fallback && !takeFallbackSlot()) return
        if (!fallback) pageBodySubmittedAt = SystemClock.elapsedRealtime()
        val wanted = items
            .map { (key, source) -> key.trim() to source.trim() }
            .filter { (key, source) -> key.isNotEmpty() && source.isNotEmpty() }
            .distinctBy { it.first }
        if (wanted.isEmpty()) return
        ioScope.launch {
            val queued = mutableListOf<Pair<String, String>>()
            try {
                preloadLongTexts(wanted.map { it.first })
                // 按原文查库同样挪到合批发出前统一做：两路各自先查一遍，时间差会把汇合窗口顶掉
                val fresh = wanted.filter { (key, source) ->
                    cachedBodyText(key) == null &&
                        cachedBodyTextBySource(source) == null &&
                        cachedShortTextBySource(source) == null &&
                        !bodyStatus.isPending(key) &&
                        needsTranslation(source)
                }
                queued += synchronized(queuedBodyKeys) { fresh.filter { queuedBodyKeys.add(it.first) } }
                // 名额比速度更稀缺：正文不再单独发一次请求，先和同一屏的短文本汇合。
                // 以前短文本一次、正文一次，一屏正文固定烧两次额度；而分开只让首屏正文早回一点，
                // 剩下的仍要再等一个来回。现在两路合一次请求，一屏装得下就只花一个名额；
                // 条数与字数超限时由合批自己切块，第一块算首屏、标高优先级，后面的块不再抢名额。
                stageMergedBatch(
                    client = client,
                    settings = settings,
                    bodies = queued,
                    priority = priorityCount > 0,
                    // 首屏那几段正文（作品简介）整页内容多时一起跟着首屏块先发
                    headBodies = priorityCount,
                    origin = if (fallback) MERGE_ORIGIN_FALLBACK else MERGE_ORIGIN_PAGE,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // 同上：失败由 Status 记账
                synchronized(queuedBodyKeys) { queued.forEach { queuedBodyKeys.remove(it.first) } }
            }
        }
    }

    // ---------- 跨通道合批：一屏只花一个名额 ----------

    /** 一批合批内容：短文本一段、正文一段，各自按自己的口径回写缓存。 */
    private class MergedPart(
        val shorts: List<Pair<String, String>>,
        val bodies: List<Pair<String, String>>,
    ) {
        val size: Int get() = shorts.size + bodies.size
    }

    /** 一块待发内容：装好的批、要不要抢名额、日志来源标注、是不是整屏大块。 */
    private data class MergedSend(
        val part: MergedPart,
        val priority: Boolean,
        val tag: String,
        /** 大块档位：0 标准口径、1 七千字、2 整屏一刀。被拒时只关掉自己那一档。 */
        val level: Int,
        /** 分块决策的一句话自证，只挂在第一块上，块块都写等于没写。 */
        val note: String = "",
    )

    /** 汇合队列取出来的内容：两路条目、首屏条数、要不要抢名额。 */
    private class MergedDrain(
        val shorts: List<Pair<String, String>>,
        val bodies: List<Pair<String, String>>,
        val headShorts: Int,
        val headBodies: Int,
        val priority: Boolean,
        val origin: String,
    )

    /**
     * 把一屏的短文本与正文放进同一个汇合队列，等两路到齐后合成一次请求发出去。
     *
     * 额度是每分钟九个，一屏内容却分两路提交：卡片标题走短文本，简介与说明走正文。
     * 以前两路各发一次请求，一屏固定两个名额；两路几乎同时提交，合成一次就只花一个。
     * 汇合只在很短的时间里做（等 [MERGE_QUIET_MILLIS] 的静默），两路都到齐就立刻发，不等满窗口。
     */
    private fun stageMergedBatch(
        client: TranslateClient,
        settings: TranslateSettings,
        shorts: List<Pair<String, String>> = emptyList(),
        bodies: List<Pair<String, String>> = emptyList(),
        priority: Boolean = false,
        headShorts: Int = 0,
        headBodies: Int = 0,
        /** 这批内容是谁提交的，只用于额度日志里的来源标注。 */
        origin: String = MERGE_ORIGIN_PAGE,
    ) {
        if (shorts.isEmpty() && bodies.isEmpty()) return
        val start = synchronized(mergeLock) {
            // 队列此前是空的：这一批从这里开始攥，等到一起走的内容有几条也一并记下
            val wasEmpty = mergeShorts.isEmpty() && mergeBodies.isEmpty()
            if (wasEmpty) {
                mergeFirstTouchedAt = SystemClock.elapsedRealtime()
                mergeArrivalsDuringHold = 0
            }
            mergeArrivalsDuringHold += 1
            shorts.forEach { (key, source) -> mergeShorts[key] = key to source }
            bodies.forEach { (key, source) -> mergeBodies[key] = key to source }
            if (priority) mergePriority = true
            // 兜底来源只在「这一批就它自己」时才标兜底：兜底提交常常顺带把页面批没发走的
            // 短文本、简介一起装进同一个请求，整批标成单卡兜底，日志就把整页的账记到一张卡头上了
            if (origin != MERGE_ORIGIN_PAGE &&
                mergeShorts.isEmpty() && mergeBodies.isEmpty()
            ) {
                mergeOrigin = origin
            }
            // 首屏条数按批首位置记：两路各自的首屏条目都在自己那段的最前面
            if (headShorts > 0) mergeHeadShorts = headShorts.coerceAtMost(mergeShorts.size)
            if (headBodies > 0) mergeHeadBodies = headBodies.coerceAtMost(mergeBodies.size)
            mergeTouchedAt = SystemClock.elapsedRealtime()
            if (mergeRunning) {
                false
            } else {
                mergeRunning = true
                true
            }
        }
        if (start) ioScope.launch { pumpMergedBatch(client, settings) }
    }

    /** 两路都有人在等：可以立刻合批发出去，不必等满汇合窗口。 */
    private fun bothChannelsWaiting(): Boolean = synchronized(mergeLock) {
        mergeShorts.isNotEmpty() && mergeBodies.isNotEmpty()
    }

    /**
     * 队列里是不是只剩几条极短内容：这种批不值得为几十个字单花一个名额。
     *
     * 段数与字数双条件都满足才算——真是一整屏内容时照旧两百四十毫秒就发出去。
     * 段数上限从两条一路放到八条：四十个字的小尾巴常是四条短文本，
     * 而滚动加载那一小截常常五到八条一起到，按四条算照样漏在外面。
     */
    private fun tinyBatchPending(): Boolean = synchronized(mergeLock) {
        // 首屏内容不按小微批拖着：顶栏标题、用户正盯着的那几条晚一秒二上屏，比多花一个名额更难受
        if (mergePriority) return@synchronized false
        val count = mergeShorts.size + mergeBodies.size
        if (count == 0 || count > MERGE_TINY_SECTIONS) return@synchronized false
        val chars = mergeShorts.values.sumOf { it.second.length } +
            mergeBodies.values.sumOf { it.second.length }
        chars <= MERGE_TINY_CHARS
    }

    /**
     * 当前窗口还剩几个名额：顶栏那份快照就是每次过闸门当场更新的，和用户看到的一致。
     *
     * 限流关掉（没配上每分钟上限）时按「很宽裕」处理，不让极短小批白等二十秒。
     */
    private fun quotaRemaining(): Int {
        val quota = TranslateQuotaMonitor.state.value
        if (!quota.enabled || quota.limit <= 0) return Int.MAX_VALUE
        return (quota.limit - quota.used).coerceAtLeast(0)
    }

    /**
     * 本窗此刻还剩几席：窗口过期按满额算，与顶栏、闸门一个口径。
     *
     * [quotaRemaining] 直接拿快照里的 used 减，快照只在过闸门时更新；窗口已经翻过去却没有新请求
     * 进来时它还会说「只剩一席」，用它判断要不要切块就会冤枉地把该并发的屏又切回一刀。
     */
    private fun quotaRemainingNow(): Int {
        val quota = TranslateQuotaMonitor.state.value
        if (!quota.enabled || quota.limit <= 0) return Int.MAX_VALUE
        return quota.remainingAt()
    }

    /**
     * 本窗口还剩多少毫秒到期：窗口已过期或没开限流时是 0。
     *
     * 攥批要等二十秒，得先确认这一窗还剩得下这二十秒；窗口寿命不够时长等只是在等新窗口，
     * 攥批本来想省的席位照样作废。队列的「窗口到点就冲刷」也靠它判断。
     */
    private fun quotaWindowRemain(): Long {
        val quota = TranslateQuotaMonitor.state.value
        if (!quota.enabled || quota.limit <= 0) return 0L
        return quota.windowRemainMillis()
    }

    /** 这段原文上次合批时把整批带歪过：不再跟别的内容挤一个请求。 */
    private fun mergeBlocked(source: String): Boolean = synchronized(mergeQuarantine) {
        mergeQuarantine.contains(sourceFingerprint(source))
    }

    /** 记下把整批带歪过的原文，超出上限就让最早的滚出去，过一阵再给它们一次机会。 */
    private fun blockFromMerge(sources: Collection<String>) {
        synchronized(mergeQuarantine) {
            sources.forEach { source ->
                val fingerprint = sourceFingerprint(source)
                mergeQuarantine.remove(fingerprint)
                mergeQuarantine.add(fingerprint)
            }
            while (mergeQuarantine.size > MERGE_QUARANTINE_LIMIT) {
                val oldest = mergeQuarantine.firstOrNull() ?: break
                mergeQuarantine.remove(oldest)
            }
        }
    }

    /**
     * 合批泵：取出汇合队列里的一批，发出去，队列空了再收工。
     *
     * 单次失败不终止这个泵——失败已经由各自通道的 Status 记账，
     * 同一屏幕随后又提交的条目还要接着发，不能因为一次失败就把后面的堵在队列里。
     */
    private suspend fun pumpMergedBatch(client: TranslateClient, settings: TranslateSettings) {
        try {
            while (true) {
                var waited = 0L
                // 静默期：两路里只要有新内容进来就重新计时，等到不再有内容进来才发；
                // 万一一直有新内容，最多等 MERGE_MAX_WINDOW_MILLIS，首屏不能被无限拖住。
                // 队列里只剩几条几十字的短文本时不算「一屏」，多等一会儿把同屏后续内容带上一起走；
                // 名额紧张时干脆不单发，攥着等同一窗口里后来那批一起走（等到就一起发，等不到二十秒后单发）。
                // 一旦有别的正经内容进队，tinyBatchPending() 立刻变假，静默期回到常规口径，
                // 那批内容两百四十毫秒就发出去，不会被这里拖住。
                // 开始等之前先记下这一窗还剩多少寿命：等的时候窗口到点了就直接冲刷，
                // 不再多等一个静默期。5.13.92 实机日志窗3 的起点比窗2 到点晚了 4.0 秒，
                // 就是队列在窗口翻滚后又等满了静默期才发出去。
                val windowRemainAtEntry = quotaWindowRemain()
                var holdWaited = 0L
                while (true) {
                    val tiny = tinyBatchPending()
                    if (windowRemainAtEntry > 0L && quotaWindowRemain() <= 0L) break
                    val tinyTight = tiny && quotaRemaining() <= MERGE_TINY_TIGHT_REMAINING
                    // 攥批只在「这窗还剩得下这二十秒」时才划算：窗口寿命已经不够，
                    // 等来的只是新窗口，攥批本来想省的席位照样作废，反倒白等。
                    // 5.13.92 实机 #11 攥批 11.2 秒，窗2 最后一个名额就在这段时间里作废了。
                    val holdForSeat = tinyTight && quotaWindowRemain() > MERGE_TINY_HOLD_MILLIS
                    val quietTarget = when {
                        holdForSeat -> MERGE_TINY_HOLD_MILLIS
                        tinyTight -> MERGE_QUIET_MILLIS
                        tiny -> MERGE_TINY_QUIET_MILLIS
                        else -> MERGE_QUIET_MILLIS
                    }
                    val quietLimit = if (quietTarget > MERGE_MAX_WINDOW_MILLIS) {
                        quietTarget
                    } else {
                        MERGE_MAX_WINDOW_MILLIS
                    }
                    if (waited >= quietLimit) break
                    if (bothChannelsWaiting()) break
                    val quiet = synchronized(mergeLock) {
                        SystemClock.elapsedRealtime() - mergeTouchedAt
                    }
                    if (quiet >= quietTarget) break
                    delay(MERGE_TICK_MILLIS)
                    waited += MERGE_TICK_MILLIS
                    if (holdForSeat) holdWaited += MERGE_TICK_MILLIS
                }
                var heldMillis = 0L
                var heldArrivals = 0
                var waitPrevMillis = 0L
                var holdWaitMillis = 0L
                var quietWaitMillis = 0L
                val drainedAt = SystemClock.elapsedRealtime()
                val drained = synchronized(mergeLock) {
                    // 攥批自证：这一批从第一条进队到真正取出等了多久、期间又进队几次。
                    // 日志里只有「等=0ms」时看不出这几十秒花在闸门、花在等前一批还是花在攥批上。
                    val holdFrom = mergeFirstTouchedAt
                    heldMillis = if (holdFrom <= 0L) {
                        0L
                    } else {
                        (drainedAt - holdFrom).coerceAtLeast(0L)
                    }
                    // 队内等待拆三段：等前一批收尾、等窗口（攥批）、等静默期。
                    // 5.13.92 实机 #26 写「攥批 33.5s」，其实是上一批还没飞完，
                    // 日志把等前批说成攥批，读的人只能自己推断。
                    waitPrevMillis = if (holdFrom > 0L && mergeLastSendEndedAt > holdFrom) {
                        (mergeLastSendEndedAt - holdFrom).coerceAtMost(heldMillis).coerceAtLeast(0L)
                    } else {
                        0L
                    }
                    holdWaitMillis = holdWaited
                        .coerceAtMost((heldMillis - waitPrevMillis).coerceAtLeast(0L))
                    quietWaitMillis = (heldMillis - waitPrevMillis - holdWaitMillis).coerceAtLeast(0L)
                    heldArrivals = mergeArrivalsDuringHold
                    mergeFirstTouchedAt = 0L
                    mergeArrivalsDuringHold = 0
                    val batch = MergedDrain(
                        shorts = if (mergeShorts.isEmpty()) emptyList() else mergeShorts.values.toList(),
                        bodies = if (mergeBodies.isEmpty()) emptyList() else mergeBodies.values.toList(),
                        headShorts = mergeHeadShorts,
                        headBodies = mergeHeadBodies,
                        priority = mergePriority,
                        origin = mergeOrigin,
                    )
                    mergeShorts.clear()
                    mergeBodies.clear()
                    mergeHeadShorts = 0
                    mergeHeadBodies = 0
                    mergePriority = false
                    mergeOrigin = MERGE_ORIGIN_PAGE
                    batch
                }
                val shorts = drained.shorts
                val bodies = drained.bodies
                if (shorts.isEmpty() && bodies.isEmpty()) {
                    // 队列见底：这一屏发完了，换代后新到的一屏还能再切首屏块
                    synchronized(mergeLock) {
                        mergeRunning = false
                        mergeGeneration += 1
                    }
                    return
                }
                // 不在这里等这一批飞完：上一批还在生成时，队列里新到的内容只能排在它后面
                // （5.13.92 实机 #26 队内 33.5 秒、#11 的 11.2 秒都是这么来的）。
                // 批级并发到两批，队伍不再被前一批堵住；超过两批才在建批处等一下。
                mergeBatchGate.acquire()
                ioScope.launch {
                    try {
                        sendMergedBatch(
                            client = client,
                            settings = settings,
                            shorts = shorts,
                            bodies = bodies,
                            priority = drained.priority,
                            headShorts = drained.headShorts,
                            headBodies = drained.headBodies,
                            origin = drained.origin,
                            heldMillis = heldMillis,
                            heldArrivals = heldArrivals,
                            waitPrevMillis = waitPrevMillis,
                            holdWaitMillis = holdWaitMillis,
                            quietWaitMillis = quietWaitMillis,
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // 兜底：正常路径的失败在 sendMergedPart 里已经记过账
                    } finally {
                        mergeLastSendEndedAt = SystemClock.elapsedRealtime()
                        mergeBatchGate.release()
                        // 这几条已经发完了：从「排队中」摘掉，界面再滚回来可以重新排队
                        synchronized(queuedShortKeys) { shorts.forEach { queuedShortKeys.remove(it.first) } }
                        synchronized(queuedBodyKeys) { bodies.forEach { queuedBodyKeys.remove(it.first) } }
                    }
                }
                val more = synchronized(mergeLock) {
                    if (mergeShorts.isEmpty() && mergeBodies.isEmpty()) {
                        mergeRunning = false
                        // 队列见底：换代，下一屏到齐后还能再切首屏块
                        mergeGeneration += 1
                        false
                    } else {
                        true
                    }
                }
                if (!more) return
            }
        } catch (error: CancellationException) {
            // 泵被打断也要换代：代次卡住会让下一屏永远拿不到首屏块资格
            synchronized(mergeLock) {
                mergeRunning = false
                mergeGeneration += 1
            }
            throw error
        }
    }

    /** 把汇合到的一批内容再按「条数 + 字数」切块，每块各自对齐、各自回写。 */
    private suspend fun sendMergedBatch(
        client: TranslateClient,
        settings: TranslateSettings,
        shorts: List<Pair<String, String>>,
        bodies: List<Pair<String, String>>,
        priority: Boolean,
        headShorts: Int,
        headBodies: Int,
        origin: String = MERGE_ORIGIN_PAGE,
        /** 这批内容在汇合队列里攥了多久：只用于额度日志自证，不参与任何决策。 */
        heldMillis: Long = 0L,
        /** 攥着这段时间里又进队几次。 */
        heldArrivals: Int = 0,
        /** 队内等待拆分：等前一批收尾的毫秒数。 */
        waitPrevMillis: Long = 0L,
        /** 队内等待拆分：等窗口（攥批）的毫秒数。 */
        holdWaitMillis: Long = 0L,
        /** 队内等待拆分：等静默期的毫秒数。 */
        quietWaitMillis: Long = 0L,
    ) {
        // 按原文查库放在这里，而不是在两路各自的入口：
        // 入口先查库的话，一边查完另一边还没入队，汇合窗口白等，一屏照样发两次请求。
        preloadBySource(shorts.map { it.second } + bodies.map { it.second })
        // 汇合窗口里这一屏可能已经被别的请求翻好了：命中缓存的不占段数，也不白花名额
        val freshShorts = shorts.filter { (key, source) ->
            cachedShortText(key) == null &&
                cachedShortTextBySource(source) == null &&
                cachedBodyTextBySource(source) == null &&
                (needsShortTranslation(source) || needsTranslation(source))
        }
        val freshBodies = bodies.filter { (key, source) ->
            cachedBodyText(key) == null &&
                cachedBodyTextBySource(source) == null &&
                cachedShortTextBySource(source) == null &&
                needsTranslation(source)
        }
        // 这条内容上次已经把整批带歪过一次：让它单独走自己的通道，别再把同屏标题一起拖回原文
        val (blockedShorts, mergyShorts) = freshShorts.partition { mergeBlocked(it.second) }
        val (blockedBodies, mergyBodies) = freshBodies.partition { mergeBlocked(it.second) }
        // 首屏那几条（顶栏标题、作者名、首屏简介）整页内容多的时候先单独发一次：
        // 跟几十条目录挤在同一个请求里，就得等最长的一段落生成完才一起回来，
        // 顶栏标题反而比简介晚一分钟。内容本来就不多时照旧整批发，不为几段内容多花名额。
        val headCount = headShorts.coerceIn(0, mergyShorts.size) +
            headBodies.coerceIn(0, mergyBodies.size)
        val totalSections = mergyShorts.size + mergyBodies.size
        val totalChars = mergyShorts.sumOf { it.second.length } + mergyBodies.sumOf { it.second.length }
        // 首屏块只在「有整段正文陪着」时才有意义：纯短文本一批几秒就回来，再切成两次请求
        // 等于一屏白花一个名额（榜单页、目录页最常见的就是这种纯短文本屏）。
        // 额度见底时连首屏块也不拆：块首那几条标题本来就排在最前面、最先回来，
        // 为它单开一次请求要占掉本窗最后几个名额之一，比标题早几秒到不值。
        // 额度宽裕时照旧拆：整屏一刀要四十多秒才回来，顶着「整屏生成中」的顶栏等四十秒更难受。
        val tightQuota = quotaRemaining() <= TIGHT_MERGE_REMAINING
        val wantSplit = !tightQuota && headCount > 0 &&
            mergyBodies.isNotEmpty() &&
            (totalSections > FAST_HEAD_SECTIONS || totalChars > FAST_HEAD_CHARS)
        // 正文只在很短的时候才跟着首屏块走：长简介要十几秒才能生成完，不能拖住顶栏标题
        val quickBodies = if (!wantSplit) {
            emptyList()
        } else {
            mergyBodies.take(headBodies.coerceIn(0, mergyBodies.size))
                .takeWhile { it.second.length <= FAST_HEAD_BODY_CHARS }
        }
        val quickShorts = if (wantSplit) mergyShorts.take(headShorts.coerceIn(0, mergyShorts.size)) else emptyList()
        // 首屏块自己得够分量才值得单开一次请求：长简介被挡在外面、首屏块只剩一条三五个字的
        // 标签时，单发一次只是白花名额，并回整批跟着下一次请求回来用户也几乎看不出差别。
        val splitHead = wantSplit &&
            (quickBodies.isNotEmpty() || quickShorts.sumOf { it.second.length } >= MIN_FAST_HEAD_CHARS) &&
            claimFastHead()
        val headParts = if (splitHead) quickShorts else emptyList()
        val headPartBodies = if (splitHead) quickBodies else emptyList()
        val restShorts = if (splitHead) mergyShorts.drop(headParts.size) else mergyShorts
        val restBodies = if (splitHead) mergyBodies.drop(headPartBodies.size) else mergyBodies
        // 一刀还是切块，看本窗余席够不够标准口径那几块。
        // 名额够的时候整屏一刀是亏的：一块生成要四十多秒，只花一个席位，剩下的席位在窗口里作废；
        // 切块并发花三四个席位，把这一屏压到十几秒。整屏被拒过才退到七千两块，再被拒退到四千二。
        // 5.13.92 实机三条长请求都是在这里白等的：首页 12950 字一刀 50.6 秒只花 1 席，
        // 同一窗空转 7 席；企划列表 10101 字一刀 33.9 秒，窗4 空转 2 席；
        // 企划详情 5736 字一刀 27.0 秒，窗5 空转 5 席。
        // 三块四块并发能把这三条压到十几秒，多花的六个席位正好落在那十四席空转里。
        // 余席不够（或整屏被拒）才退回一刀——那才是拿时间换额度。
        val standardNeed = standardChunkCount(restShorts, restBodies) + if (splitHead) 1 else 0
        val seatsNow = quotaRemainingNow()
        val seatsScarce = seatsNow < standardNeed
        val bigLevel = when {
            !hugeChunkBanned && seatsScarce -> 2
            hugeChunkBanned && !bigChunkBanned -> 1
            else -> 0
        }
        val tryBig = bigLevel > 0
        // 分块决策写进统计行：余几席、要几块、这次为什么这么切，一眼对上，不用再拿耗时反推。
        val seatsText = if (seatsNow >= Int.MAX_VALUE) "不限" else "${seatsNow}席"
        val splitNote = when {
            standardNeed <= 1 -> ""
            bigLevel >= 2 -> "一刀省席(余${seatsText}<需${standardNeed}块)"
            seatsScarce -> "降档省席(余${seatsText}<需${standardNeed}块·整屏已关)"
            else -> "切块并发(余${seatsText}≥需${standardNeed}块)"
        }
        // 整屏一刀的字数上限还要被上下文窗口压一头：窗口调小就别再按七千、一万八硬发
        val bigChars = (if (bigLevel >= 2) hugeCharsLimit else BIG_FIRST_CHARS)
            .coerceAtMost(contextCharsLimit(settings))
        val bigSections = if (bigLevel >= 2) HUGE_FIRST_SECTIONS else BIG_FIRST_SECTIONS
        val parts = chunkMergedParts(
            restShorts,
            restBodies,
            big = tryBig,
            bigChars = bigChars,
            bigSections = bigSections,
        ) +
            chunkMergedParts(blockedShorts, emptyList()) +
            chunkMergedParts(emptyList(), blockedBodies)
        // 第一刀按大块口径切出来、且装到了内容，首块就算大块：它被拒就说明这个尺寸过不去
        val restSections = restShorts.size + restBodies.size
        val bigChunk = tryBig && restSections > 0 && parts.isNotEmpty()
        // 首屏那一块排在队首、标高优先级去抢名额：它最小，回来最快，顶栏先亮
        val sendables = mutableListOf<MergedSend>()
        if (headParts.isNotEmpty() || headPartBodies.isNotEmpty()) {
            sendables += MergedSend(
                MergedPart(headParts, headPartBodies),
                true,
                "合批·首屏块/$origin",
                0,
                splitNote,
            )
        }
        parts.forEachIndexed { index, part ->
            // 剩下各块里只有第一块算「用户正盯着的那一屏」，后面的不再抢首屏名额
            val level = if (bigChunk && index == 0) bigLevel else 0
            val partChars = part.shorts.sumOf { it.second.length } + part.bodies.sumOf { it.second.length }
            // 大块档位是「允许切到多大」，不代表这块真装了大块：五段八十二字的小微批也走同一档，
            // 打上「整屏」就会被当成一万三千字那一刀（5.13.89 实机 #8 正是这样被误读的）。
            // 段数与字数都在小微批口径内就标「小批」。
            // 块尾不再附字数：装批时的净字数与真正发出去的字数会因跳过已缓存而对不上，
            // 同一个块在日志里出现两个「字」没法对账。字数统一由 sendMergedPart 按实发原文净字数写，
            // 这里只管分档。
            val tag = when {
                level >= 2 && part.size <= MERGE_TINY_SECTIONS && partChars <= MERGE_TINY_CHARS ->
                    "合批·$origin 小批"
                level >= 2 -> "合批·$origin 整屏"
                level == 1 -> "合批·$origin 大块"
                parts.size == 1 -> "合批·$origin"
                else -> "合批·$origin 块${index + 1}/${parts.size}"
            }
            val headFirst = sendables.isNotEmpty()
            sendables += MergedSend(
                part,
                priority && index == 0,
                tag,
                level,
                if (!headFirst && index == 0) splitNote else "",
            )
        }
        // 各块并发发：串行发的时候第二块要等第一块生成完才动，一屏六七千字就拖成三十多秒；
        // 一分钟九个名额本来就够几条同时在飞。实测并发两条时，一屏四块加两次补救要 28.6 秒，
        // 其中两条一直在等别人腾槽位；放到三条，四块加补救能在 18 秒内走完，窗口也没被占满
        val gate = Semaphore(MERGED_SEND_PARALLEL)
        coroutineScope {
            sendables.map { (part, isPriority, tag, level, note) ->
                async {
                    gate.withPermit {
                        // 一块发不出去不能把同屏其它块一起中断：失败已在 sendMergedPart 里记过账
                        try {
                            sendMergedPart(
                                client = client,
                                settings = settings,
                                part = part,
                                priority = isPriority,
                                tag = tag,
                                bigLevel = level,
                                heldMillis = heldMillis,
                                heldArrivals = heldArrivals,
                                waitPrevMillis = waitPrevMillis,
                                holdWaitMillis = holdWaitMillis,
                                quietWaitMillis = quietWaitMillis,
                                note = note,
                            )
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                        }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * 同一屏只切一次首屏块：资格按「合批代次」发放，不按时间。
     *
     * 5.13.73 用的是「同一页面十五秒内只切一次」，实机日志显示两头都不对：
     * 企划列表进页面十五点五秒又为同样九条标题切出第二次首屏块（段=9 字=346 与第一次一字不差），
     * 白花一个名额；而十七秒后真正该切的两千七百字大批反而被挡在切分之外，整批发出去，首屏跟着慢慢回来。
     * 改成一代一发的语义：这一轮装批已经切过一次就不再切，队列排空、换下一轮时重新允许。
     * 同一屏不会重复切，新到的一屏该切照样能切。
     */
    @Synchronized
    private fun claimFastHead(): Boolean {
        val page = TranslatePageTag.current
        if (fastHeadGeneration == mergeGeneration && fastHeadPage == page) return false
        fastHeadGeneration = mergeGeneration
        fastHeadPage = page
        return true
    }

    /**
     * 按「条数 + 字数」双口径切合批内容：短文本与正文各守自己的段数上限，同种内容连在一起。
     *
     * 短文本在前、正文在后：同种内容挤在一起，模型数分隔行时不容易串行。
     * 切块的理由只有两个：一是单块生成太久用户干等，二是段数太多模型容易漏分隔行、整批对不齐。
     * 跟「输出写不下」无关——模型单次输出上限是 65,536 token，一万三千字中文一万八千 token，
     * 远没到顶，所以块上限是按耗时与拒答概率定的，不是拿输出长度算的。
     */
    /**
     * 这一屏按标准口径（四千二 / 四十八段）要切成几块。
     *
     * 整屏一刀值不值当，看的就是本窗余席够不够这几块：够就切块并发，用本来要作废的席位
     * 换掉二三十秒；不够才一刀，那才是拿时间换额度的场合。
     */
    private fun standardChunkCount(
        shorts: List<Pair<String, String>>,
        bodies: List<Pair<String, String>>,
    ): Int = chunkMergedParts(shorts, bodies).size

    private fun chunkMergedParts(
        shorts: List<Pair<String, String>>,
        bodies: List<Pair<String, String>>,
        /** 首轮整屏一块：装得下就不切，装不下才按标准口径切。 */
        big: Boolean = false,
        /** 大块的字数与段数上限：第一档整屏一刀，第二档七千。 */
        bigChars: Int = BIG_FIRST_CHARS,
        bigSections: Int = BIG_FIRST_SECTIONS,
    ): List<MergedPart> {
        if (shorts.isEmpty() && bodies.isEmpty()) return emptyList()
        val parts = mutableListOf<MergedPart>()
        var currentShorts = mutableListOf<Pair<String, String>>()
        var currentBodies = mutableListOf<Pair<String, String>>()
        var chars = 0
        var sections = 0
        fun flush() {
            if (currentShorts.isEmpty() && currentBodies.isEmpty()) return
            parts += MergedPart(currentShorts, currentBodies)
            currentShorts = mutableListOf()
            currentBodies = mutableListOf()
            chars = 0
            sections = 0
        }
        val tagged = shorts.map { it to false } + bodies.map { it to true }
        tagged.forEach { (item, isBody) ->
            // 段数上限按「当前这一块里有没有正文」现算，而不是看整批：
            // 短文本排在批首，一块装满六十四条标题时正文还没进来，那时用四十八段切
            // 就会把一屏一百四十九条标题劈成四块（实机日志企划详情：48+48+48+尾块）。
            // 一旦正文进了块，后面的段回到四十八段，混批被拒也不会连累太多标题。
            val sectionLimit = when {
                big -> bigSections
                currentBodies.isEmpty() -> MAX_MERGED_SHORT_ONLY_SECTIONS
                else -> MAX_MERGED_SECTIONS
            }
            val charLimit = if (big) bigChars else MERGED_BATCH_CHARS
            val full = sections >= sectionLimit ||
                chars + item.second.length > charLimit ||
                (!big && (if (isBody) currentBodies.size >= MAX_BODY_BATCH else currentShorts.size >= MAX_SHORT_BATCH))
            if (full) flush()
            if (isBody) currentBodies += item else currentShorts += item
            chars += item.second.length
            sections++
        }
        flush()
        return parts
    }

    /**
     * 这条内容现在是不是已经有译文了：键缓存与原文索引都查，两个通道互认。
     *
     * 装批时已经过滤过一遍，这里查的是「装批之后、真正发出之前」这段时间里被同屏别的块
     * 翻好的内容：在闸门里等名额、等并发槽的那十几秒，正好够另一块把同一批标题翻完写回。
     */
    private fun translatedAlready(key: String, source: String, isBody: Boolean): Boolean {
        if (isBody) {
            if (cachedBodyText(key) != null) return true
        } else {
            if (cachedShortText(key) != null) return true
        }
        return cachedShortTextBySource(source) != null || cachedBodyTextBySource(source) != null
    }

    /**
     * 大块没过：按标准口径（四千二 / 四十八段）重切，各块并发再发一遍。
     *
     * 只在这一轮的整屏块被拒或对不齐时走一次；[bigChunkBanned] 已经置位，
     * 所以重切出来的块不会再被当成大块，失败后走各自原有的补救路径。
     */
    private suspend fun retryBigChunk(
        client: TranslateClient,
        settings: TranslateSettings,
        part: MergedPart,
        priority: Boolean,
    ) {
        val chunks = chunkMergedParts(part.shorts, part.bodies)
        if (chunks.isEmpty()) return
        val gate = Semaphore(MERGED_SEND_PARALLEL)
        coroutineScope {
            chunks.mapIndexed { index, chunk ->
                async {
                    gate.withPermit {
                        try {
                            sendMergedPart(
                                client = client,
                                settings = settings,
                                part = chunk,
                                priority = priority && index == 0,
                                tag = "降级·标准块${index + 1}/${chunks.size}",
                            )
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                        }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * 合批的实际收发：拼批、发一次请求、按分隔行切段、校验对齐、按通道各自回写。
     *
     * 合批只省请求，不改变任何一类内容落在哪一层缓存、进哪个 kind 的库表：
     * 短文本写短文本缓存与短文本原文索引，正文写正文缓存与正文原文索引。
     */
    /**
     * 一条在飞记录：登记时刻 + 谁在飞它。
     *
     * 只记时刻时，日志里只能写「跳过10条在飞」，读的人还得自己翻上一行找是谁把这十条带走的；
     * 补上持有者后一句话就能对上：跳过的内容正被「批#12 合批·页面 短23/正3」带着飞。
     */
    private class InflightMark(val at: Long, val holder: String)

    /** 正在飞的原文指纹 → 在飞记录。只给合批用：合批是同一段内容被重复提交的高发路径。 */
    private val inflightSources = HashMap<String, InflightMark>()

    /** 合批请求的流水号：在飞标签靠它指认「是谁在飞」。 */
    private var inflightBatchSerial = 0

    /** 这段原文是不是已经在别的合批请求里飞着。 */
    private fun sourceInFlight(source: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        return synchronized(inflightSources) {
            val mark = inflightSources[source]
            when {
                mark == null -> false
                now - mark.at > INFLIGHT_TTL_MILLIS -> {
                    inflightSources.remove(source)
                    false
                }
                else -> true
            }
        }
    }

    /** 这段原文正被谁带着飞：没在飞返回 null，日志指名道姓用。 */
    private fun inflightHolder(source: String): String? {
        val now = SystemClock.elapsedRealtime()
        return synchronized(inflightSources) {
            val mark = inflightSources[source]
            when {
                mark == null -> null
                now - mark.at > INFLIGHT_TTL_MILLIS -> {
                    inflightSources.remove(source)
                    null
                }
                else -> mark.holder
            }
        }
    }

    /** 请求回来了：把这几段原文从在飞表里去掉。 */
    private fun clearSourcesInFlight(sources: List<String>) {
        synchronized(inflightSources) {
            sources.forEach { inflightSources.remove(it) }
        }
    }

    /** 请求已经发出：把这批原文登记成在飞，[INFLIGHT_TTL_MILLIS] 后自动失效。 */
    private fun markSourcesInFlight(sources: List<String>, holder: String) {
        val now = SystemClock.elapsedRealtime()
        synchronized(inflightSources) {
            inflightSources.entries.removeAll { now - it.value.at > INFLIGHT_TTL_MILLIS }
            sources.forEach { inflightSources[it] = InflightMark(now, holder) }
        }
    }

    /** 领一个合批流水号：在锁里自增，两条并发合批不会领到同一个号，日志里能一眼对上是哪一批。 */
    private fun nextInflightSerial(): Int = synchronized(inflightSources) {
        inflightBatchSerial += 1
        inflightBatchSerial
    }

    private suspend fun sendMergedPart(
        client: TranslateClient,
        settings: TranslateSettings,
        part: MergedPart,
        priority: Boolean,
        /** 写进额度日志的来源标注：谁发起的、第几块。 */
        tag: String = "合批",
        /** 大块档位：0 标准口径、1 七千字、2 整屏一刀。失败时不能细拆补救，要退回标准口径重切。 */
        bigLevel: Int = 0,
        /** 这批内容在汇合队列里攥了多久：只用于写进统计行的自证备注。 */
        heldMillis: Long = 0L,
        /** 攥着这段时间里又进队几次。 */
        heldArrivals: Int = 0,
        /** 队内等待拆分：等前一批收尾的毫秒数。 */
        waitPrevMillis: Long = 0L,
        /** 队内等待拆分：等窗口（攥批）的毫秒数。 */
        holdWaitMillis: Long = 0L,
        /** 队内等待拆分：等静默期的毫秒数。 */
        quietWaitMillis: Long = 0L,
        /** 分块决策的一句话自证：余几席、要几块、为什么这么切，只挂在第一块上。 */
        note: String = "",
    ) {
        if (part.size == 0) return
        // 装批到真正发出之间可能隔着十几秒：在闸门里等名额、等前面的块腾出并发槽，都在这一段里。
        // 这期间同屏别的块可能已经把这批内容翻好写进缓存了。实机日志里企划列表两条
        // 「短9/正0 段=9 字=346」相隔十五秒各花一个名额，发的是同一屏同一批标题：
        // 装批时两处都还没有缓存，真正发出去时都已经有了。发出前再核一遍，命中就不再花名额。
        // 已经在飞的原文不再重复提交：实机日志里企划列表三点一秒内连发三条
        // （#14 整屏、#15 首屏块、#16 整屏），发出前只查了缓存、没查在飞，
        // 第一条还没回来时同一批标题又发了一遍。在飞按原文指纹挡，命中就按完成收尾交给界面重排。
        val busyShorts = part.shorts.filter { (_, source) -> sourceInFlight(source) }
        val busyBodies = part.bodies.filter { (_, source) -> sourceInFlight(source) }
        val skippedBusy = busyShorts.size + busyBodies.size
        val pending = if (skippedBusy == 0) {
            part
        } else {
            shortStatus.end(busyShorts.map { it.first })
            bodyStatus.end(busyBodies.map { it.first })
            MergedPart(
                shorts = part.shorts.filterNot { it in busyShorts },
                bodies = part.bodies.filterNot { it in busyBodies },
            )
        }
        if (pending.size == 0) return
        val doneShorts = pending.shorts.filter { (key, source) -> translatedAlready(key, source, isBody = false) }
        val doneBodies = pending.bodies.filter { (key, source) -> translatedAlready(key, source, isBody = true) }
        if (doneShorts.isNotEmpty() || doneBodies.isNotEmpty()) {
            // 已经翻好的按完成收尾：界面照缓存渲染，状态不能卡在排队中
            shortStatus.end(doneShorts.map { it.first })
            bodyStatus.end(doneBodies.map { it.first })
        }
        val live = MergedPart(
            shorts = pending.shorts.filterNot { it in doneShorts },
            bodies = pending.bodies.filterNot { it in doneBodies },
        )
        if (live.size == 0) return
        // 装批到真正发出之间被同屏别的块翻好、这里跳过没送的条数。
        // 以前只体现在「短X/正Y」比入队时小，谁也说不清是没提交还是跳过了。
        val skippedCached = pending.size - live.size
        // 同一段原文可能既当短文本、又当正文提交过：只翻一次，译文回写给两个通道各自的键
        val targets = LinkedHashMap<String, MutableList<Pair<String, Boolean>>>()
        live.shorts.forEach { (key, source) ->
            targets.getOrPut(source) { mutableListOf() } += key to false
        }
        live.bodies.forEach { (key, source) ->
            targets.getOrPut(source) { mutableListOf() } += key to true
        }
        val sources = targets.keys.toList()
        if (sources.isEmpty()) return
        // 日志标签一处定义、三处复用：标签加了后缀而备注还用旧串，备注就永远挂不到那一行上。
        // 字数写实发原文净字数，行内「字=」也是同一个数（见 client.translate 的 sourceChars）：
        // 5.13.90 日志里 #16 标签写 2501 字、行内写 2603 字，差的就是编号行与分隔行，
        // 看日志的人只能猜哪个是原文。
        val liveChars = sources.sumOf { it.length }
        // 在飞身份先算出来，登记时一并记下：5.13.91 日志里 #44 只写「跳过10条在飞」，
        // 那十条正被 #43 带着飞，日志却没说，读的人只能自己拿时间戳去猜。
        val batchSerial = nextInflightSerial()
        val batchNo = "批#" + batchSerial
        // 从这一刻起这段原文算在飞：后面再装到同一段内容的合批会把它跳过
        markSourcesInFlight(
            sources,
            "$batchNo ${tag.trim()} 短${live.shorts.size}/正${live.bodies.size}",
        )
        // 跳过的那几条此刻在谁手里：写出持有者标签，跳过与持有两行能直接对上
        val busyHolders = (busyShorts.map { it.second } + busyBodies.map { it.second })
            .mapNotNull { source -> inflightHolder(source) }
            .distinct()
        // 同一段原文可能既当短文本又当正文提交，装批时按原文去重，实发段数比条目数少。
        // 以前只写「短42/正5 段=32」，读的人得自己算 42+5-32=15 才敢确认是去重不是丢条目。
        val sameSourceMerged = (live.size - sources.size).coerceAtLeast(0)
        val batchLabel = buildString {
            append(tag).append(' ').append(liveChars).append("字 ").append(batchNo)
            append(" 短").append(live.shorts.size).append("/正").append(live.bodies.size)
            if (sameSourceMerged > 0) {
                append(" 并").append(sameSourceMerged).append("条同源")
            }
            if (skippedCached > 0) {
                append(" 跳过").append(skippedCached).append("条已缓存")
            }
            if (skippedBusy > 0) {
                append(" 跳过").append(skippedBusy).append("条在飞")
                if (busyHolders.isNotEmpty()) {
                    append("（在飞=").append(busyHolders.take(3).joinToString("、"))
                    if (busyHolders.size > 3) append(" 等").append(busyHolders.size).append("批")
                    append("）")
                }
            }
        }
        val shortKeys = live.shorts.map { it.first }
        val bodyKeys = live.bodies.map { it.first }
        shortStatus.begin(shortKeys)
        bodyStatus.begin(bodyKeys)
        // 多块合批时给每块原文前面加一行编号，让模型把编号跟着译文吐回来：
        // 只靠分隔行的顺序对齐，模型多吐或少吐一行分隔、或者把两块先后写颠倒，整批就得作废重来，
        // 九席一窗的额度里这一次作废等于整屏退回原文再等满六十一秒。
        // 带编号后顺序错了也能按编号放回原位，漏掉一块只算漏一段，不会连累同批其它内容。
        // 单块合批不加编号：没有对齐可言，加了只是白占 token。
        val combined = if (sources.size <= 1) {
            sources.joinToString(separator = "\n$SECTION_SEPARATOR\n")
        } else {
            sources.mapIndexed { index, source -> "[[${index + 1}]]\n$source" }
                .joinToString(separator = "\n$SECTION_SEPARATOR\n")
        }
        // 合批只有一份 instruction：短文本与正文两类内容混在一起时，把共同要求一次讲全
        val instruction = buildString {
            append("输入用单独一行 $SECTION_SEPARATOR 分成 ${sources.size} 块彼此独立的内容")
            val hasShort = live.shorts.isNotEmpty()
            val hasBody = live.bodies.isNotEmpty()
            when {
                hasShort && hasBody ->
                    append("，其中既有标题、宣传语这类只有一句话的短文本，也有作品简介、活动企划的说明、参加方法或注意事项这类成段正文。")
                hasShort ->
                    append("，每块都是标题、宣传语这类只有一句话的短文本。")
                else ->
                    append("，每块都是作品简介、活动企划的说明、参加方法或注意事项这类成段正文。")
            }
            append("请按同样的顺序、同样的分隔行输出 ${sources.size} 块译文：短文本一句话写完，")
            append("正文保留段内换行与项目符号，只保留 ${sources.size - 1} 个分隔行，")
            if (sources.size > 1) {
                append("每块译文的第一行先照抄原文那一行的编号（形如 [[1]]），编号单独占一行，")
            }
            append("不要合并、拆分或改写分隔行")
            if (sources.size > 1) append("与编号")
            append("，也不要添加其它序号、引号与解释。")
        }
        // 记下服务端为什么停：length 说明输出撞上限被截，漏的必然是尾部一整截
        var finishReason = ""
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = batchLabel,
            sections = sources.size,
            sourceChars = liveChars,
            onReply = { reason, _ -> finishReason = reason },
        )
        // 请求已经回来（成功、失败、被截都算）：这段原文不再算在飞，
        // 失败时下一次重排能立刻重来，不用等登记过期
        clearSourcesInFlight(sources)
        val truncated = finishReason.equals("length", ignoreCase = true)
        // 要了 8,192 还是被截，说明服务端不按这个上限给：把整屏降到它能装下的量，别让尾部每次都白丢
        var lowered = false
        if (truncated && bigLevel >= 2 && hugeCharsLimit > HUGE_FIRST_CHARS_TRUNCATED) {
            hugeCharsLimit = HUGE_FIRST_CHARS_TRUNCATED
            lowered = true
        }
        val raw = translated.getOrNull()
        // 先按编号回填，编号认不出来再退回按分隔行顺序对齐
        val parsed = raw?.let { mapSections(it, sources.size) }
        val parts = parsed?.first
        val filledById = parsed?.second == true
        if (parts == null || parts.size != sources.size) {
            shortStatus.end(shortKeys)
            bodyStatus.end(bodyKeys)
            // 只有「模型拒答」与「拿到输出却对不齐」才说明是块太大；网络报错只是这一次不走运，
            // 据此把整屏拆小只是白花名额，保持原样等下一窗重来就好。
            val tooBig = parts != null || isContentRefusal(translated.exceptionOrNull())
            if (bigLevel > 0 && tooBig) {
                // 大块被拒或对不齐：这一档先关掉，立刻退回标准口径重切重发。
                // 不走下面的细拆补救——几千字按三百字与十六条细拆，会拆出十几次请求，
                // 比原来固定切四块还费。关的是哪一档，另一档还留着：
                // 整屏那块挤不下，不等于七千也过不去。
                if (bigLevel >= 2) hugeChunkBanned = true else bigChunkBanned = true
                retryBigChunk(client, settings, live, priority)
                return
            }
            // 拿到了输出却对不齐，说明这批内容确实挤不进一个请求：记下来，下次它们各走各的。
            // 网络或接口报错只是这一次不走运，不据此把内容永久踢出合批。
            if (parts != null && live.shorts.isNotEmpty() && live.bodies.isNotEmpty()) {
                blockFromMerge(live.shorts.map { it.second } + live.bodies.map { it.second })
            }
            retryMergedPart(
                client = client,
                settings = settings,
                part = live,
                priority = priority,
                error = translated.exceptionOrNull(),
                misaligned = parts != null,
            )
            return
        }
        val shortDone = mutableListOf<String>()
        val bodyDone = mutableListOf<String>()
        // 段数对上了但内容没翻：空段与原文回显都不能记成功，否则界面永远读不到译文，
        // 这批内容还会因为「已翻好」再也不会重来一遍，名额就这么白花了
        val missed = mutableListOf<String>()
        // 缺的是第几段（编号）：日志里带上它，才看得出漏的是尾部一整截还是中间零星跳号
        val missedIds = mutableListOf<Int>()
        var emptyCount = 0
        var echoCount = 0
        // 原文本身就不需要翻译的段（英文卷名、数字、符号串、本来就是简体）：
        // 模型原样吐回来不算「未生效」，直接按原文写进缓存、算这一条已完成，
        // 不计入未生效数、也不再为它白花一个补漏名额。以前这类会混进未生效里，
        // 用户看到「10/59」根本分不清是模型真漏了十段，还是其中几段本来就没什么可翻。
        var exemptCount = 0
        // 纯章序号免翻的条数：单独记一笔，日志里和「免翻」「同形免翻」分开写，一看就知道是哪一类
        var chapterLabelCount = 0
        val exemptRows = mutableListOf<Triple<String, String, Boolean>>()
        // 原文一字不差被吐回来的段，先记下标别急着算漏，等整批过完再判
        val echoPending = mutableListOf<Int>()
        var sameFormCount = 0
        sources.forEachIndexed { index, source ->
            val trimmedText = parts[index].trim()
            if (looksUntranslated(source, trimmedText)) {
                if (!needsTranslation(source) && !needsShortTranslation(source)) {
                    exemptCount++
                    targets[source].orEmpty().forEach { (key, isBody) ->
                        if (isBody) {
                            bodyTextCache.put(key, source)
                            bodyDone += key
                        } else {
                            shortTextCache.put(key, source)
                            shortDone += key
                        }
                        exemptRows += Triple(source, key, isBody)
                    }
                    shortSourceCache.put(source, source)
                    bodySourceCache.put(source, source)
                    return@forEachIndexed
                }
                if (trimmedText.isEmpty()) {
                    emptyCount++
                    missed += source
                    missedIds += index + 1
                    return@forEachIndexed
                }
                // 纯章序号（第一章、第 3 话、序章、番外）不用翻：中日写法一样，原样吐回就是对的。
                // 以前这些走「原文回显」那条路，作品详情一次就白记四到八条未生效，还挂着下次再补。
                if (isPureChapterLabel(source)) {
                    chapterLabelCount++
                    targets[source].orEmpty().forEach { (key, isBody) ->
                        if (isBody) {
                            bodyTextCache.put(key, source)
                            bodyDone += key
                        } else {
                            shortTextCache.put(key, source)
                            shortDone += key
                        }
                        exemptRows += Triple(source, key, isBody)
                    }
                    shortSourceCache.put(source, source)
                    bodySourceCache.put(source, source)
                    return@forEachIndexed
                }
                echoPending += index
                return@forEachIndexed
            }
            val text = trimmedText
            val shortRows = mutableListOf<Pair<String, String>>()
            val bodyRows = mutableListOf<Pair<String, String>>()
            targets[source].orEmpty().forEach { (key, isBody) ->
                if (isBody) {
                    bodyTextCache.put(key, text)
                    bodyRows += key to text
                    bodyDone += key
                } else {
                    shortTextCache.put(key, text)
                    shortRows += key to text
                    shortDone += key
                }
            }
            // 原文索引跟着提交的通道走：别的页面用别的键读同一段原文时，直接拿到这一份译文
            if (shortRows.isNotEmpty()) shortSourceCache.put(source, text)
            if (bodyRows.isNotEmpty()) bodySourceCache.put(source, text)
            // 键不同但原文相同：一次事务写完整批，几十条译文不逐条打库
            persistShort(shortRows, source)
            persistLong(bodyRows, source)
        }
        // 原文回显要分两种。零星一两条、原文里既没有假名谚文也没有繁体特征字，
        // 说明模型认定这条中日写法一致、本来就不用改：5.13.84 首页 59 段里唯一那条
        // #19「向原　行人」就是日本作者名，翻出来还是这四个字。
        // 这种按同形免翻收尾、把原文写进缓存算完成，不再挂在「译文未生效」里空占一个待补位置。
        // 反过来回显成片出现，就是模型压根没干活，一条都不能放过，全部照旧算漏。
        // 单条够短、且没有假名谚文繁体特征字，就按同形免翻收尾；但整批回显成片（超过 12 条且超过六成）
        // 说明模型压根没干活，一条都不免——近路只在零星的场合给。
        val echoCap = if (sources.size <= SAME_FORM_MAX_ITEMS) {
            sources.size
        } else {
            maxOf(SAME_FORM_MAX_ITEMS, sources.size * 3 / 5)
        }
        val sameFormIndexes = if (echoPending.size <= echoCap) {
            echoPending.filter { index ->
                val source = sources[index].trim()
                source.length <= SAME_FORM_MAX_CHARS && isSameFormText(source)
            }.toSet()
        } else {
            emptySet<Int>()
        }
        echoPending.forEach { index ->
            val source = sources[index]
            if (index !in sameFormIndexes) {
                echoCount++
                missed += source
                missedIds += index + 1
                return@forEach
            }
            sameFormCount++
            targets[source].orEmpty().forEach { (key, isBody) ->
                if (isBody) {
                    bodyTextCache.put(key, source)
                    bodyDone += key
                } else {
                    shortTextCache.put(key, source)
                    shortDone += key
                }
                exemptRows += Triple(source, key, isBody)
            }
            shortSourceCache.put(source, source)
            bodySourceCache.put(source, source)
        }
        // 免翻的那几条也要落库：只在内存里写，重启后界面又变回原文，用户会以为白翻了
        exemptRows.groupBy { it.first }.forEach { (source, rows) ->
            val shorts = rows.filterNot { it.third }.map { it.second to source }
            val bodies = rows.filter { it.third }.map { it.second to source }
            if (shorts.isNotEmpty()) persistShort(shorts, source)
            if (bodies.isNotEmpty()) persistLong(bodies, source)
        }
        if (shortDone.isNotEmpty() || bodyDone.isNotEmpty()) bumpRevision()
        shortStatus.end(shortKeys)
        bodyStatus.end(bodyKeys)
        // 统计行无条件写：以前只在「有未生效」或「有同形免翻」时才输出，5.13.87 作品详情
        // 那条 20 段全到位、只有章序号免翻 4 条，两个条件都不满足，整行被吞掉，
        // 日志里既看不出它有没有免翻，也看不出 20 段是不是真的都到位了。
        // 现在每次成功落账都带一行「译文未生效 X/N（空a 原文回显b）·编号回填·章序号免翻N」，
        // 零值也照写，让这条请求自己证自己。
        run {
            // 零星几个字的漏不值得单开一次请求：一窗只有九个名额，为三个字花掉一个是百分之十一，
            // 补回来用户也几乎看不出差别（5.13.78 实机日志：三字、五字的短文本各补漏一次，
            // 三条补漏占掉三个名额）。这类内容不写缓存、也不补，界面下次进来照常重排。
            val missedScope = missed.toHashSet()
            val missedChars = (live.shorts.filter { it.second in missedScope } +
                live.bodies.filter { it.second in missedScope }).sumOf { it.second.length }
            // 本窗剩余席位够多时，一两条零星漏段也补：这几席本来就要作废，攥着不用才是净亏
            val looseRefill = quotaRemaining() >= REFILL_LOOSE_REMAINING
            // 单条门槛跟着本窗余席走：席多时四个字的漏段也补得回来，席少时仍守十二字
            val refillMinChars = if (looseRefill) MIN_REFILL_CHARS_LOOSE else MIN_REFILL_CHARS
            val worthRefill = missed.isNotEmpty() &&
                (missed.size >= 3 || missedChars >= REFILL_MIN_CHARS || looseRefill)
            // 紧跟在这条请求后面标注一句：下一份日志就能分清是模型漏段、把原文吐了回来，
            // 还是缓存写对了而界面没读出来（标注全是「未生效」而界面照样有译文，问题就在显示侧）
            TranslateUsageLog.annotate(
                label = batchLabel,
                sections = sources.size,
                extra = buildString {
                    append("译文未生效 ").append(missed.size).append('/').append(sources.size)
                    append("（空").append(emptyCount).append(" 原文回显").append(echoCount).append('）')
                    if (filledById) append("·编号回填")
                    if (truncated) {
                        append("·输出截断")
                        if (lowered) append("·下次整屏降").append(HUGE_FIRST_CHARS_TRUNCATED)
                    }
                    if (note.isNotBlank()) append("·").append(note)
                    if (heldMillis >= MERGE_TINY_QUIET_MILLIS) {
                        // 队内等待拆开写：等前批、等窗口、等静默各多少毫秒。
                        // 只写一个「攥批 33.5s」时，等上一批飞完和真在攥批分不清；
                        // 等到了几条也一并写出，看一眼就知道下一批该不该继续攥。
                        append("·队内").append(heldMillis / 1000).append('.')
                            .append((heldMillis % 1000) / 100).append("s（等前批")
                            .append(waitPrevMillis / 1000).append('.')
                            .append((waitPrevMillis % 1000) / 100).append("s·攥批")
                            .append(holdWaitMillis / 1000).append('.')
                            .append((holdWaitMillis % 1000) / 100).append("s·静默")
                            .append(quietWaitMillis).append("ms）·期间进队")
                            .append(heldArrivals).append("次")
                    }
                    if (exemptCount > 0) append("·免翻").append(exemptCount)
                    if (chapterLabelCount > 0) append("·章序号免翻").append(chapterLabelCount)
                    if (sameFormCount > 0) append("·同形免翻").append(sameFormCount)
                    if (missed.isNotEmpty()) {
                        // 「·补漏」三个字以前是空头支票：12 字以下的零星漏段被过滤掉、一条请求都没发，
                        // 日志却照样写「·补漏」，用户对着「失败 0 其中补漏 0 条」问到底补了什么。
                        // 现在只写候选条数，实发几条由补漏那一步回来再补一句「补漏实况」。
                        if (worthRefill) {
                            append("·补漏候选").append(missed.size).append("条")
                            // 一两条也补的来历写出来：本窗余几席，一看就知道是不是拿作废席位换的
                            if (missed.size < 3 && missedChars < REFILL_MIN_CHARS) {
                                // 这里写的门槛就是这一轮真正在用的那一个：余席多时已降到三字
                                append("（本窗余").append(quotaRemaining())
                                    .append("席·单条门槛").append(refillMinChars).append("字）")
                            }
                        } else {
                            append("·零星未补（不足3段且低于")
                                .append(refillMinChars).append("字、本窗余")
                                .append(quotaRemaining()).append("席不足")
                                .append(REFILL_LOOSE_REMAINING).append("）")
                        }
                    }
                    if (missed.isNotEmpty()) {
                        // 缺号：漏的是哪几段，一眼看出是尾部一截还是中间跳号
                        if (missedIds.isNotEmpty()) {
                            append("·缺#").append(missedIds.sorted().take(12).joinToString(","))
                            if (missedIds.size > 12) append("…共").append(missedIds.size)
                            val tail = missedIds.count { it * 10 >= sources.size * 7 }
                            append("·尾段").append(tail).append('/').append(missedIds.size)
                        }
                        // 原文性质：全是假名的日文正文和纯英文标题，漏的原因完全不是一回事
                        append("·原文").append(describeMissedKinds(missed))
                        val sample = missed.take(2)
                            .map { it.replace('\n', ' ').take(12) }
                            .filter { it.isNotBlank() }
                        if (sample.isNotEmpty()) {
                            append("·样本「").append(sample.joinToString("、")).append('」')
                        }
                    }
                },
            )
            if (worthRefill) {
                // 补漏会再发一到三批请求，各花一个名额。补完把「候选/实发/跳过」写回主行那一句，
                // 这样一份日志从头读到尾能自己对上账：候选几条、真发了几批、哪几条压根没发。
                val refillNote = refillMissedContent(
                    client = client,
                    settings = settings,
                    part = live,
                    missed = missed,
                    priority = priority,
                    truncated = truncated,
                    minChars = refillMinChars,
                )
                if (refillNote.isNotBlank()) {
                    TranslateUsageLog.annotate(
                        label = batchLabel,
                        sections = sources.size,
                        extra = "补漏实况 $refillNote",
                    )
                }
            }
        }
    }

    /**
     * 整批「成功」却有大半没翻出来时的就地补救。
     *
     * 四十二段塞进一次请求，模型很容易只回一份原文或者干脆交白卷；
     * 把这批内容拆成小批（短文本十六条以内、正文两千二百字以内）再发，过的机会大得多，
     * 同一个窗口里就能把译文补上，用户不用干等下一个窗口。
     * 补漏最多占三次名额：短文本两批、正文一批，剩下的没写进缓存，下一窗界面自然重发。
     */
    private suspend fun refillMissedContent(
        client: TranslateClient,
        settings: TranslateSettings,
        part: MergedPart,
        missed: List<String>,
        priority: Boolean,
        /** 这次漏段是不是因为输出被截断（finish_reason=length）：是就只补尾部，放宽到两块正文。 */
        truncated: Boolean = false,
        /** 单条漏段进补漏批的字数门槛：本窗余席多时降到三字，席少时仍十二字。 */
        minChars: Int = MIN_REFILL_CHARS,
        /**
         * 返回这一轮补漏的实况（候选几条、实发几条、跳过几条、发了几批），交给调用方写回主日志行。
         *
         * 以前这段实况只在「一条都没发出去」时用假标签 annotate 一次，标签跟真实请求行对不上，
         * 备注被静默丢弃；主行那句「·补漏」于是成了谁也验证不了的空话。
         */
    ): String {
        val missedSet = missed.toHashSet()
        val missedShorts = part.shorts.filter { it.second in missedSet }
        val missedBodies = part.bodies.filter { it.second in missedSet }
        if (missedShorts.isEmpty() && missedBodies.isEmpty()) return ""
        // 这批原文记进隔离集合：以后不再被塞进这种几十段的大混批里第二次
        blockFromMerge(missed)
        // 这里不能再用 translateShortTexts / translateLongTexts 去补：那两个入口发请求前会按
        // needsShortTranslation / needsTranslation 过滤一遍，模型漏掉的英文标题、数字、符号段
        // 在补漏这一步被静默扔掉——不发请求、不写缓存、日志里也不留一行。
        // 5.13.82 日志里「未生效 10 段只补了 1 段 5 字」就是这么来的，账对不上还查不出原因。
        // 补漏改成直接按 missed 原文发小批，不经过任何语言需求过滤，补了几条、剩几条都写进日志。
        // 先把要发什么算清楚，再发：这样「候选几条、实发几条、跳过几条」能跟着每一批日志一起落下来。
        // 5.13.83 日志里漏 11 段只发出去 1 条 5 字的短文本，事后谁也说不出那 10 条去哪了。
        // 被门槛挡下的漏段逐条记下来：日志要能说清「跳过几条、其中几条是低于门槛」，
        // 不能只留一句「过滤后没有可补内容」让人自己猜（5.13.91 实机 #45 就是这样被误读的）。
        val tooShort = mutableListOf<String>()
        val shortPlans = missedShorts.chunked(REFUSED_SHORT_SECTIONS)
            .take(if (truncated) 3 else 2)
            .map { chunk ->
                // 零星几字的漏段不搭进补漏：日志里那条「段=1 字=5」花掉一个窗口名额，
                // 回来仍是「补回 0/1·仍空1」——这种内容补不回来，也不值得补。
                chunk.filter {
                    val longEnough = it.second.trim().length >= minChars
                    if (!longEnough) tooShort += it.second.trim()
                    longEnough
                }.filter { cachedShortText(it.first) == null }
            }
        // 截断时漏的是一整截尾部，正文可能不止一块，放宽到两块；平时仍然是原来的一块。
        val bodyPlans = chunkBodiesByChars(missedBodies, REFUSED_BODY_CHARS)
            .take(if (truncated) 2 else 1)
            .map { chunk -> chunk.filter { cachedBodyText(it.first) == null } }
        val sentShorts = shortPlans.fold(0) { acc, plan -> acc + plan.size }
        val sentBodies = bodyPlans.fold(0) { acc, plan -> acc + plan.size }
        val skipped = missedShorts.size + missedBodies.size - sentShorts - sentBodies
        val note = buildString {
            append("候选 短").append(missedShorts.size).append("/正").append(missedBodies.size)
            append(" 实发 短").append(sentShorts).append("/正").append(sentBodies)
            if (skipped > 0) append(" 跳过").append(skipped)
            // 跳过的原因分两种：字数不够、已经翻好。只写字数那一种，剩下几条去哪了仍旧说不清
            if (tooShort.isNotEmpty()) {
                append(" 其中低于").append(minChars).append("字").append(tooShort.size).append("条")
            }
            if (truncated) append("·截断补尾")
        }
        var requests = 0
        shortPlans.forEach { fresh ->
            if (fresh.isEmpty()) return@forEach
            requests++
            sendRefillBatch(client, settings, fresh, emptyList(), priority, "补漏·短文本批", note)
        }
        bodyPlans.forEach { fresh ->
            if (fresh.isEmpty()) return@forEach
            requests++
            sendRefillBatch(client, settings, emptyList(), fresh, priority, "补漏·正文批", note)
        }
        // 一条都没发出去也要如实说清：候选几条、为什么一条都没发。以前这里用「补漏 短X/正Y」做标签
        // 去 annotate，可真实请求行的标签是「合批·页面 短X/正Y」，永远匹配不上，备注被静默丢掉，
        // 日志里只剩主行那句「·补漏」，补没补、补了几条全都查不出来。现在统一返回给调用方写回主行。
        return when {
            requests > 0 -> "$note·已发${requests}批"
            tooShort.isNotEmpty() -> "$note·未发请求（低于${minChars}字挡下${tooShort.size}条）"
            else -> "$note·未发请求（过滤后没有可补内容）"
        }
    }

    /**
     * 补漏专用的一次请求：绕开语言需求过滤，直接送 missed 原文。
     *
     * 与合批走同一套编号协议，回填口径也一致；差别只有两点：不按 needsTranslation 过滤，
     * 以及把「补回来几条、还剩几条空」直接写进这次请求的日志行，让日志自己说清账。
     */
    private suspend fun sendRefillBatch(
        client: TranslateClient,
        settings: TranslateSettings,
        shorts: List<Pair<String, String>>,
        bodies: List<Pair<String, String>>,
        priority: Boolean,
        tag: String,
        /** 这一轮补漏的总账（候选/实发/跳过）：挂到每一批的结论后面，日志自己就能对上账。 */
        note: String = "",
    ): Int {
        val targets = LinkedHashMap<String, MutableList<Pair<String, Boolean>>>()
        shorts.forEach { (key, source) -> targets.getOrPut(source) { mutableListOf() } += key to false }
        bodies.forEach { (key, source) -> targets.getOrPut(source) { mutableListOf() } += key to true }
        val sources = targets.keys.toList()
        if (sources.isEmpty()) return 0
        val combined = if (sources.size <= 1) {
            sources.first()
        } else {
            sources.mapIndexed { index, source -> "[[${index + 1}]]\n$source" }
                .joinToString(separator = "\n$SECTION_SEPARATOR\n")
        }
        val instruction = if (sources.size <= 1) {
            "这次只有一块内容，直接输出译文，不要加编号、不要加分隔行、不要解释。"
        } else {
            "输入用单独一行 $SECTION_SEPARATOR 分成 ${sources.size} 块彼此独立的内容，" +
                "请按同样的顺序、同样的分隔行输出 ${sources.size} 块译文；" +
                "每块译文的第一行先照抄原文那一行的编号（形如 [[1]]），编号单独占一行，" +
                "不要合并、拆分或改写分隔行与编号，也不要添加其它序号、引号与解释。"
        }
        // tag 已经带着「补漏·短文本批」「补漏·正文批」这样的前缀，与主请求那行「合批·页面」分得开。
        // 以前真正丢账的不是这一行，是「一条都没发出去」时用「补漏 短x/正y」这个拼出来的标签去 annotate，
        // 跟任何真实请求行都对不上，备注被静默吞掉——那处已改成把实况返回给主行去写。
        val label = "$tag 短${shorts.size}/正${bodies.size}"
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = label,
            sections = sources.size,
            // 补漏批也按原文净字数记账：多块时串里带了编号行与分隔行，不传就比标签上的字数虚高
            sourceChars = sources.sumOf { it.length },
        )
        val raw = translated.getOrNull()
        if (raw == null) {
            TranslateUsageLog.annotate(label, sources.size, "补漏失败")
            return 0
        }
        val parts = mapSections(raw, sources.size)?.first
        if (parts == null || parts.size != sources.size) {
            TranslateUsageLog.annotate(label, sources.size, "补漏拿到输出但对不齐")
            return 0
        }
        var done = 0
        var stillEmpty = 0
        sources.forEachIndexed { index, source ->
            val text = parts[index].trim()
            if (looksUntranslated(source, text)) {
                stillEmpty++
                return@forEachIndexed
            }
            val rows = targets[source].orEmpty()
            rows.forEach { (key, isBody) ->
                if (isBody) bodyTextCache.put(key, text) else shortTextCache.put(key, text)
            }
            val shortRows = rows.filterNot { it.second }.map { it.first to text }
            val bodyRows = rows.filter { it.second }.map { it.first to text }
            if (shortRows.isNotEmpty()) {
                shortSourceCache.put(source, text)
                persistShort(shortRows, source)
            }
            if (bodyRows.isNotEmpty()) {
                bodySourceCache.put(source, text)
                persistLong(bodyRows, source)
            }
            done++
        }
        if (done > 0) bumpRevision()
        TranslateUsageLog.annotate(
            label = label,
            sections = sources.size,
            extra = "补回 $done/${sources.size}" +
                (if (stillEmpty > 0) "·仍空$stillEmpty" else "") +
                (if (note.isNotBlank()) "·$note" else ""),
        )
        return done
    }

    /** 漏掉的这些原文是什么性质：日文正文、汉字标题、纯拉丁、符号串，漏的原因各不相同。 */
    private fun describeMissedKinds(missed: List<String>): String {
        var kana = 0
        var han = 0
        var latin = 0
        var other = 0
        missed.forEach { source ->
            val kanaCount = source.count { isKana(it) }
            when {
                kanaCount > 0 && kanaCount * 4 >= source.length -> kana++
                source.any { it in '\u4E00'..'\u9FFF' } -> han++
                source.any { it in 'A'..'Z' || it in 'a'..'z' } -> latin++
                else -> other++
            }
        }
        val parts = mutableListOf<String>()
        if (kana > 0) parts += "日文$kana"
        if (han > 0) parts += "汉字$han"
        if (latin > 0) parts += "拉丁$latin"
        if (other > 0) parts += "符号$other"
        return if (parts.isEmpty()) "无" else parts.joinToString(" ")
    }

    /**
     * 合批对不齐时的退路：按通道各发一次，别让一条长正文把同批短文本一起拖回原文。
     *
     * 代价最多回到 5.13.64 的两次请求，好处是合批成功时只花一次；
     * 额度紧张时不做拆半与逐条连环重试，整批认输等界面下次再翻，把名额留给首屏——
     * 九个名额的一窗里，连环重试一次失败就要烧掉三四个，比省下的那一次贵得多。
     */
    private suspend fun retryMergedPart(
        client: TranslateClient,
        settings: TranslateSettings,
        part: MergedPart,
        priority: Boolean,
        /** 上一次失败的原因：模型直接拒绝生成和网络报错要用完全不同的退路。 */
        error: Throwable? = null,
        /** 是不是「拿到输出却对不齐」：那批内容确实挤不进一个请求，下次让它们各走各的。 */
        misaligned: Boolean = false,
    ) {
        val shortKeys = part.shorts.map { it.first }
        val bodyKeys = part.bodies.map { it.first }
        // 模型拒绝生成（「无法生成该内容」）不是额度问题，原样重发还是会被拒，
        // 所以按通道拆开发一次：实机日志里七段三千九百字整批被拒，拆成两千二百字与一千七百字两批都过了。
        // 但拒答不往隔离集合里记：隔离的语义是「这批内容挤不进一个请求、必须各走各的」，
        // 被拒的这批原文在拆发成功后已经写进缓存，再记一遍只会让它们以后永远被踢出合批、多花名额。
        val refused = !misaligned && isContentRefusal(error)
        if (!refused && tightQuota(settings)) return
        if (part.shorts.isNotEmpty()) {
            // 被拒的短文本不能原样整批再撞一次：同一份请求重发，模型基本照样拒。
            // 按十六条、六百字拆成两小批，内容变了才有过关机会。
            val chunks = if (refused) chunkShortsForRefusal(part.shorts) else listOf(part.shorts)
            chunks.forEach { chunk ->
                runCatching {
                    translateShortTexts(client, settings, chunk, priority, "补救·短文本批")
                }
            }
        }
        if (part.bodies.isNotEmpty()) {
            val chunks = if (refused) {
                chunkBodiesByChars(part.bodies, REFUSED_BODY_CHARS)
            } else {
                listOf(part.bodies)
            }
            chunks.forEach { chunk ->
                val result = runCatching {
                    translateLongTexts(client, settings, chunk, priority, "补救·正文批")
                }.getOrNull()
                // 补救这一批还是被拒：三千字这个尺寸要再折一半才过得去。
                // 5.13.74 日志里三千九百五十二字整批被拒，补救拆成两千二百七十四字与一千六百七十字，
                // 小的那批过了、两千二百七十四字那批又被拒；那批内容不进隔离，界面下一窗整块重发
                // 才成功，用户白等八十八秒。就地再折一半，同窗内就能把这段正文补上。
                val stillRefused = refused && chunk.size > 1 &&
                    result?.exceptionOrNull()?.let { isContentRefusal(it) } == true
                if (stillRefused) {
                    chunkBodiesByChars(chunk, REFUSED_BODY_CHARS / 2).forEach { finer ->
                        runCatching {
                            translateLongTexts(client, settings, finer, priority, "补救·正文细批")
                        }
                    }
                }
            }
        }
    }

    /**
     * 这一段译文到底算不算翻出来了。
     *
     * 5.13.77 实机日志里轻小说首页四块全记「成功」，界面却一条都没翻：
     * 「块1/4 短39/正4 段=42 字=4170 耗时=3097ms 额度=4/9 成功」——
     * 四十二段四千多字只花三秒，模型多半把原文原样吐了回来，甚至直接交了几十个空行。
     * 段数对得上就记成功、就写进缓存，界面读到的自然还是日文，名额已经花掉，
     * 而且因为「成功」了，同一批内容永远不会再翻第二次。
     * 成功与否不能只看分隔行数，还得看这段译文到底是不是译文。
     */
    private fun looksUntranslated(source: String, text: String): Boolean {
        val origin = source.filterNot { it.isWhitespace() }
        val result = text.filterNot { it.isWhitespace() }
        // 空段：模型漏了这一条，以前直接跳过，界面永远等不到译文
        if (result.isEmpty()) return true
        // 一字不差照抄原文：最常见的一种「假成功」
        if (result == origin) return true
        // 原文是日文或韩文时，译文里的假名、谚文还占一半以上，就是原样返回而不是译文
        val originKana = origin.count { isKana(it) }
        if (originKana == 0) return false
        val resultKana = result.count { isKana(it) }
        return resultKana * 2 >= result.length && result.length * 2 >= origin.length
    }

    /**
     * 纯章序号：第一章、第 3 话、序章、番外、后记这一类。
     *
     * 中日两边写法本来就一样，模型原样吐回来是正确答案。5.13.86 实机日志里作品详情 20 条短章名
     * 有 4 条「原文回显」、单话 4 条是 4/4，全是这种：本该免翻的章名被算成漏翻，还占着补漏的位置。
     */
    private val CHAPTER_LABEL_REGEX = Regex(
        "第[0-9０-９一二三四五六七八九十百千零〇两]{1,6}[章话話节節回幕篇卷部集]" +
            "|[0-9]{1,4}[章话話节節回幕篇卷部集]" +
            "|序章|序话|序話|楔子|终章|終章|尾声|尾聲|番外|后记|後記|前记|前記|插图|插圖|目次" +
            "|プロローグ|エピローグ",
    )

    private fun isPureChapterLabel(source: String): Boolean {
        val text = source.filterNot { it.isWhitespace() }
        if (text.isEmpty() || text.length > 12) return false
        return CHAPTER_LABEL_REGEX.matches(text)
    }

    /** 假名（含平假名、片假名）与谚文：判断「这是不是还没翻的日文/韩文原文」。 */
    private fun isKana(ch: Char): Boolean =
        ch in '\u3040'..'\u30FF' || ch in '\uAC00'..'\uD7AF'

    /**
     * 中日同形的短文本：没有假名、谚文，也没有繁体特征字。
     *
     * 这类内容模型原样返回是它给的正确答案，不是漏翻：日本作者名「向原　行人」、
     * 写法一致的汉字词，翻成中文还是这几个字。只有零星几条回显时按免翻收尾，
     * 免得它永远挂在「译文未生效」里、每次进页面还重算一遍。
     * 一旦回显成片（超过本批 5%、最少 2 条），说明模型整体没干活，这条近路就不给了。
     */
    private fun isSameFormText(source: String): Boolean {
        if (source.isBlank()) return false
        for (ch in source) {
            if (isKana(ch)) return false
            if (ch in '\u4E00'..'\u9FFF' && ch in TRADITIONAL_MARKS) return false
        }
        return true
    }

    /** 模型是不是直接拒绝生成这一批内容。 */
    private fun isContentRefusal(error: Throwable?): Boolean {
        val message = error?.message.orEmpty()
        return message.contains("无法生成") ||
            message.contains("拒绝生成") ||
            message.contains("内容不合规") ||
            message.contains("敏感")
    }

    /** 按「条数 + 字数」把被拒的短文本切成若干小批：只用在补救上，正常路径仍按大块走。 */
    private fun chunkShortsForRefusal(
        shorts: List<Pair<String, String>>,
    ): List<List<Pair<String, String>>> {
        if (shorts.isEmpty()) return emptyList()
        val parts = mutableListOf<List<Pair<String, String>>>()
        var current = mutableListOf<Pair<String, String>>()
        var chars = 0
        shorts.forEach { item ->
            val full = current.isNotEmpty() &&
                (current.size >= REFUSED_SHORT_SECTIONS || chars + item.second.length > REFUSED_SHORT_CHARS)
            if (full) {
                parts += current
                current = mutableListOf()
                chars = 0
            }
            current += item
            chars += item.second.length
        }
        if (current.isNotEmpty()) parts += current
        return parts
    }

    /** 按字数把正文切成若干小批：只用在被拒之后的重发上，正常路径仍按大块走。 */
    private fun chunkBodiesByChars(
        bodies: List<Pair<String, String>>,
        limit: Int,
    ): List<List<Pair<String, String>>> {
        if (bodies.isEmpty()) return emptyList()
        val parts = mutableListOf<List<Pair<String, String>>>()
        var current = mutableListOf<Pair<String, String>>()
        var chars = 0
        bodies.forEach { item ->
            if (current.isNotEmpty() && chars + item.second.length > limit) {
                parts += current
                current = mutableListOf()
                chars = 0
            }
            current += item
            chars += item.second.length
        }
        if (current.isNotEmpty()) parts += current
        return parts
    }

    /**
     * 按原文批量查库：同一段原文可能是在别的页面、用别的键翻过的。
     *
     * 只按键查库在缓存很大时命中率很低——库里几百万条，键千差万别，原文却大量重复。
     * 这里用落库的原文指纹做两次索引查询（短文本索引、正文索引），命中直接进内存热层，
     * 换页面、冷启动都不用再翻一遍，也不占每分钟额度。
     */
    private suspend fun preloadBySource(sources: List<String>) {
        val dao = cacheDao ?: return
        val cleaned = sources.mapNotNull { normalizeText(it) }.distinct()
        if (cleaned.isEmpty()) return
        val shortHit = runCatching {
            hydrateSourceIndex(dao, cleaned, KIND_SHORT, shortSourceCache)
        }.getOrDefault(false)
        val bodyHit = runCatching {
            hydrateSourceIndex(dao, cleaned, KIND_EVENT_BODY, bodySourceCache)
        }.getOrDefault(false)
        if (shortHit || bodyHit) bumpRevision()
    }

    /** 短文本超过单批上限时的分批兜底：按上限切块逐批发，失败的那批不影响其它批。 */
    private suspend fun runShortBatches(
        client: TranslateClient,
        settings: TranslateSettings,
        pending: List<Pair<String, String>>,
        priority: Boolean = false,
        label: String = "短文本批",
    ): Result<Map<String, String>> {
        val merged = LinkedHashMap<String, String>()
        var lastError: Throwable? = null
        pending.chunked(MAX_SHORT_BATCH).forEach { part ->
            val keys = part.map { it.first }
            shortStatus.begin(keys)
            try {
                runShortBatch(client, settings, part, keys, priority, label)
                    .onSuccess { merged.putAll(it) }
                    .onFailure { lastError = it }
            } finally {
                shortStatus.end(keys)
            }
        }
        if (merged.isEmpty()) return Result.failure(lastError ?: TranslateException("译文分段没有对齐"))
        return Result.success(merged)
    }

    /** 短文本批量的实际收发：拼批、发一次请求、按分隔行切段、校验对齐、写缓存。 */
    private suspend fun runShortBatch(
        client: TranslateClient,
        settings: TranslateSettings,
        pending: List<Pair<String, String>>,
        pendingKeys: List<String>,
        priority: Boolean = false,
        label: String = "短文本批",
    ): Result<Map<String, String>> {
        // 同一段文本只翻一次：标题为空时用宣传语顶位这类情况，两处共用一个键的译文
        val keyedBySource = LinkedHashMap<String, MutableList<String>>()
        pending.forEach { (key, source) ->
            keyedBySource.getOrPut(source) { mutableListOf() }.add(key)
        }
        val sources = keyedBySource.keys.take(MAX_SHORT_BATCH)
        val combined = sources.joinToString(separator = "\n$SECTION_SEPARATOR\n")
        val instruction = "输入用单独一行 $SECTION_SEPARATOR 分成 ${sources.size} 条彼此独立的短文本，" +
            "每条是作品或活动的标题、宣传语一类的短句。请按同样的顺序、同样的分隔行输出 ${sources.size} 条译文，" +
            "只保留 ${sources.size - 1} 个分隔行，不要合并、拆分或改写分隔行，也不要添加序号、引号与解释。"
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = label,
            sections = sources.size,
            // 行内「字=」按原文净字数记：拼批时加了分隔行与编号行，不传就比标签上的字数虚高
            sourceChars = sources.sumOf { it.length },
        ).getOrElse { error ->
            return Result.failure(error)
        }
        val parts = splitSections(translated)
        if (parts.size != sources.size) {
            return Result.failure(TranslateException("译文分段没有对齐"))
        }
        val result = LinkedHashMap<String, String>()
        // 段数对上不等于翻好了：空段和照抄原文的段一律不写缓存，也不记成功
        var invalid = 0
        sources.forEachIndexed { index, source ->
            val text = parts[index].trim()
            if (looksUntranslated(source, text)) {
                invalid++
                return@forEachIndexed
            }
            // 原文索引先登记：别的页面用别的键读同一段原文时，直接拿到这一份译文
            shortSourceCache.put(source, text)
            val keys = keyedBySource[source].orEmpty()
            val rows = ArrayList<Pair<String, String>>(keys.size)
            keys.forEach { key ->
                shortTextCache.put(key, text)
                result[key] = text
                rows += key to text
            }
            persistShort(rows, source)
        }
        if (result.isEmpty() && invalid > 0) {
            return Result.failure(TranslateException("译文未生效（空段或原文回显 $invalid 段）"))
        }
        if (result.isNotEmpty()) bumpRevision()
        return Result.success(result)
    }

    /** 一段整段正文的译名：按原文索引 → 按键缓存 → 短文本通道 → 站点原文。 */
    fun bodyText(key: String, fallback: String): String =
        translatedOrNull(cachedBodyTextBySource(fallback), fallback)
            ?: translatedOrNull(cachedBodyText(key), fallback)
            // 作品简介有时先在卡片短文本通道翻过：同一段原文直接沿用，不再翻第二遍
            ?: translatedOrNull(cachedShortTextBySource(fallback), fallback)
            ?: fallback

    /** 已经翻好的整段正文；内存里没有就登记一次后台回灌，返回值仍是 null 不阻塞这一帧。 */
    fun cachedBodyText(key: String): String? {
        val trimmed = normalizeText(key) ?: return null
        bodyTextCache.get(trimmed)?.takeIf { it.isNotBlank() }?.let { return it }
        wantBodyKey(trimmed)
        return null
    }

    /** 按原文查整段正文译文：作品简介在榜单、详情、书架键不同，同一段原文只翻一次。 */
    fun cachedBodyTextBySource(source: String): String? {
        val trimmed = normalizeText(source) ?: return null
        bodySourceCache.get(trimmed)?.takeIf { it.isNotBlank() }?.let { return it }
        wantBodySource(trimmed)
        return null
    }

    /**
     * 企划说明这类整段正文合成一次请求：说明、参加方法、注意事项一屏翻一次。
     *
     * 只翻还没有译文、并且确实不是简体的那些；条数对不上就整批放弃，正文继续显示原文。
     * 一次调用只花一次请求额度，和正文、短文本翻译共用同一个每分钟限额，超了由 TranslateClient 排队。
     */
    suspend fun translateLongTexts(
        client: TranslateClient,
        settings: TranslateSettings,
        items: List<Pair<String, String>>,
        /** 首屏正文标记成高优先级，和短文本一起抢名额时排前面。 */
        priority: Boolean = false,
        /** 写进额度日志的来源标注：补救重发要能和自己单独区分开。 */
        label: String = "正文批",
    ): Result<Map<String, String>> {
        val pending = items
            .map { (key, source) -> key.trim() to source.trim() }
            .filter { (key, source) -> key.isNotEmpty() && source.isNotEmpty() }
            .filter { (key, source) ->
                cachedBodyText(key) == null &&
                    cachedBodyTextBySource(source) == null &&
                    cachedShortTextBySource(source) == null
            }
            .filter { (_, source) -> needsTranslation(source) }
            .distinctBy { it.first }
        if (pending.isEmpty()) return Result.success(emptyMap())
        // 条数和字数两个口径一起看：一屏简介是 20 来条小段落，一屏企划说明是几条长文
        val parts = chunkBodyByChars(pending)
        if (parts.size <= 1) return runBodyWithFallback(client, settings, pending, priority, label)
        // 分批之后每一批各自兜底：某一批对不齐不会连累其它批，已经翻好的段落照样上屏
        val merged = LinkedHashMap<String, String>()
        var lastError: Throwable? = null
        parts.forEachIndexed { index, part ->
            // 只有第一块算「用户正盯着的那一屏」，后面的高优先级会让队尾预取白占名额
            runBodyWithFallback(client, settings, part, priority && index == 0, label)
                .onSuccess { merged.putAll(it) }
                .onFailure { lastError = it }
        }
        return if (merged.isEmpty()) {
            Result.failure(lastError ?: TranslateException("译文分段没有对齐"))
        } else {
            Result.success(merged)
        }
    }

    /**
     * 一批正文的稳妥发法：整批 → 拆半 → 逐条，越往后切得越细。
     *
     * 简介、企划说明这类段落只要有一处对不齐，以前整批直接退回原文，
     * 表现就是一屏简介永远是日文；现在逐层收细，个别坏段落自己失败，其余照常上屏。
     */
    private suspend fun runBodyWithFallback(
        client: TranslateClient,
        settings: TranslateSettings,
        pending: List<Pair<String, String>>,
        priority: Boolean = false,
        label: String = "正文批",
    ): Result<Map<String, String>> {
        val pendingKeys = pending.map { it.first }
        bodyStatus.begin(pendingKeys)
        return try {
            val whole = runBodyBatch(client, settings, pending, pendingKeys, priority, label)
            if (whole.isSuccess || pending.size <= 1) return whole
            // 额度很紧：拆半与逐条补翻都要再花名额，先认这次失败，由界面下次重来
            if (tightQuota(settings)) return whole
            val half = pending.size / 2
            val merged = LinkedHashMap<String, String>()
            var lastError: Throwable? = whole.exceptionOrNull()
            listOf(pending.subList(0, half), pending.subList(half, pending.size)).forEach { part ->
                val keys = part.map { it.first }
                bodyStatus.begin(keys)
                try {
                    runBodyBatch(client, settings, part, keys, priority, label)
                        .onSuccess { merged.putAll(it) }
                        .onFailure { lastError = it }
                } finally {
                    bodyStatus.end(keys)
                }
            }
            // 拆半还错对齐：把没翻到的逐条补翻，一条出问题不连累整屏（榜单简介退回原文就卡在这一步）。
            // 以前只在「一条都没成」时才逐条补：拆半里成了一半的那批，剩下几条就永远留在日文了。
            val missing = pending.filter { merged[it.first] == null }
            if (missing.isNotEmpty() && missing.size <= MAX_SINGLE_RETRY) {
                missing.forEach { item ->
                    val keys = listOf(item.first)
                    bodyStatus.begin(keys)
                    try {
                        runBodyBatch(client, settings, listOf(item), keys, priority, label)
                            .onSuccess { merged.putAll(it) }
                            .onFailure { lastError = it }
                    } finally {
                        bodyStatus.end(keys)
                    }
                }
            }
            if (merged.isEmpty()) Result.failure(lastError ?: TranslateException("译文分段没有对齐"))
            else Result.success(merged)
        } finally {
            bodyStatus.end(pendingKeys)
        }
    }

    /** 按「条数 + 字数」双口径切正文批。 */
    private fun chunkBodyByChars(
        pending: List<Pair<String, String>>,
    ): List<List<Pair<String, String>>> {
        if (pending.isEmpty()) return emptyList()
        val parts = mutableListOf<List<Pair<String, String>>>()
        var current = mutableListOf<Pair<String, String>>()
        var chars = 0
        pending.forEach { item ->
            val size = item.second.length
            val full = current.size >= MAX_BODY_BATCH || chars + size > BODY_BATCH_CHARS
            if (current.isNotEmpty() && full) {
                parts += current
                current = mutableListOf()
                chars = 0
            }
            current += item
            chars += size
        }
        if (current.isNotEmpty()) parts += current
        return parts
    }

    /** 整段正文批量的实际收发：拼批、发一次请求、按分隔行切段、校验对齐、写缓存。 */
    private suspend fun runBodyBatch(
        client: TranslateClient,
        settings: TranslateSettings,
        pending: List<Pair<String, String>>,
        pendingKeys: List<String>,
        priority: Boolean = false,
        label: String = "正文批",
    ): Result<Map<String, String>> {
        val keyedBySource = LinkedHashMap<String, MutableList<String>>()
        pending.forEach { (key, source) ->
            keyedBySource.getOrPut(source) { mutableListOf() }.add(key)
        }
        val sources = keyedBySource.keys.take(MAX_BODY_BATCH)
        val combined = sources.joinToString(separator = "\n$SECTION_SEPARATOR\n")
        val instruction = "输入用单独一行 $SECTION_SEPARATOR 分成 ${sources.size} 段彼此独立的正文，" +
            "每段是作品简介、活动企划的说明、参加方法或注意事项这类独立段落。" +
            "请按同样的顺序、同样的分隔行输出 ${sources.size} 段译文，" +
            "保留每段内部的换行与项目符号，只保留 ${sources.size - 1} 个分隔行，" +
            "不要合并、拆分或改写分隔行，也不要添加序号、引号与解释。"
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = label,
            sections = sources.size,
            // 与短文本批同一个口径：行内字数只算原文，分隔行不算
            sourceChars = sources.sumOf { it.length },
        ).getOrElse { error ->
            return Result.failure(error)
        }
        val parts = splitSections(translated)
        if (parts.size != sources.size) {
            return Result.failure(TranslateException("译文分段没有对齐"))
        }
        val result = LinkedHashMap<String, String>()
        // 同上：空段与原文回显不写缓存，否则这段简介以后永远显示日文
        var invalid = 0
        sources.forEachIndexed { index, source ->
            val text = parts[index].trim()
            if (looksUntranslated(source, text)) {
                invalid++
                return@forEachIndexed
            }
            // 同一段原文在榜单、详情、书架用的是不同的键：按原文登记一份，谁先翻完谁算数
            bodySourceCache.put(source, text)
            val keys = keyedBySource[source].orEmpty()
            val rows = ArrayList<Pair<String, String>>(keys.size)
            keys.forEach { key ->
                bodyTextCache.put(key, text)
                result[key] = text
                rows += key to text
            }
            persistLong(rows, source)
        }
        if (result.isEmpty() && invalid > 0) {
            return Result.failure(TranslateException("译文未生效（空段或原文回显 $invalid 段）"))
        }
        if (result.isNotEmpty()) bumpRevision()
        return Result.success(result)
    }

    /** 登记一次预翻译；已经在翻的返回 false，调用方直接跳过。 */
    fun beginPrefetch(episodeId: String): Boolean = synchronized(inFlight) { inFlight.add(episodeId) }

    fun endPrefetch(episodeId: String) {
        synchronized(inFlight) { inFlight.remove(episodeId) }
    }

    /** 正文是否不是简体中文，需要翻译。 */
    fun needsTranslation(source: String): Boolean {
        var kana = 0
        var hangul = 0
        var han = 0
        var latin = 0
        var marks = 0
        for (ch in source) {
            when {
                ch in '\u3040'..'\u30FF' -> kana++
                ch in '\uAC00'..'\uD7AF' -> hangul++
                ch in '\u4E00'..'\u9FFF' -> {
                    han++
                    if (ch in TRADITIONAL_MARKS) marks++
                }

                ch in 'A'..'Z' || ch in 'a'..'z' -> latin++
            }
        }
        val letters = kana + hangul + han + latin
        if (letters < 20) return false
        // 日文、韩文正文：假名/谚文占一定比例就是外来文本。
        if (kana > 0 && kana * 100 / letters >= 3) return true
        if (hangul > 0 && hangul * 100 / letters >= 3) return true
        // 繁体正文：命中两个以上繁体特征字，且占汉字总数 1% 以上。
        if (han > 0 && marks >= 2 && marks * 100 >= han) return true
        // 完全不含汉字、又主要是拉丁字母：非中文正文。
        return han == 0 && latin * 100 / letters >= 60
    }

    /**
     * 标题、宣传语这类短文本是否需要翻译：字数太少不按比例算，只看有没有假名、谚文或繁体特征字。
     */
    fun needsShortTranslation(source: String): Boolean {
        if (source.isBlank()) return false
        var han = 0
        for (ch in source) {
            when {
                ch in '\u3040'..'\u30FF' -> return true
                ch in '\uAC00'..'\uD7AF' -> return true
                ch in '\u4E00'..'\u9FFF' -> han++
            }
        }
        // 纯汉字标题（企划名、赛事名、部门名、卷名）一个假名都没有，按比例判断一律当简体，
        // 结果这些标题永远停在原文。短文本一屏只发一次请求、翻完就进缓存，宁可多送一次。
        return han > 0
    }

    /**
     * 话这一侧自己补一行「译文未生效 X/N」。
     *
     * 合批路径的统计行挂在统一记账口上，话正文块、话评论、话整话正文走的是直接请求，
     * 5.13.88 实机日志里五条话请求全「成功」却一条统计行都没有，只能拿字数与 token 猜它们翻没翻。
     * 现在这几条路径成功之后各自补一行，格式与合批那边一致：空段、原文回显分开记，零也照写。
     */
    private fun annotateEpisodeResult(
        label: String,
        sections: Int,
        sources: List<String>,
        texts: List<String>,
        extra: String = "",
    ) {
        if (sources.isEmpty()) return
        var empty = 0
        var echo = 0
        sources.forEachIndexed { index, source ->
            val text = texts.getOrElse(index) { "" }.trim()
            when {
                text.isEmpty() -> empty++
                looksUntranslated(source, text) -> echo++
            }
        }
        TranslateUsageLog.annotate(
            label = label,
            sections = sections,
            extra = buildString {
                append("译文未生效 ").append(empty + echo).append('/').append(sources.size)
                append("（空").append(empty).append(" 原文回显").append(echo).append('）')
                if (extra.isNotBlank()) append('·').append(extra)
            },
        )
    }

    /**
     * 这一话在日志里的短标识：取标题前八个字，标题空时退回正文开头。
     *
     * 5.13.87 日志里同一话出现两批「话评论 段=10」与「话评论 段=8」，都没有话标识，
     * 只能靠时间挨得近来猜它们是不是同一话在重复送翻。带上话标识后，同一话多批一眼可辨，
     * 不同话的批也不必再怀疑是重复劳动。
     */
    private fun episodeTagOf(title: String, body: String): String {
        val raw = if (title.isNotBlank()) title else body
        val flat = raw.replace('\n', ' ').replace('\u3000', ' ').trim()
        if (flat.isEmpty()) return ""
        return "·" + flat.take(8)
    }

    /**
     * 整章一次翻完：标题作为输入第一行，正文紧随其后，一个请求拿回标题译文与整章译文。
     *
     * 模型没按格式给出标题时退回站点原标题，正文不丢。
     */
    suspend fun translateEpisode(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        source: String,
        comments: List<String> = emptyList(),
        /** 用户点进来就是要看这一话：一话几块正文全标高优先级，不然排在目录批次后面一等就是一窗。 */
        priority: Boolean = true,
    ): Result<TranslatedEpisode> {
        val body = source.trim()
        if (body.isEmpty()) return Result.failure(TranslateException("没有可翻译的内容"))
        val head = title.trim()
        val commentSources = comments.map { it.trim() }.filter { it.isNotEmpty() }
        // 长正文一次请求要从头生成到尾，几千字就要等十几秒：切成几块同时发，
        // 等最慢的一块就够了，体感与只翻标题的排行榜拉平。
        val chunks = splitEpisodeChunks(body)
        val episodeTag = episodeTagOf(title = head, body = body)
        if (chunks.size <= 1 && commentSources.isEmpty()) {
            return translateEpisodeSingle(client, settings, title, body, head, priority, episodeTag)
        }
        return translateEpisodePieces(
            client = client,
            settings = settings,
            title = title,
            head = head,
            chunks = chunks,
            commentSources = commentSources,
            priority = priority,
            episodeTag = episodeTag,
        )
    }

    /** 正文不分块时的原始路径：标题与正文一个请求翻完。 */
    private suspend fun translateEpisodeSingle(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        body: String,
        head: String,
        priority: Boolean = true,
        /** 这一话的短标识：只用于额度日志，分清同一话的几批与不同话的批。 */
        episodeTag: String = "",
    ): Result<TranslatedEpisode> {
        val combined = buildString {
            if (head.isNotEmpty()) {
                append(head)
                append('\n')
                append('\n')
            }
            append(body)
        }
        val instruction = if (head.isEmpty()) {
            null
        } else {
            "输入的第一行是一话的标题，空一行之后才是正文。" +
                "请把标题译文单独放在第一行，再空一行输出正文译文；标题只占一行，不要并进正文，正文分段与换行保持不变。"
        }
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = "话整话正文${episodeTag}",
            // 标题与正文之间那个空行不算字数：行内写的就是这一话的原文净字数
            sourceChars = head.length + body.length,
        ).getOrElse { error -> return Result.failure(error) }
        val main = parseEpisodeBody(text = translated, head = head, rawTitle = title)
            ?: return Result.failure(TranslateException("译文为空"))
        annotateEpisodeResult(
            label = "话整话正文${episodeTag}",
            sections = 1,
            sources = listOf(body),
            texts = listOf(main.text),
        )
        return Result.success(main)
    }

    /**
     * 一批评论译文的对齐结论：能不能用、逐条文本、以及不齐时能自证的说明。
     *
     * [note] 恒带「行=N 首段=X字」：段数不符到底是模型把十条并成了一段、还是只交了前三条，
     * 看行数与首段字数就能分清，不用再对着段数猜。
     */
    private class CommentAlignment(
        val texts: List<String>,
        val aligned: Boolean,
        val note: String,
    )

    /**
     * 判定一批评论译文能不能用。
     *
     * [allowLineFallback] 时，若模型只交回一段、段内却用空行分好，就按非空行回落一次：
     * 5.13.89 实机日志 #3 十条评论只回一段、行切正好十行，整批却按「段数不符 1/10」退回原文。
     * 回落只认行数恰好等于条数，多一行少一行都不猜——猜错会把译文错位贴到别的评论上。
     */
    private fun alignComments(
        sources: List<String>,
        raw: String?,
        parts: List<String>?,
        allowLineFallback: Boolean,
    ): CommentAlignment {
        if (sources.isEmpty()) return CommentAlignment(emptyList(), false, "")
        var picked = parts
        var byLine = false
        // 行数比条数多时的那次合并，合并前有多少行：日志要能自证「几行并成几条」
        var mergedFrom = 0
        if ((picked == null || picked.size != sources.size) && allowLineFallback && sources.size > 1) {
            val lines = raw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size == sources.size) {
                picked = lines
                byLine = true
            } else {
                // 5.13.91 实机 #14：十条评论模型只交一条分隔段、行数十三，行切对不上就整批放弃，
                // 四条评论永久留在日文原文。行数比条数多时按内容合并一次：模型把某几条拆成两行写，
                // 按原文长度比例把行分回各条，能救回就救，分不出来才认整批失败。
                val merged = mergeCommentLines(lines, sources)
                if (merged != null) {
                    picked = merged
                    mergedFrom = lines.size
                }
            }
        }
        val texts = sources.mapIndexed { index, source ->
            val text = picked?.getOrNull(index)?.trim().orEmpty()
            if (text.isEmpty() || looksUntranslated(source, text)) "" else text
        }
        val aligned = picked != null && picked.size == sources.size && texts.all { it.isNotEmpty() }
        val lineCount = raw.orEmpty().lines().count { it.isNotBlank() }
        val firstLen = picked?.firstOrNull()?.trim()?.length ?: 0
        val note = buildString {
            if (byLine) append("按行对齐 ")
            if (mergedFrom > 0) {
                append("按内容合并 ").append(mergedFrom).append("行→").append(sources.size).append("条 ")
            }
            if (picked == null) append("对不齐 ")
            else if (picked.size != sources.size) {
                append("段数不符 ").append(picked.size).append('/').append(sources.size).append(' ')
            }
            append("行=").append(lineCount).append(" 首段=").append(firstLen).append("字")
        }.trim()
        return CommentAlignment(texts, aligned, note)
    }

    /**
     * 行数比条数多时按内容把行合并回各条：分不出来时返回 null。
     *
     * 只按原文长度比例分组，不做语义猜测：同一批评论的译文长度与原文大致成比例，
     * 十三行按原文字数分回十条，比整批放弃、四条评论永久留日文要强得多。
     * 行数超过条数两倍时不这么分——那多半是模型自己加了小标题或解释，硬分只会把译文错贴到别的评论上。
     * 分组保序，既不丢行也不重排，分完仍由 [looksUntranslated] 逐条校验，有一条第没翻就整批判失败。
     */
    private fun mergeCommentLines(lines: List<String>, sources: List<String>): List<String>? {
        val count = sources.size
        if (count < 2 || lines.size <= count || lines.size > count * 2) return null
        val sourceTotal = sources.sumOf { it.length }.toDouble()
        val lineTotal = lines.sumOf { it.length }.toDouble()
        if (sourceTotal <= 0.0 || lineTotal <= 0.0) return null
        val prefix = IntArray(lines.size + 1)
        for (index in lines.indices) prefix[index + 1] = prefix[index] + lines[index].length
        // 每条按原文比例该分到多少字，动态规划在这一目标下找一种保序切法
        val expected = DoubleArray(count) { lineTotal * sources[it].length / sourceTotal }
        val inf = Double.MAX_VALUE / 4
        val best = Array(lines.size + 1) { DoubleArray(count + 1) { inf } }
        val cut = Array(lines.size + 1) { IntArray(count + 1) { -1 } }
        best[0][0] = 0.0
        for (group in 1..count) {
            for (end in group..lines.size) {
                for (start in (group - 1) until end) {
                    if (best[start][group - 1] >= inf) continue
                    val length = (prefix[end] - prefix[start]).toDouble()
                    val cost = best[start][group - 1] + kotlin.math.abs(length - expected[group - 1])
                    if (cost < best[end][group]) {
                        best[end][group] = cost
                        cut[end][group] = start
                    }
                }
            }
        }
        if (best[lines.size][count] >= inf) return null
        val groups = MutableList(count) { "" }
        var end = lines.size
        for (group in count downTo 1) {
            val start = cut[end][group]
            if (start < 0) return null
            groups[group - 1] = lines.subList(start, end).joinToString("\n")
            end = start
        }
        return groups
    }

    /** 话评论一批送翻：分隔行与 instruction 里的条数都按实发条数现算，补救的半批同样适用。 */
    private suspend fun requestComments(
        client: TranslateClient,
        settings: TranslateSettings,
        comments: List<String>,
        priority: Boolean,
        label: String,
    ): String = client.translate(
        settings = settings,
        text = comments.joinToString(separator = "\n$SECTION_SEPARATOR\n"),
        instruction = buildString {
            append("输入用单独一行 $SECTION_SEPARATOR 分成 ${comments.size} 条彼此独立的读者评论，")
            append("请按同样的顺序、同样的分隔行输出 ${comments.size} 条译文，")
            append("只保留 ${comments.size - 1} 个分隔行，不要合并、拆分或改写分隔行，也不要添加序号与解释。")
        },
        priority = priority,
        label = label,
        sections = comments.size,
        // 评论之间用分隔行连着送，行内字数只算评论正文，和标签里的字数才是一个口径
        sourceChars = comments.sumOf { it.length },
    ).getOrThrow()

    /** 分块路径：正文各块并行翻，评论单独一批同时发，最后按原顺序拼回整话。 */
    private suspend fun translateEpisodePieces(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        head: String,
        chunks: List<String>,
        commentSources: List<String>,
        priority: Boolean = true,
        /** 这一话的短标识：只用于额度日志。 */
        episodeTag: String = "",
    ): Result<TranslatedEpisode> {
        val headInstruction = "输入的第一行是一话的标题，空一行之后才是正文。" +
            "请把标题译文单独放在第一行，再空一行输出正文译文；标题只占一行，不要并进正文，正文分段与换行保持不变。"
        // 同一条评论上一屏刚翻过就直接沿用：日志里同一话两次「话评论 段=8 字=432」
        // 相隔十九秒各花一个名额，原文一模一样，第二次纯属重复劳动。
        val commentCached = commentSources.map { cachedShortTextBySource(it) }
        // 只有抢到记号的那几条才发：同一话另一处正在翻的话，这批不再重复花一个名额
        val claimed = commentSources.filter { commentInflight.add(it) }
        val pendingComments = commentSources
            .filterIndexed { index, _ -> commentCached[index] == null }
            .filter { it in claimed }
        val skippedDuplicates = commentSources.size - commentCached.count { it != null } - pendingComments.size
        val pieces = try {
            coroutineScope {
                val gate = Semaphore(EPISODE_PARALLEL)
                val bodyJobs = chunks.mapIndexed { index, chunk ->
                    async {
                        gate.withPermit {
                            val withTitle = index == 0 && head.isNotEmpty()
                            val source = if (withTitle) head + "\n\n" + chunk else chunk
                            client.translate(
                                settings = settings,
                                text = source,
                                instruction = if (withTitle) headInstruction else null,
                                priority = priority,
                                label = "话正文块${index + 1}/${chunks.size}${episodeTag}",
                                // 行内「字=」按实发原文净字数写：拼标题时加的那个空行不算字。
                                // 以前这块的行内字数是拼好的串长（含标题与空行），块尾又另写一个「块字=」，
                                // 5.13.91 日志里 #9 于是出现 2000 与 1974 两个数，看的人得猜哪个才是原文。
                                sourceChars = if (withTitle) head.length + chunk.length else chunk.length,
                            ).getOrThrow()
                        }
                    }
                }
                val commentJob = if (pendingComments.isEmpty()) {
                    null
                } else {
                    async {
                        gate.withPermit {
                            requestComments(
                                client = client,
                                settings = settings,
                                comments = pendingComments,
                                priority = priority,
                                label = "话评论${episodeTag}",
                            )
                        }
                    }
                }
                bodyJobs.awaitAll() to commentJob?.await()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            return Result.failure(error as? TranslateException ?: TranslateException("译文请求失败"))
        } finally {
            // 成也罢败也罢，这一批翻完就撤记号：不撤的话这八条评论以后永远被当成「别人在翻」跳过
            claimed.forEach { commentInflight.remove(it) }
        }
        // 话正文块每块各补一行统计：这块到底翻出来了没有，不用再拿字数与 token 猜
        pieces.first.forEachIndexed { index, text ->
            val withTitle = index == 0 && head.isNotEmpty()
            val bodyPart = if (withTitle) {
                parseEpisodeBody(text = text, head = head, rawTitle = title)?.text ?: text
            } else {
                text
            }
            annotateEpisodeResult(
                label = "话正文块${index + 1}/${chunks.size}${episodeTag}",
                sections = 1,
                sources = listOf(chunks[index]),
                texts = listOf(bodyPart),
                // 切块是不是等额不用再造一个「块字=」：行内「字=」已经是本块实发原文净字数，
                // 两个字段写同一件事只会像 5.13.91 那样给出 2000 与 1974 两个数、看的人还得猜。
            )
        }
        val head0 = pieces.first.firstOrNull().orEmpty()
        val first = parseEpisodeBody(text = head0, head = head, rawTitle = title)
            ?: return Result.failure(TranslateException("译文为空"))
        val rest = pieces.first.drop(1).map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
        val bodyText = if (rest.isEmpty()) first.text else first.text + "\n\n" + rest
        val parts = pieces.second?.let { splitSections(it) }
        // 这一批评论要么全对齐、要么全部当没翻（界面显示原文），不拼出缺条的半套译文。
        // 段数对上还不够：模型把评论原样吐回来（kana 还占一半以上）或者交空段，
        // 以前照样写进缓存并记成功，界面永远读到日文原文——这正是 5.13.78 修过的假成功。
        // 现在逐条过 looksUntranslated，有任何一条是空段或原文回显，整批判为没翻。
        // 5.13.90 补一道行级回落：模型把十条评论合成一段交回来、段内却用空行分得清清楚楚时
        // （5.13.89 实机 #3 就是输出只有一段、行切正好十行），先按非空行对一次，
        // 对得上就零名额救回整批；对不上再谈补救。
        var commentAlign = alignComments(pendingComments, pieces.second, parts, allowLineFallback = true)
        var commentNote = commentAlign.note
        var refillNote = ""
        // 行切也对不齐才拆半补救：两半边各一席、各一次请求，与合批通道的拆半口径一致。
        // 只在「本窗还剩两席以上」时动手：只剩一席时补了这半边、那半边照样空着，
        // 白花一个名额还让用户白等一回；宁可整批退回原文，等下一窗整窗重来。
        if (!commentAlign.aligned && pendingComments.size >= 2) {
            val quotaNow = TranslateQuotaMonitor.state.value
            // 限流没开时 remainingAt 返回 0，会把这个分支误判成「一席都没有」，所以先看开关
            val remaining = if (!quotaNow.enabled || quotaNow.limit <= 0) {
                Int.MAX_VALUE
            } else {
                quotaNow.remainingAt()
            }
            if (remaining >= 2) {
                val half = (pendingComments.size + 1) / 2
                val groups = listOf(pendingComments.take(half), pendingComments.drop(half))
                    .filter { it.isNotEmpty() }
                val refills = coroutineScope {
                    groups.mapIndexed { index, group ->
                        async {
                            val label = "补救·话评论${episodeTag} 块${index + 1}/${groups.size}"
                            try {
                                val raw = requestComments(
                                    client = client,
                                    settings = settings,
                                    comments = group,
                                    priority = priority,
                                    label = label,
                                )
                                Triple(
                                    label,
                                    group,
                                    alignComments(group, raw, splitSections(raw), allowLineFallback = true),
                                )
                            } catch (error: CancellationException) {
                                throw error
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }.awaitAll()
                }
                var sentBatches = 0
                var okBatches = 0
                // 按位置收，不按原文收：同一话里两条一模一样的评论不该被当成只补回了一条
                val refilled = MutableList<String?>(pendingComments.size) { null }
                refills.forEachIndexed { groupIndex, item ->
                    if (item == null) return@forEachIndexed
                    val label = item.first
                    val group = item.second
                    val alignment = item.third
                    sentBatches++
                    if (alignment.aligned) okBatches++
                    val offset = if (groupIndex == 0) 0 else groups[0].size
                    group.forEachIndexed { index, _ ->
                        val text = alignment.texts.getOrElse(index) { "" }
                        if (text.isNotEmpty() && offset + index < refilled.size) {
                            refilled[offset + index] = text
                        }
                    }
                    // 补救请求也要自己证自己：哪半边、几条、行切对不对、补回多少
                    annotateEpisodeResult(
                        label = label,
                        sections = group.size,
                        sources = group,
                        texts = alignment.texts,
                        extra = alignment.note,
                    )
                }
                val refilledCount = refilled.count { it != null }
                if (refilledCount == pendingComments.size) {
                    // 两半边都对齐才算救回来：半套译文照样不写缓存、不上屏
                    commentAlign = CommentAlignment(
                        texts = refilled.map { it.orEmpty() },
                        aligned = true,
                        note = "补救成功 实发${sentBatches}批 补回${refilledCount}/${pendingComments.size}",
                    )
                    commentNote = "段数不符·补救${okBatches}/${groups.size}批后全对齐"
                } else {
                    refillNote = "补救·候选${pendingComments.size}条 实发${sentBatches}批 " +
                        "成功${okBatches}批 补回${refilledCount}/${pendingComments.size}"
                }
            } else {
                refillNote = "补救未发·本窗剩余${remaining}席（不足2席）"
            }
        }
        val freshTexts = commentAlign.texts
        val freshAligned = commentAlign.aligned
        if (pendingComments.isNotEmpty()) {
            annotateEpisodeResult(
                label = "话评论${episodeTag}",
                sections = pendingComments.size,
                sources = pendingComments,
                texts = freshTexts,
                extra = listOf(
                    // 并发重复跳过也挂在这一行上：以前单独打一行，现在合成一行，还是能看出省了几条
                    if (skippedDuplicates > 0) "并发跳过${skippedDuplicates}条" else "",
                    commentNote,
                    refillNote,
                ).filter { it.isNotBlank() }.joinToString("·"),
            )
        }
        if (freshAligned) {
            pendingComments.forEachIndexed { index, comment ->
                val text = freshTexts[index]
                if (text.isNotEmpty()) shortSourceCache.put(comment, text)
            }
        }
        val translatedComments = if (commentSources.isNotEmpty() && (pendingComments.isEmpty() || freshAligned)) {
            val freshBySource = if (freshAligned) {
                pendingComments.mapIndexed { index, comment -> comment to freshTexts[index] }.toMap()
            } else {
                emptyMap()
            }
            commentSources.mapIndexed { index, comment ->
                TranslatedComment(source = comment, text = commentCached[index] ?: freshBySource[comment].orEmpty())
            }.filter { it.text.isNotEmpty() }
        } else {
            emptyList()
        }
        return Result.success(first.copy(text = bodyText, comments = translatedComments))
    }

    /**
     * 正文按段落切块：块数按目标字数定，块长按总字数摊平，切点落在段落边界上。
     *
     * 以前是顺序装满三千就断：3963 字被切成 3018 + 945，最慢那块仍要把三千字从头生成到尾
     * （5.13.89 实机 #9 一块 11.7 秒），跟整话一块翻省不了几秒。改成等额切：块数仍是
     * 「总字数 ÷ 三千」向上取整（上限 [EPISODE_MAX_CHUNKS]），每块目标 = 总字数 ÷ 块数，
     * 3963 字就切成一八零零 + 一八零零两块并发，等最慢一块的时间近乎减半，名额一分不多花。
     */
    private fun splitEpisodeChunks(body: String): List<String> {
        // 阈值从「一块二」收到「一块」：三千三百字那话按一块二仍整块翻，
        // 5.13.90 实机 #45 三千二百七十四字一块发了十点零秒；切两块并发等最慢那块约五六秒，
        // 只多花一个名额。三千字以内仍整块翻，不为几秒白花席位。
        if (body.length <= EPISODE_CHUNK_CHARS) return listOf(body)
        // 单行过长先硬拆：不先拆的话等额切也切不动它，一块里仍会塞进一整段超长文
        val lines = body.lines().flatMap { line ->
            if (line.length <= EPISODE_CHUNK_CHARS) listOf(line) else line.chunked(EPISODE_CHUNK_CHARS)
        }
        val text = lines.joinToString("\n")
        val total = text.length
        val count = minOf(
            EPISODE_MAX_CHUNKS,
            (total + EPISODE_CHUNK_CHARS - 1) / EPISODE_CHUNK_CHARS,
        )
        if (count <= 1) return listOf(text)
        // 每行末的字位置：切点只能落在这里，切在行中间会把一句话撕成两半
        val ends = ArrayList<Int>(lines.size)
        var acc = 0
        lines.forEachIndexed { index, line ->
            acc += line.length + if (index == lines.size - 1) 0 else 1
            ends += acc
        }
        val cuts = mutableListOf<Int>()
        for (i in 1 until count) {
            val target = (total.toLong() * i / count).toInt()
            val pick = ends.firstOrNull { it >= target } ?: total
            val lower = cuts.lastOrNull() ?: 0
            val cut = if (pick <= lower) lower + 1 else pick
            if (cut in (lower + 1) until total) cuts += cut
        }
        if (cuts.isEmpty()) return listOf(text)
        val chunks = mutableListOf<String>()
        var start = 0
        cuts.forEach { cut ->
            chunks += text.substring(start, cut)
            start = cut
        }
        chunks += text.substring(start)
        return chunks.map { it.trim('\n') }.filter { it.isNotBlank() }
    }

    /**
     * 从译文里拆出标题与正文：标题单独占第一行，其余是正文。
     *
     * 模型把标题并进了正文时，整段当正文，标题保留站点原文，不拼出错位的假标题。
     */
    private fun parseEpisodeBody(text: String, head: String, rawTitle: String): TranslatedEpisode? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (head.isEmpty()) return TranslatedEpisode(title = rawTitle, text = trimmed)
        val lines = trimmed.lines()
        val firstIndex = lines.indexOfFirst { it.isNotBlank() }
        if (firstIndex < 0) return null
        val titleLine = lines[firstIndex].trim()
        val rest = lines.drop(firstIndex + 1).dropWhile { it.isBlank() }.joinToString("\n").trim()
        if (rest.isEmpty() || titleLine.length > TITLE_MAX_CHARS) {
            return TranslatedEpisode(title = rawTitle, text = trimmed)
        }
        return TranslatedEpisode(title = titleLine, text = rest)
    }

    /**
     * 作品头部一次翻完：标题、宣传语、简介用固定分隔行分开，同一个请求拿回三段译文。
     *
     * 段数对不上时判定请求无效，界面继续显示原文，不拼出一段错位的假译文。
     */
    suspend fun translateHeader(
        client: TranslateClient,
        settings: TranslateSettings,
        title: String,
        catchphrase: String,
        introduction: String,
        /** 头部三段就是用户打开页面第一眼要看的东西：默认抢名额，不排在目录批次后面干等。 */
        priority: Boolean = true,
    ): Result<TranslatedHeader> {
        val sections = listOf(title.trim(), catchphrase.trim(), introduction.trim())
        if (sections.all { it.isEmpty() }) {
            return Result.failure(TranslateException("没有可翻译的内容"))
        }
        // 详情页头部和榜单卡写的是同一段标题、同一句宣传语、同一段简介。
        // 先查按原文登记的译文：已经有页面翻过就直接沿用，别为同一段日文再造一份不同译法。
        val knownTitle = cachedShortTextBySource(title)
        val knownCatch = cachedShortTextBySource(catchphrase) ?: cachedBodyTextBySource(catchphrase)
        val knownIntro = cachedBodyTextBySource(introduction) ?: cachedShortTextBySource(introduction)
        if (knownTitle != null &&
            (catchphrase.isBlank() || knownCatch != null) &&
            (introduction.isBlank() || knownIntro != null)
        ) {
            return Result.success(
                TranslatedHeader(
                    title = knownTitle,
                    catchphrase = knownCatch ?: catchphrase,
                    introduction = knownIntro ?: introduction,
                ),
            )
        }
        val combined = sections.joinToString(separator = "\n$SECTION_SEPARATOR\n")
        val instruction = "输入用单独一行 $SECTION_SEPARATOR 分成三段，依次是作品标题、宣传语、简介。" +
            "请按同样的顺序、同样的分隔行输出三段译文，空段仍然留空；只保留两个分隔行，不要增删或改写分隔行。"
        val translated = client.translate(
            settings = settings,
            text = combined,
            instruction = instruction,
            priority = priority,
            label = "作品头部三段",
            sections = sections.size,
            sourceChars = sections.sumOf { it.length },
        ).getOrElse { error -> return Result.failure(error) }
        val parts = splitSections(translated)
        if (parts.size != sections.size) {
            return Result.failure(TranslateException("译文分段没有对齐"))
        }
        // 已经翻过的段优先用那份旧译文，剩下的段才用这次的结果：三段看起来必须是一套
        val newTitle = knownTitle ?: parts[0].trim().ifEmpty { title }
        val newCatch = if (catchphrase.isBlank()) {
            catchphrase
        } else {
            // 模型偶尔把简介并进宣传语、或第三段直接给空：这时宁可留着原文，
            // 也不能用空串盖掉作品介绍，否则作品页的详细介绍整块消失。
            knownCatch ?: parts[1].trim().ifEmpty { catchphrase }
        }
        val newIntro = if (introduction.isBlank()) {
            introduction
        } else {
            knownIntro ?: parts[2].trim().ifEmpty { introduction }
        }
        // 头部译文一并登记到原文索引：榜单、参赛作品卡换个键读同一段时直接命中
        if (title.isNotBlank()) {
            normalizeText(title)?.let { shortSourceCache.put(it, newTitle) }
        }
        if (catchphrase.isNotBlank() && newCatch.isNotBlank()) {
            normalizeText(catchphrase)?.let { shortSourceCache.put(it, newCatch) }
        }
        if (introduction.isNotBlank() && newIntro.isNotBlank()) {
            normalizeText(introduction)?.let { bodySourceCache.put(it, newIntro) }
        }
        return Result.success(
            TranslatedHeader(
                title = newTitle,
                catchphrase = newCatch,
                introduction = newIntro,
            ),
        )
    }

    /** 头部三段合成一次请求因简介过长失败时的降级：标题与宣传语走短文本批量，
     *  简介单独走整段正文通道，各拿一份译文后合成同一个头部缓存，缺的段沿用旧缓存。 */
    suspend fun translateHeaderInParts(
        client: TranslateClient,
        settings: TranslateSettings,
        workId: String,
        title: String,
        catchphrase: String,
        introduction: String,
    ): Result<TranslatedHeader> {
        val titleKey = "header:part:title:" + workId
        val catchKey = "header:part:catch:" + workId
        val introKey = "header:part:intro:" + workId
        val shortItems = buildList {
            if (title.isNotBlank() && needsShortTranslation(title)) add(titleKey to title.trim())
            if (catchphrase.isNotBlank() && needsShortTranslation(catchphrase)) {
                add(catchKey to catchphrase.trim())
            }
        }
        val shortTexts = if (shortItems.isEmpty()) {
            emptyMap()
        } else {
            // 作品头部的标题、宣传语、简介是用户进详情第一眼看的东西，和卡片短文本抢名额时排前面
            translateShortTexts(client, settings, shortItems, priority = true).getOrElse { emptyMap() }
        }
        val introTexts = if (introduction.isNotBlank() && needsTranslation(introduction)) {
            translateLongTexts(
                client,
                settings,
                listOf(introKey to introduction.trim()),
                priority = true,
            ).getOrElse { emptyMap() }
        } else {
            emptyMap()
        }
        val previous = cachedHeader(workId)
        val translatedTitle = shortTexts[titleKey]?.takeIf { it.isNotBlank() }
        val translatedCatch = shortTexts[catchKey]?.takeIf { it.isNotBlank() }
        val translatedIntro = introTexts[introKey]?.takeIf { it.isNotBlank() }
        if (translatedTitle == null && translatedCatch == null && translatedIntro == null) {
            return Result.failure(TranslateException("头部降级翻译也没有拿到译文"))
        }
        return Result.success(
            TranslatedHeader(
                title = translatedTitle ?: previous?.title.orEmpty(),
                catchphrase = translatedCatch ?: previous?.catchphrase.orEmpty(),
                introduction = translatedIntro ?: previous?.introduction.orEmpty(),
            ),
        )
    }

    /**
     * 段落编号行：合批时每块原文前面放一行 [[n]]，让模型把编号跟着译文一起吐回来。
     *
     * 只认独占一行（行首允许空白）的编号，正文里偶然出现的方括号数字不算，避免把译文切碎。
     */
    private val SECTION_ID_TAG = Regex("""^\s*[\[［【]{1,2}\s*(\d{1,3})\s*[\]］】]{1,2}\s*(.*)$""")

    /**
     * 解析合批译文：编号能认出六成以上就按编号回填，认不出来退回按分隔行的顺序对齐。
     *
     * 返回的第二项表示这次是不是按编号回填的，写日志用：能分辨「模型换了顺序被编号救回来」
     * 与「模型没吐编号、靠顺序侥幸对上」两种成功，后续要不要继续用这个协议看这一项。
     * 缺的编号留空串，上层会当漏段处理，不会误记成翻好。
     */
    private fun mapSections(text: String, expect: Int): Pair<List<String>, Boolean>? {
        if (expect <= 1) {
            val one = splitSections(text)
            return if (one.size == expect) (one to false) else null
        }
        val byId = LinkedHashMap<Int, StringBuilder>()
        var current = -1
        for (line in text.lines()) {
            if (line.trim() == SECTION_SEPARATOR) continue
            val match = SECTION_ID_TAG.find(line)
            val id = match?.groupValues?.get(1)?.toIntOrNull()
            if (match != null && id != null && id in 1..expect) {
                if (id in byId) {
                    // 同一个编号出现两次：后一段是模型自己续写的，接回同一块
                    current = id
                } else {
                    byId[id] = StringBuilder()
                    current = id
                    val rest = match.groupValues[2].trim()
                    if (rest.isNotEmpty()) byId.getValue(id).append(rest)
                }
                continue
            }
            if (current > 0) {
                val sb = byId.getValue(current)
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(line)
            }
        }
        if (byId.size * 10 >= expect * 6) {
            return (1..expect).map { byId[it]?.toString()?.trim().orEmpty() } to true
        }
        val ordered = splitSections(text)
        return if (ordered.size == expect) (ordered to false) else null
    }

    /** 按分隔行切段；行首行尾的空白与多余空行都吃掉，避免段数被空行带偏。 */
    private fun splitSections(text: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.lines()) {
            if (line.trim() == SECTION_SEPARATOR) {
                parts += current.toString().trim()
                current.setLength(0)
            } else {
                if (current.isNotEmpty()) current.append('\n')
                current.append(line)
            }
        }
        parts += current.toString().trim()
        return parts
    }


    // ---------- 落库与预加载 ----------

    private fun persistEpisode(episodeId: String, value: TranslatedEpisode) {
        val dao = cacheDao ?: return
        val origin = episodeOrigin(episodeId)
        val now = System.currentTimeMillis()
        ioScope.launch {
            runCatching {
                dao.deleteByOrigin(origin)
                val rows = mutableListOf<TranslationCacheEntity>()
                if (value.title.isNotBlank()) {
                    rows += TranslationCacheEntity(
                        cacheKey = "$KIND_TITLE:$episodeId",
                        kind = KIND_TITLE,
                        origin = origin,
                        translated = value.title,
                        charCount = value.title.length,
                        createdAt = now,
                        accessedAt = now,
                    )
                }
                // 正文切片存，避免单行过大
                value.text.chunked(BODY_CHUNK).forEachIndexed { index, chunk ->
                    rows += TranslationCacheEntity(
                        cacheKey = "$KIND_BODY:$episodeId#" + index.toString().padStart(4, '0'),
                        kind = KIND_BODY,
                        origin = origin,
                        translated = chunk,
                        charCount = chunk.length,
                        createdAt = now,
                        accessedAt = now,
                    )
                }
                value.comments.forEachIndexed { index, comment ->
                    rows += TranslationCacheEntity(
                        cacheKey = "$KIND_COMMENT:$episodeId#" + index.toString().padStart(4, '0'),
                        kind = KIND_COMMENT,
                        origin = origin,
                        translated = comment.text,
                        charCount = comment.text.length,
                        createdAt = now,
                        accessedAt = now,
                    )
                }
                if (rows.isNotEmpty()) dao.upsertAll(rows)
            }
        }
    }

    private fun persistHeader(workId: String, value: TranslatedHeader) {
        val dao = cacheDao ?: return
        val origin = workOrigin(workId)
        val now = System.currentTimeMillis()
        ioScope.launch {
            runCatching {
                val payload = buildList {
                    if (value.title.isNotBlank()) add("title" to value.title)
                    if (value.catchphrase.isNotBlank()) add("catch" to value.catchphrase)
                    if (value.introduction.isNotBlank()) add("intro" to value.introduction)
                }
                dao.deleteByOrigin(origin)
                if (payload.isNotEmpty()) {
                    dao.upsertAll(
                        payload.map { (tag, text) ->
                            TranslationCacheEntity(
                                cacheKey = "$KIND_HEADER:$workId#$tag",
                                kind = KIND_HEADER,
                                origin = origin,
                                translated = text,
                                charCount = text.length,
                                createdAt = now,
                                accessedAt = now,
                            )
                        },
                    )
                }
            }
        }
    }

    /**
     * 卡片短文本落库：一条文本一行，来源用 text:键 标出来，清缓存时一起清。
     *
     * 同一段原文对应的几个键合成一次 upsert：一批几十条译文只写一个事务。
     * 缓存可能有几百万行、几个索引，一条一个事务在后台也是白扔 I/O。
     */
    private fun persistShort(entries: List<Pair<String, String>>, source: String) {
        if (entries.isEmpty()) return
        val dao = cacheDao ?: return
        val fingerprint = sourceFingerprint(source)
        val now = System.currentTimeMillis()
        statsCache = null
        val rows = entries.map { (key, text) ->
            TranslationCacheEntity(
                cacheKey = "$KIND_SHORT:$key",
                kind = KIND_SHORT,
                origin = "text:$key",
                translated = text,
                charCount = text.length,
                createdAt = now,
                accessedAt = now,
                sourceHash = fingerprint,
            )
        }
        ioScope.launch { runCatching { dao.upsertAll(rows) } }
    }

    /** 整段正文落库：一条文本一行，来源用 event:键 标出来，清缓存时一起清；同批合成一个事务。 */
    private fun persistLong(entries: List<Pair<String, String>>, source: String) {
        if (entries.isEmpty()) return
        val dao = cacheDao ?: return
        val fingerprint = sourceFingerprint(source)
        val now = System.currentTimeMillis()
        statsCache = null
        val rows = entries.map { (key, text) ->
            TranslationCacheEntity(
                cacheKey = "$KIND_EVENT_BODY:$key",
                kind = KIND_EVENT_BODY,
                origin = "event:$key",
                translated = text,
                charCount = text.length,
                createdAt = now,
                accessedAt = now,
                sourceHash = fingerprint,
            )
        }
        ioScope.launch { runCatching { dao.upsertAll(rows) } }
    }

    /** 打开一话之前调用：把库里的译文灌进内存，界面照旧同步取。 */
    suspend fun preloadEpisode(episodeId: String) {
        val dao = cacheDao ?: return
        if (cachedEpisode(episodeId) != null) return
        val origin = episodeOrigin(episodeId)
        val rows = runCatching { dao.findByOrigin(origin) }.getOrNull().orEmpty()
        if (rows.isEmpty()) return
        runCatching { dao.touchOrigin(origin, System.currentTimeMillis()) }
        val title = rows.firstOrNull { it.kind == KIND_TITLE }?.translated.orEmpty()
        val body = rows.filter { it.kind == KIND_BODY }
            .sortedBy { it.cacheKey }
            .joinToString("") { it.translated }
        val comments = rows.filter { it.kind == KIND_COMMENT }
            .sortedBy { it.cacheKey }
            .map { TranslatedComment(source = "", text = it.translated) }
        if (title.isBlank() && body.isBlank()) return
        putEpisodeMemory(
            episodeId,
            TranslatedEpisode(title = title, text = body, comments = comments),
        )
        bumpRevision()
    }

    /** 打开作品页之前调用：把库里的标题、宣传语、简介灌进内存。 */
    suspend fun preloadHeader(workId: String) {
        val dao = cacheDao ?: return
        if (cachedHeader(workId) != null) return
        val origin = workOrigin(workId)
        val rows = runCatching { dao.findByOrigin(origin) }.getOrNull().orEmpty()
        if (rows.isEmpty()) return
        runCatching { dao.touchOrigin(origin, System.currentTimeMillis()) }
        fun textOf(tag: String) = rows.firstOrNull { it.cacheKey.endsWith("#$tag") }?.translated.orEmpty()
        val value = TranslatedHeader(
            title = textOf("title"),
            catchphrase = textOf("catch"),
            introduction = textOf("intro"),
        )
        synchronized(headerCache) { headerCache[workId] = value }
        bumpRevision()
    }

    /**
     * 进列表页之前调用：把库里已经翻好的卡片短文本灌进内存，冷启动时卡片也能直接显示译文。
     *
     * 只查已经翻过的键，不会因为预读而发出任何翻译请求。
     */
    suspend fun preloadShortTexts(keys: List<String>) {
        val dao = cacheDao ?: return
        val wanted = keys.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filter { shortTextCache.get(it) == null }
        if (wanted.isEmpty()) return
        // 一屏几十条键逐条查库，光是「载入缓存」就要几百毫秒：一次 IN 查完再灌内存
        val rows = runCatching { dao.findByKeys(wanted.map { "$KIND_SHORT:$it" }) }
            .getOrNull()
            .orEmpty()
        var loaded = false
        rows.forEach { row ->
            if (row.kind != KIND_SHORT) return@forEach
            val key = row.origin.removePrefix("text:")
            val text = row.translated.trim()
            if (key.isEmpty() || text.isEmpty()) return@forEach
            shortTextCache.put(key, text)
            loaded = true
        }
        if (loaded) bumpRevision()
    }

    /** 打开企划详情之前调用：把库里已经翻好的整段正文灌进内存，不发任何请求。 */
    suspend fun preloadLongTexts(keys: List<String>) {
        val dao = cacheDao ?: return
        val wanted = keys.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filter { bodyTextCache.get(it) == null }
        if (wanted.isEmpty()) return
        // 同短文本：一次 IN 查回来，不再逐键各发一条 SQL
        val rows = runCatching { dao.findByKeys(wanted.map { "$KIND_EVENT_BODY:$it" }) }
            .getOrNull()
            .orEmpty()
        var loaded = false
        rows.forEach { row ->
            if (row.kind != KIND_EVENT_BODY) return@forEach
            val key = row.origin.removePrefix("event:")
            val text = row.translated.trim()
            if (key.isEmpty() || text.isEmpty()) return@forEach
            bodyTextCache.put(key, text)
            loaded = true
        }
        if (loaded) bumpRevision()
    }

    /**
     * 缓存占用（字符数）与条数，供设置页展示。
     *
     * 库里的译文可能上亿字、几百万行，每次都 SUM 全表要好几秒；这里给个短时效快照，
     * 反复进设置页直接拿上次结果，写缓存时作废。
     */
    suspend fun cacheStats(): Pair<Int, Int> {
        val now = SystemClock.elapsedRealtime()
        statsCache?.let { cached -> if (now - statsAt < STATS_TTL_MS) return cached }
        val dao = cacheDao ?: return statsCache ?: (0 to 0)
        val fresh = runCatching { dao.totalChars() to dao.count() }.getOrNull()
            ?: return statsCache ?: (0 to 0)
        statsCache = fresh
        statsAt = SystemClock.elapsedRealtime()
        return fresh
    }

    /** 清空全部翻译缓存。 */
    suspend fun clearCache() {
        // dao 还没构建说明库里本就没写过东西，但内存缓存照样要清
        cacheDao?.let { dao -> runCatching { dao.clearAll() } }
        synchronized(episodeCache) { episodeCache.clear() }
        synchronized(episodeTitleCache) { episodeTitleCache.clear() }
        synchronized(headerCache) { headerCache.clear() }
        shortTextCache.clear()
        bodyTextCache.clear()
        // 原文索引也带译文，不清的话改完翻译风格还会命中旧风格的译文
        shortSourceCache.clear()
        bodySourceCache.clear()
        wantedShortKeys.clear()
        wantedBodyKeys.clear()
        wantedShortSources.clear()
        wantedBodySources.clear()
        statsCache = null
        shortStatus.clear()
        bodyStatus.clear()
        bumpRevision()
    }

}
