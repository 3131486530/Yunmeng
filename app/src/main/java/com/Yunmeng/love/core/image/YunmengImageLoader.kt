package com.Yunmeng.love.core.image

import android.content.Context
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.network.CacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 全局图片加载器。
 *
 * 站点封面来自两个图床，单张最大 1MB 出头，一屏十几张一起抓会互相抢带宽；
 * 这里把抓图并发压到 6 条、单张超时收到 15 秒，宁可单张失败留给界面重试，
 * 也不要连接半开挂着、界面只留一块空灰块。
 */
object YunmengImageLoader {

    private const val MAX_PARALLEL_REQUESTS = 6
    private const val TIMEOUT_SECONDS = 15L

    @Volatile
    private var instance: ImageLoader? = null

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun get(context: Context): ImageLoader =
        instance ?: synchronized(this) {
            instance ?: create(context.applicationContext).also { instance = it }
        }

    @OptIn(ExperimentalCoilApi::class)
    private fun create(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { httpClient },
                        cacheStrategy = { CacheStrategy.DEFAULT },
                    ),
                )
            }
            .coroutineContext(Dispatchers.IO.limitedParallelism(MAX_PARALLEL_REQUESTS))
            .build()
}