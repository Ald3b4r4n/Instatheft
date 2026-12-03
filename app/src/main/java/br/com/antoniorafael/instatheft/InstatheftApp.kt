package br.com.antoniorafael.instatheft

import android.app.Application
import br.com.antoniorafael.instatheft.data.AppPreferences
import br.com.antoniorafael.instatheft.data.InstagramExtractor
import br.com.antoniorafael.instatheft.data.InstagramSession
import br.com.antoniorafael.instatheft.data.MediaDownloader
import br.com.antoniorafael.instatheft.data.UpdateChecker
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Contêiner de dependências simples (sem framework de DI). */
class InstatheftApp : Application(), SingletonImageLoader.Factory {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val extractor by lazy { InstagramExtractor(httpClient) }
    val downloader by lazy { MediaDownloader(this) }
    val preferences by lazy { AppPreferences(this) }
    val session by lazy { InstagramSession(this) }
    val updateChecker by lazy { UpdateChecker(httpClient, BuildConfig.GITHUB_REPO) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { httpClient })) }
            .crossfade(true)
            .build()
}
