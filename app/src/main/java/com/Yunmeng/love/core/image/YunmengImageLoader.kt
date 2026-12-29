package com.Yunmeng.love.core.image

import android.content.Context
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.gif.AnimatedImageDecoder
import coil3.network.CacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.Yunmeng.love.core.net.YunmengHttp
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okhttp3.OkHttpClient

object YunmengImageLoader {
    private const val MAX_PARALLEL_REQUESTS = 6
    private const val TIMEOUT_SECONDS = 15L

    @Volatile
    private var instance: ImageLoader? = null
    private val httpClient: OkHttpClient by lazy { YunmengHttp.clientBuilder().connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS).retryOnConnectionFailure(true).build() }

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) { instance ?: create(context.applicationContext).also { instance = it } }

    // 动图封面直接交给系统 ImageDecoder 逐帧解码，GIF 与动图 WebP 同一条路径。
    // minSdk 28 起 ImageDecoder 恒定可用，不需要再挂低版本解码器兜底。
    @OptIn(ExperimentalCoilApi::class)
    private fun create(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { httpClient }, cacheStrategy = { CacheStrategy.DEFAULT }))
                add(AnimatedImageDecoder.Factory())
            }
            .coroutineContext(Dispatchers.IO.limitedParallelism(MAX_PARALLEL_REQUESTS))
            .build()
}
