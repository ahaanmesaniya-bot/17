package com.r7studio.r7Playapp

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * Games that are packed INSIDE the app (assets/games) and run with no internet.
 * Everything else in games.json stays an online game (it needs internet and shows the No Internet dialog).
 *
 * A game from games.json becomes offline when its title / id / link contains one of the keys below.
 * The game page is served to the WebView from the APK itself (no file access, no network).
 */
object OfflineGames {
    const val HOST = "appassets.androidplatform.net"
    private const val BASE = "https://$HOST/games/"
    private const val ASSETS = "file:///android_asset/games/"

    class Local(
        val title: String,
        val type: String,
        val page: String,
        val keys: List<String>
    ) {
        val icon get() = ASSETS + page.removeSuffix(".html") + "_icon.webp"
        val banner get() = ASSETS + page.removeSuffix(".html") + "_banner.webp"
    }

    val all = listOf(
        Local("Block Puzzle", "Puzzle", "block_puzzle.html", listOf("blockpuzzle")),
        Local("Hill Adventure", "Racing", "hill_adventure.html", listOf("hilladventure")),
        Local("Nut Sort", "Puzzle", "nut_sort.html", listOf("nutsort", "nutbolt", "nutsandbolts", "nutandbolt", "boltnut", "boltsort")),
        Local("Math Master", "Brain", "math_master.html", listOf("mathmaster", "mathgame")),
        Local("Tap Away Arrows", "Puzzle", "tap_away_arrows.html", listOf("tapaway", "taparrow", "arrowpuzzle", "aeropuzzle", "arrowaway", "arrowsaway", "arrowescape", "tapaero"))
    )

    private fun norm(s: String) = s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    fun find(title: String, id: String, url: String): Local? {
        val hay = listOf(norm(title), norm(id), norm(url.trim().substringAfterLast('/')))
        return all.firstOrNull { l -> l.keys.any { k -> hay.any { it.contains(k) } } }
    }

    /** Same game, but running from the APK with its own bundled icon + banner. */
    fun localize(g: Game): Game {
        val l = find(g.title, g.id, g.url) ?: return g
        return g.copy(url = BASE + l.page, logo = l.icon, hero = l.banner, openInNewTab = false)
    }

    /** true for bundled games and for online pages on one of Config.AD_TRUSTED_HOSTS */
    fun adsAllowed(url: String): Boolean {
        val u = url.trim()
        if (isLocalUrl(u)) return true
        return try {
            val uri = Uri.parse(u)
            uri.scheme.equals("https", true) && (uri.host?.lowercase() in Config.AD_TRUSTED_HOSTS)
        } catch (e: Exception) {
            false
        }
    }

    fun isLocalUrl(url: String): Boolean = url.trim().startsWith(BASE, ignoreCase = true)

    /** Used only when the phone has no internet AND no saved games list yet (first start offline). */
    fun builtinGames(): List<Game> = all.map {
        Game(
            id = "builtin-" + it.page.removeSuffix(".html"),
            title = it.title,
            logo = it.icon,
            url = BASE + it.page,
            type = it.type,
            openInNewTab = false,
            featured = false,
            hero = it.banner,
            isNew = false,
            plays = 0
        )
    }

    /**
     * The offline games live inside the app, so they always stay in the list, even when the admin panel
     * deletes / hides them. If the admin still lists one, the admin's entry is used (featured, new, order ...).
     */
    fun ensureAll(list: List<Game>): List<Game> {
        val out = ArrayList(list)
        for (b in builtinGames()) {
            if (out.none { it.url.trim().equals(b.url, ignoreCase = true) }) out.add(b)
        }
        return out
    }

    /** address of an installed downloaded pack: https://appassets.androidplatform.net/games/<id>/<entry> */
    fun packUrl(packId: String, entry: String): String =
        BASE + packId + "/" + entry.split('/').joinToString("/") { Uri.encode(it) }

    /** hidden page on the same origin that puts the saved localStorage back, then opens [target] */
    fun restoreUrl(target: String): String = BASE + "_restore.html?to=" + Uri.encode(target)

    /**
     * Called from the WebView for https://appassets.androidplatform.net/games/...
     *  - /games/<name>.html          the 5 games packed in the APK (unchanged)
     *  - /games/<id>/<file>          a downloaded pack (filesDir/packs/g/<id>/<version>/<file>)
     *  - /games/_restore.html?to=..  restores the saved localStorage (see Store.launchUrl)
     */
    fun serve(ctx: Context, u: Uri?, headers: Map<String, String>?): WebResourceResponse? {
        if (u == null) return null
        if (!u.scheme.equals("https", true) || !u.host.equals(HOST, true)) return null
        val p = u.path ?: return null
        // anything else on our own fake host (favicon, fonts ...) must never go to the real network
        if (!p.startsWith("/games/")) return notFound()
        val name = p.removePrefix("/games/")
        if (name == "_restore.html") return restorePage(u)
        if (name.contains('/')) return servePack(ctx, name, headers)
        // only the known game pages can be opened (no other file of the APK)
        if (all.none { it.page == name }) return notFound()
        return try {
            WebResourceResponse(
                "text/html", "utf-8", 200, "OK",
                mapOf("Cache-Control" to "no-cache"),
                ctx.assets.open("games/$name")
            )
        } catch (e: Exception) {
            notFound()
        }
    }

    private fun restorePage(u: Uri): WebResourceResponse {
        val to = u.getQueryParameter("to") ?: return notFound()
        if (!isLocalUrl(to) || to.contains("_restore.html")) return notFound()
        val ls = SaveFile.lsText.ifEmpty { "{}" }
        // only keys that are missing are written: existing progress is never overwritten
        val html = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body style=\"background:#000\"><script>" +
            "var t=" + JSONObject.quote(to) + ";" +
            "try{var b=JSON.parse(" + JSONObject.quote(ls) + ");" +
            "for(var k in b){if(Object.prototype.hasOwnProperty.call(b,k)){" +
            "try{if(localStorage.getItem(k)===null){localStorage.setItem(k,String(b[k]));}}catch(e){}}}}catch(e){}" +
            "location.replace(t);</script></body></html>"
        return WebResourceResponse(
            "text/html", "utf-8", 200, "OK",
            mapOf("Cache-Control" to "no-store"),
            ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
        )
    }

    private fun servePack(ctx: Context, name: String, headers: Map<String, String>?): WebResourceResponse {
        val i = name.indexOf('/')
        val id = name.substring(0, i)
        val rel = name.substring(i + 1)
        if (rel.isEmpty() || rel.contains('\u0000')) return notFound()
        val dir = PackManager.installedDir(ctx, id) ?: return notFound()
        val base: File
        val f: File
        try {
            base = dir.canonicalFile
            f = File(base, rel).canonicalFile
        } catch (e: Exception) {
            return notFound()
        }
        // the real path must stay inside the pack folder
        if (!f.path.startsWith(base.path + File.separator) || !f.isFile) return notFound()
        val mime = mimeOf(f.name)
        val enc = if (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")) "utf-8" else null
        val len = f.length()
        try {
            val range = headers?.entries?.firstOrNull { it.key.equals("Range", true) }?.value
            if (range != null && range.startsWith("bytes=")) {
                val spec = range.removePrefix("bytes=").substringBefore(',').trim()
                val a = spec.substringBefore('-').trim()
                val b = spec.substringAfter('-', "").trim()
                val start: Long
                val end: Long
                if (a.isEmpty()) {
                    val n = b.toLongOrNull() ?: return notFound()
                    start = (len - n).coerceAtLeast(0L)
                    end = len - 1
                } else {
                    start = a.toLongOrNull() ?: return notFound()
                    end = if (b.isEmpty()) len - 1 else (b.toLongOrNull() ?: (len - 1)).coerceAtMost(len - 1)
                }
                if (start >= len || start > end) {
                    return WebResourceResponse(
                        "text/plain", "utf-8", 416, "Range Not Satisfiable",
                        mapOf("Content-Range" to "bytes */$len"), ByteArrayInputStream(ByteArray(0))
                    )
                }
                return WebResourceResponse(
                    mime, enc, 206, "Partial Content",
                    mapOf(
                        "Content-Range" to "bytes $start-$end/$len",
                        "Accept-Ranges" to "bytes",
                        "Content-Length" to (end - start + 1).toString()
                    ),
                    BoundedStream(f, start, end - start + 1)
                )
            }
            return WebResourceResponse(
                mime, enc, 200, "OK",
                mapOf("Accept-Ranges" to "bytes", "Content-Length" to len.toString(), "Cache-Control" to "no-cache"),
                FileInputStream(f)
            )
        } catch (e: Exception) {
            return notFound()
        }
    }

    private fun mimeOf(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "html", "htm" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "css" -> "text/css"
            "json", "map" -> "application/json"
            "txt", "atlas", "fnt" -> "text/plain"
            "xml" -> "application/xml"
            "wasm" -> "application/wasm"
            "webp" -> "image/webp"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "avif" -> "image/avif"
            "mp3" -> "audio/mpeg"
            "ogg", "oga" -> "audio/ogg"
            "wav" -> "audio/wav"
            "m4a", "aac" -> "audio/aac"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            else -> "application/octet-stream"
        }
    }

    /** reads only [left] bytes of a file starting at [start] (for HTTP Range requests of audio / video) */
    private class BoundedStream(f: File, start: Long, private var left: Long) : InputStream() {
        private val fis = FileInputStream(f)

        init {
            var s = start
            while (s > 0) {
                val k = fis.skip(s)
                if (k <= 0) break
                s -= k
            }
        }

        override fun read(): Int {
            if (left <= 0) return -1
            val b = fis.read()
            if (b >= 0) left--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = fis.read(b, off, minOf(len.toLong(), left).toInt())
            if (n > 0) left -= n
            return n
        }

        override fun available(): Int = minOf(left, fis.available().toLong()).toInt()
        override fun close() = fis.close()
    }

    private fun notFound() = WebResourceResponse(
        "text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0))
    )
}
