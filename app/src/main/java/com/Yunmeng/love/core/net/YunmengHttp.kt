package com.Yunmeng.love.core.net

import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

/**
 * 全应用共用的网络底座：连接池与调度线程池只建一份。
 *
 * 站点抓取、翻译、WebDAV 同步、封面图四类请求的时延要求不同，超时仍由各客户端自己设，
 * 但连接复用与后台线程没有理由各备一套：各 new 一个 OkHttpClient 等于四套连接池、
 * 四组线程常驻，DNS 与 TLS 握手也要各自重来一次。
 *
 * 只共享连接池与 Dispatcher，不共享实例本身：OkHttp 允许一个连接池被多个客户端使用，
 * 各客户端的超时、拦截器、缓存策略仍互不影响。
 */
object YunmengHttp {

    /** 空闲连接保留 8 条、5 分钟：多数场景只会命中少数几个域，留太多只是占内存。 */
    private val connectionPool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    /** 全局并发上限按「多图封面 + 后台同步 + 单次翻译」的峰值给，同域放宽到 16 避免列表图排队。 */
    private val dispatcher = Dispatcher().apply {
        maxRequests = 64
        maxRequestsPerHost = 16
    }

    /** 各客户端以此为起点，再各自补超时与拦截器；共享连接池与线程池。 */
    fun clientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        .connectionPool(connectionPool)
        .dispatcher(dispatcher)
}