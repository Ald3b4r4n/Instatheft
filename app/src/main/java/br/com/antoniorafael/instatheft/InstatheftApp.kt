package br.com.antoniorafael.instatheft

import android.app.Application
import br.com.antoniorafael.instatheft.data.AppPreferences
import br.com.antoniorafael.instatheft.data.InstagramExtractor
import br.com.antoniorafael.instatheft.data.MediaDownloader
import br.com.antoniorafael.instatheft.data.UpdateChecker
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import br.com.antoniorafael.instatheft.data.WhatsAppStatuses
import okhttp3.OkHttpClient
import org.mozilla.geckoview.GeckoRuntime
import java.util.concurrent.TimeUnit

/** Contêiner de dependências simples (sem framework de DI). */
class InstatheftApp : Application(), SingletonImageLoader.Factory {

    val instagramRuntime: GeckoRuntime by lazy { GeckoRuntime.create(this) }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val extractor by lazy { InstagramExtractor(httpClient) }
    val tiktok by lazy { br.com.antoniorafael.instatheft.data.TikTokExtractor(httpClient) }
    val x by lazy { br.com.antoniorafael.instatheft.data.XExtractor(httpClient) }
    val downloader by lazy { MediaDownloader(this) }
    val clipboard by lazy { br.com.antoniorafael.instatheft.data.MediaClipboard(this, httpClient) }
    val preferences by lazy { AppPreferences(this) }
    val updateChecker by lazy { UpdateChecker(httpClient, BuildConfig.GITHUB_REPO) }
    val updateInstaller by lazy { br.com.antoniorafael.instatheft.data.UpdateInstaller(this, httpClient) }
    val updateDownloads by lazy { br.com.antoniorafael.instatheft.data.UpdateDownloads(this, updateInstaller) }

    override fun onCreate() {
        super.onCreate()
        // APKs de atualização antigos não precisam ficar guardados; um download em andamento é retomado.
        updateInstaller.cleanup()
        updateDownloads.restore()
    }
    internal val whatsAppAudios by lazy { br.com.antoniorafael.instatheft.data.WhatsAppAudios(this) }
    val voiceNotes by lazy { br.com.antoniorafael.instatheft.data.WhatsAppVoiceNotes(this) }
    val statuses by lazy { WhatsAppStatuses(this) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { httpClient }))
                // Miniaturas dos vídeos de status do WhatsApp.
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
}
