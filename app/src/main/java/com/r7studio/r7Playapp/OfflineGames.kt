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
        val keys: List<String> = emptyList(),
        /** 3D games load their 3D library from the internet */
        val net: Boolean = false,
        /** show the app's banner ad under the game */
        val bannerAd: Boolean = false
    ) {
        val icon get() = ASSETS + page.removeSuffix(".html") + "_icon.webp"
        val banner get() = ASSETS + page.removeSuffix(".html") + "_banner.webp"
    }

    val all = listOf(
        Local("Block Puzzle", "Puzzle", "block_puzzle.html", listOf("blockpuzzle")),
        Local("Hill Adventure", "Racing", "hill_adventure.html", listOf("hilladventure")),
        Local("Nut Sort", "Puzzle", "nut_sort.html", listOf("nutsort", "nutbolt", "nutsandbolts", "nutandbolt", "boltnut", "boltsort")),
        Local("Math Master", "Brain", "math_master.html", listOf("mathmaster", "mathgame")),
        Local("Tap Away Arrows", "Puzzle", "tap_away_arrows.html", listOf("tapaway", "taparrow", "arrowpuzzle", "aeropuzzle", "arrowaway", "arrowsaway", "arrowescape", "tapaero")),
        Local("Cap Sort", "Puzzle", "cap_sort.html", net = false, bannerAd = true),
        Local("Goti Football", "2 Player", "goti_football.html", net = false, bannerAd = false),
        Local("Kumhar Studio", "3D", "matka_master.html", net = false, bannerAd = true),
        Local("Mini Block World", "3D", "mini_block_world.html", net = false, bannerAd = false),
        Local("Pizza Shop Tycoon", "3D", "pizza_tycoon.html", net = false, bannerAd = false),
        Local("Wood Screw Puzzle", "Puzzle", "wood_screw.html", net = false, bannerAd = true),
        Local("Ball Sort", "Puzzle", "ball_sort.html", net = false, bannerAd = true),
        Local("Card Match", "Brain", "card_match.html", net = false, bannerAd = true),
        Local("Dots and Boxes", "2 Player", "dots_boxes.html", net = false, bannerAd = true),
        Local("Egg Tile Match", "Puzzle", "egg_match.html", net = false, bannerAd = true),
        Local("Matchbox Clash", "2 Player", "matchbox_clash.html", net = false, bannerAd = true),
        Local("Tic Tac Toe", "2 Player", "tictactoe.html", net = false, bannerAd = false),
        Local("Water Sort", "Puzzle", "water_sort.html", net = false, bannerAd = false)
    )

    fun of(url: String): Local? = all.firstOrNull { BASE + it.page == url.trim() }

    private fun norm(s: String) = s.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }

    fun find(title: String, id: String, url: String): Local? {
        val hay = listOf(norm(title), norm(id), norm(url.trim().substringAfterLast('/')))
        return all.firstOrNull { l -> l.keys.any { k -> hay.any { it.contains(k) } } }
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

    /** The games shown in the app */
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

    /** hidden page on the same origin that puts the saved localStorage back, then opens [target] */
    fun restoreUrl(target: String): String = BASE + "_restore.html?to=" + Uri.encode(target)

    /**
     * Called from the WebView for https://appassets.androidplatform.net/games/...
     *  - /games/<name>.html          the 5 games packed in the APK (unchanged)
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
        // the 3D library shared by the 3D games, packed inside the APK
        if (name == "three.min.js") {
            return try {
                WebResourceResponse("application/javascript", "utf-8", ctx.assets.open("games/three.min.js"))
            } catch (e: Exception) {
                notFound()
            }
        }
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

    private fun notFound() = WebResourceResponse(
        "text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0))
    )
}
