package com.r7studio.r7Playapp

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.delay

/** One shared image loader (memory + disk cache) used by EVERY game icon / banner in the app. */
object R7Images {
    @Volatile private var loader: ImageLoader? = null

    fun get(ctx: Context): ImageLoader {
        loader?.let { return it }
        synchronized(this) {
            loader?.let { return it }
            val app = ctx.applicationContext
            val l = ImageLoader.Builder(app)
                .crossfade(200)
                .respectCacheHeaders(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCache { MemoryCache.Builder(app).maxSizePercent(0.20).build() }
                .diskCache {
                    // Saved in the app's PRIVATE FILES folder (not cacheDir): Android does not wipe it when
                    // storage runs low, so an icon / banner is downloaded ONCE and then works offline.
                    DiskCache.Builder()
                        .directory(app.filesDir.resolve("r7_images"))
                        .maxSizeBytes(150L * 1024 * 1024)
                        .build()
                }
                .build()
            loader = l
            // the old, wipeable cache folder is no longer used
            try { app.cacheDir.resolve("r7_images").deleteRecursively() } catch (e: Exception) { }
            return l
        }
    }

    /**
     * Downloads every icon / banner in the list into the saved image folder, one time, in the
     * background. Pictures that are already saved are skipped (no network). Call it after games.json
     * was received, so the pictures are there even when the phone goes offline later.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun prefetch(ctx: Context, urls: Collection<String>) {
        try {
            val l = get(ctx)
            val dc = l.diskCache
            for (raw in urls.toSet()) {
                val clean = cleanImageUrl(raw)
                if (!clean.startsWith("https://")) continue
                val have = try {
                    val snap = dc?.openSnapshot(clean)
                    snap?.close()
                    snap != null
                } catch (e: Exception) { false }
                if (have) continue
                l.enqueue(
                    ImageRequest.Builder(ctx.applicationContext)
                        .data(clean)
                        .diskCacheKey(clean)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .size(64)
                        .build()
                )
            }
        } catch (e: Exception) {
        }
    }
}

/** Makes an image address safe: trims, https only, spaces encoded. Empty if unusable. */
fun cleanImageUrl(raw: String): String {
    var u = raw.trim()
    if (u.isEmpty()) return ""
    // icons / banners packed inside the app (offline games)
    if (u.startsWith("file:///android_asset/")) return u
    // icon / banner of a downloaded pack (inside the app's own files folder)
    if (u.startsWith("file:///") && u.contains("/files/packs/g/") && !u.contains("..")) return u
    if (u.startsWith("//")) u = "https:$u"
    if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
    if (!u.startsWith("https://")) return ""
    return u.replace(" ", "%20")
}

/**
 * The single image composable for the whole app. If the picture is missing or fails, nothing is
 * drawn, so whatever is behind it (the gradient + first letter placeholder) stays visible.
 * A failed load is retried automatically a few times.
 */
@Composable
fun R7Image(url: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val clean = remember(url) { cleanImageUrl(url) }
    if (clean.isEmpty()) return
    val ctx = LocalContext.current
    var attempt by remember(clean) { mutableIntStateOf(0) }
    var failed by remember(clean) { mutableStateOf(false) }

    LaunchedEffect(clean, failed, attempt) {
        if (failed && attempt < 5) {
            delay(2000L * (attempt + 1))
            attempt += 1
            failed = false
        }
    }

    val request = remember(clean, attempt) {
        ImageRequest.Builder(ctx)
            .data(clean)
            .memoryCacheKey(clean)
            .diskCacheKey(clean)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = R7Images.get(ctx),
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
        onSuccess = { failed = false },
        onError = { failed = true }
    )
}
