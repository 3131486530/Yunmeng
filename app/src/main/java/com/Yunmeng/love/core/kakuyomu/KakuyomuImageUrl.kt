package com.Yunmeng.love.core.kakuyomu

/**
 * 把站点给出的图片地址统一成可以加载的绝对地址。
 *
 * 赛事封面字段 mainImagePath 有两种形态：2022-06-30 及更早的赛事是站内相对路径
 * （/images/contests/<slug>/main.jpg），2022 年 10 月起才改成 cdn-ak.f.st-hatena.com 的绝对地址。
 * 相对路径交给图片加载库会被当成非法 URL 丢掉，卡片上只剩占位图标，
 * 表现就是「老赛事的封面全都没有图」。
 */
internal fun kakuyomuAbsoluteImageUrl(raw: String?): String {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return ""
    return when {
        value.startsWith("https://") || value.startsWith("http://") -> value
        value.startsWith("//") -> "https:" + value
        value.startsWith("/") -> "https://kakuyomu.jp" + value
        else -> "https://kakuyomu.jp/" + value
    }
}

