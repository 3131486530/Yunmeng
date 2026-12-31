package com.Yunmeng.love.feature.kakuyomu

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Yunmeng.love.R
import com.Yunmeng.love.core.translate.TranslateQuotaMonitor
import com.Yunmeng.love.core.translate.TranslateUsageLog
import kotlinx.coroutines.delay

/**
 * 顶栏上的翻译额度小牌：显示这一分钟还剩几次请求，以及距离整窗恢复满额还有几秒。
 *
 * 额度是每分钟固定九次、从第一个请求开始算满 61 秒整窗恢复。快照只在过闸门时发布，
 * 窗口却是按时间自己走的，所以这里不能只等快照：牌子自己每 200ms 走一次表，
 * 「还剩几次」和「还有几秒回满」都按当前时刻现算。
 *
 * 旧版是「还有名额就停下不走表」，于是额度早就回满了，牌子上还挂着上一窗口用完的样子，
 * 用户只能靠猜；这一版改成一直走表，窗口一满牌子自己就跳回满额。
 *
 * 设置里填 0（不限速）或没配好翻译时不占位置。
 *
 * 长按这块牌子会把最近两百多条额度使用日志复制到剪贴板：每条请求是谁发起的、装了几段多少字、
 * 等名额等了多久、模型生成了多久、花掉之后窗口还剩几次，都在里面。用户把它粘回聊天，
 * 就能对着「这屏为什么花了五次」逐条看前因后果，不用再凭现象猜。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TranslateQuotaChip(modifier: Modifier = Modifier) {
    val quota by TranslateQuotaMonitor.state.collectAsState()
    if (!quota.enabled || quota.limit <= 0) return

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // 一直走表，不因为「暂时还有名额」就停：等窗口满 61 秒整窗回满，牌子得自己跟上。
    // 有窗口在跑时 200ms 一拍（倒计时按秒显示），窗口还没开或已经过去时 1s 一拍，省电。
    LaunchedEffect(quota) {
        while (true) {
            val ticked = SystemClock.elapsedRealtime()
            now = ticked
            delay(if (quota.windowRemainMillis(ticked) > 0L) 200L else 1_000L)
        }
    }

    val remaining = quota.remainingAt(now)
    val windowRemain = quota.windowRemainMillis(now)
    val seconds = ((windowRemain + 999L) / 1000L).toInt()
    val throttled = quota.throttledAt(now)
    // 只要窗口在跑就带倒计时（还剩几个名额也一样）：剩 7/9 时报的是「23 秒后回满 9/9」
    val text = when {
        throttled -> stringResource(R.string.translate_quota_throttled, seconds)
        windowRemain > 0L -> stringResource(R.string.translate_quota_waiting, remaining, quota.limit, seconds)
        else -> stringResource(R.string.translate_quota_remaining, remaining, quota.limit)
    }
    val container = if (remaining > 0 && !throttled) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (remaining > 0 && !throttled) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        modifier = modifier.combinedClickable(
            onClick = {},
            onLongClickLabel = stringResource(R.string.translate_quota_log_action),
            onLongClick = {
                // 长按只复制，不动额度：剪贴板里那一份就是全部证据
                clipboard.setText(
                    AnnotatedString(
                        usageLog(
                            limit = quota.limit,
                            used = quota.usedAt(now),
                            remaining = remaining,
                            throttled = throttled,
                            seconds = seconds,
                        ),
                    ),
                )
                Toast.makeText(context, R.string.translate_quota_log_copied, Toast.LENGTH_SHORT).show()
            },
        ),
        color = container,
        contentColor = contentColor,
        shape = RoundedCornerShape(50),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * 拼出复制用的日志文本：第一行先写当前窗口的样子，后面一行一条请求。
 *
 * 顺序与字段固定，粘回聊天后能直接按行读：哪一条是页面批次、哪一条是单卡兜底、哪一条是失败重试。
 * 「已用」按当前时刻现算，窗口已经回满时写 0，不拿快照里的旧数冒充现状。
 */
private fun usageLog(
    limit: Int,
    used: Int,
    remaining: Int,
    throttled: Boolean,
    seconds: Int,
): String {
    val header = buildString {
        append("云梦额度日志 上限=").append(limit)
        append(" 已用=").append(used)
        append(" 剩余=").append(remaining)
        when {
            throttled -> append(" 限流恢复=").append(seconds).append('s')
            seconds > 0 -> append(" 满额恢复=").append(seconds).append('s')
        }
    }
    return TranslateUsageLog.dump(header)
}
