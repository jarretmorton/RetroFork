package com.swordfish.lemuroid.app.shared.covers

import android.content.Context
import android.widget.ImageView
import coil.ImageLoader
import coil.disk.DiskCache
import coil.imageLoader
import coil.load
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.swordfish.lemuroid.common.drawable.TextDrawable
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient

object CoverUtils {
    fun loadCover(
        game: Game,
        imageView: ImageView?,
    ) {
        if (imageView == null) return

        imageView.load(game.coverFrontUrl, imageView.context.imageLoader) {
            val fallbackDrawable = getFallbackDrawable(game)
            fallback(fallbackDrawable)
            error(fallbackDrawable)
        }
    }

    fun buildImageLoader(applicationContext: Context): ImageLoader {
        return ImageLoader.Builder(applicationContext)
            .diskCache(
                DiskCache.Builder()
                    .directory(applicationContext.cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.20)
                    .build(),
            )
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.20)
                    .build()
            }
            .okHttpClient {
                OkHttpClient.Builder()
                    .addNetworkInterceptor(ThrottleFailedThumbnailsInterceptor)
                    .build()
            }
            .crossfade(true)
            .interceptorDispatcher(Dispatchers.IO)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .build()
    }

    /**
     * The app icon's screen, standing in for cover art.
     *
     * Upstream hashed the title into a random hue, so a shelf of coverless games came out teal and
     * purple and pink — the one part of the app that could never be RetroFork's colour. Same
     * gradient as the icon's screen (see `tools/gen_icons.py`), with the initials in a darker
     * amber, so the missing-art state reads as brand rather than as a defect.
     */
    private const val SCREEN_TOP = 0xFFFFB52E.toInt()
    private const val SCREEN_BOTTOM = 0xFFF2900C.toInt()
    private const val SCREEN_TEXT = 0xFF8A5100.toInt()

    fun getFallbackDrawable(game: Game) = TextDrawable(computeTitle(game), SCREEN_TOP, SCREEN_BOTTOM, SCREEN_TEXT)

    fun getFallbackRemoteUrl(game: Game): String {
        val title = computeTitle(game)
        val text = Integer.toHexString(SCREEN_TEXT).substring(2)
        val background = Integer.toHexString(SCREEN_TOP).substring(2)
        return "https://fakeimg.pl/512x512/$background/$text/?font=bebas&text=$title"
    }

    private fun computeTitle(game: Game): String {
        val sanitizedName =
            game.title
                .replace(Regex("\\(.*\\)"), "")

        return sanitizedName.asSequence()
            .filter { it.isDigit() or it.isUpperCase() or (it == '&') }
            .take(3)
            .joinToString("")
            .ifBlank { game.title.first().toString() }
            .capitalize()
    }
}
