package com.r7studio.r7Playapp

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.WebView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL

/** Backup copy of games.json (GitHub). Used only if the Cloudflare copy cannot be read. */
const val GITHUB_URL = "https://raw.githubusercontent.com/ahaanmesaniya-bot/r7-database/main/games.json"
/** Main copy of games.json: the same file, served by Cloudflare Pages (no bandwidth limit). */
const val CF_URL = "https://r7-database.pages.dev/games.json"
/** Play Store link of THIS build: always built from the real applicationId (app/build.gradle) */
val PLAY_LINK: String get() = "https://play.google.com/store/apps/details?id=" + BuildConfig.APPLICATION_ID
const val TRENDING_ICON = "https://res.cloudinary.com/so9phvfy/image/upload/v1790938146/1000052451.png"

/** returning to the app after at least this long -> games list is checked once more */
const val RESYNC_MS = 10 * 60 * 1000L

val TAB_ORDER = listOf("home", "explore", "top", "recent", "settings")

val TX: Map<String, Map<String, String>> = mapOf(
    "en" to mapOf(
        "home" to "Home", "explore" to "Explore", "top" to "Top", "recent" to "Recent",
        "settings" to "Settings", "fav" to "Favorites", "cont" to "Continue playing",
        "nw" to "New games", "trend" to "Trending now", "rec" to "Recommended", "all" to "All games",
        "search" to "Search games", "theme" to "Theme", "color" to "Colour", "lang" to "Language",
        "sound" to "Sound", "vib" to "Vibration", "anim" to "Animations",
        "clrR" to "Clear recent games", "clrF" to "Clear favorites", "share" to "Share R7 Play",
        "rate" to "Rate this app", "feed" to "Send feedback", "priv" to "Privacy Policy",
        "terms" to "Terms of Use", "about" to "About", "switch" to "Switch game", "play" to "Play now",
        "seeall" to "See all", "load" to "Loading...", "noNet" to "No Internet Connection",
        "noNetD" to "Check your Wi-Fi or mobile data and try again.", "retry" to "Try again",
        "back" to "Back online",
        "badUrl" to "This game link is not secure, so it can't be opened.",
        "errBad" to "Game list is not readable right now", "errEmpty" to "No games are available right now",
        "errBadD" to "Please try again in a little while.", "errEmptyD" to "New games will appear here soon.",
        "cfmR" to "Clear recent games?", "cfmF" to "Clear favorites?",
        "cfmD" to "This can't be undone.", "cfmYes" to "Clear", "cfmNo" to "Cancel",
        "cleared" to "Cleared",
        "noWebView" to "This phone's web engine (Android System WebView) is missing or disabled. Please enable or update it in Play Store.",
        "gameCrash" to "The game ran out of memory and closed. Close other apps and try again.",
        "oldWeb" to "Update \"Android System WebView\" in Play Store so games and ads work properly.",
        "adWait" to "Ad is not ready yet. Please try again in a moment.",
        "adNA" to "Ad is not available right now. Please try again after a while.",
        "chkNet" to "Please check your internet connection.",
        "adPriv" to "Ad privacy settings",
        "adSkip" to "Watch the full video to get the reward.",
        "autoDl" to "Auto download",
        "autoDlD" to "Saves games you play often for offline play.",
        "needPack" to "Turn on internet to play this game. After a few plays it is saved for offline play."
    ),
    "hi" to mapOf(
        "home" to "होम", "explore" to "खोजें", "top" to "टॉप", "recent" to "हाल के",
        "settings" to "सेटिंग्स", "fav" to "पसंदीदा", "cont" to "खेलना जारी रखें",
        "nw" to "नए गेम", "trend" to "ट्रेंडिंग", "rec" to "आपके लिए", "all" to "सभी गेम",
        "search" to "गेम खोजें", "theme" to "थीम", "color" to "रंग", "lang" to "भाषा",
        "sound" to "आवाज़", "vib" to "वाइब्रेशन", "anim" to "एनिमेशन",
        "clrR" to "हाल के गेम हटाएं", "clrF" to "पसंदीदा हटाएं", "share" to "R7 Play शेयर करें",
        "rate" to "ऐप को रेट करें", "feed" to "फीडबैक भेजें", "priv" to "प्राइवेसी पॉलिसी",
        "terms" to "नियम और शर्तें", "about" to "हमारे बारे में", "switch" to "गेम बदलें", "play" to "अभी खेलें",
        "seeall" to "सभी देखें", "load" to "लोड हो रहा है...", "noNet" to "इंटरनेट कनेक्शन नहीं है",
        "noNetD" to "अपना वाई-फाई या मोबाइल डेटा जांचें और फिर कोशिश करें।",
        "retry" to "फिर से कोशिश करें", "back" to "फिर से ऑनलाइन",
        "badUrl" to "यह गेम लिंक सुरक्षित नहीं है, इसलिए खुल नहीं सकता।",
        "errBad" to "गेम की सूची अभी पढ़ी नहीं जा सकती", "errEmpty" to "अभी कोई गेम उपलब्ध नहीं है",
        "errBadD" to "कृपया थोड़ी देर बाद फिर कोशिश करें।", "errEmptyD" to "नए गेम जल्द ही यहाँ दिखेंगे।",
        "cfmR" to "हाल के गेम हटाएं?", "cfmF" to "पसंदीदा हटाएं?",
        "cfmD" to "इसे वापस नहीं लाया जा सकता।", "cfmYes" to "हटाएं", "cfmNo" to "रद्द करें",
        "cleared" to "हटा दिया",
        "noWebView" to "इस फ़ोन का वेब इंजन (Android System WebView) बंद या गायब है। कृपया उसे चालू या अपडेट करें।",
        "gameCrash" to "मेमोरी कम पड़ने से गेम बंद हो गया। दूसरे ऐप बंद करके फिर कोशिश करें।",
        "oldWeb" to "गेम और विज्ञापन सही चलें, इसके लिए Play Store में \"Android System WebView\" अपडेट करें।",
        "adWait" to "विज्ञापन अभी तैयार नहीं है। थोड़ी देर बाद फिर कोशिश करें।",
        "adNA" to "Ad अभी उपलब्ध नहीं है। कृपया थोड़ी देर बाद कोशिश करें।",
        "chkNet" to "कृपया अपना इंटरनेट कनेक्शन चेक करें।",
        "adPriv" to "विज्ञापन गोपनीयता सेटिंग",
        "adSkip" to "इनाम पाने के लिए पूरा वीडियो देखें।",
        "autoDl" to "ऑटो डाउनलोड",
        "autoDlD" to "जो गेम आप अक्सर खेलते हैं, उन्हें ऑफलाइन के लिए सेव करता है।",
        "needPack" to "यह गेम खेलने के लिए इंटरनेट चालू करें। कुछ बार खेलने के बाद यह ऑफलाइन के लिए सेव हो जाएगा।"
    )
)

data class Game(
    val id: String,
    val title: String,
    val logo: String,
    val url: String,
    val type: String,
    val openInNewTab: Boolean,
    val featured: Boolean,
    val hero: String,
    val isNew: Boolean,
    val plays: Int,
    /** offline pack (games.json "pack"); null = this game is online only */
    val pack: PackInfo? = null
) {
    val packId: String get() = PackManager.safeId(id)
}

data class Cat(val name: String, val icon: String)

/** One side (dark or light) of the theme chosen in the admin panel. Colours are #RRGGBB text ("" = keep the built-in colour). */
class ThemeSide(val primary: String, val bg: String, val card: String, val text: String, val url: String)

private val HEX6 = Regex("^#[0-9a-fA-F]{6}$")

private fun parseThemeSide(o: JSONObject?): ThemeSide? {
    if (o == null) return null
    fun hex(k: String): String {
        val v = o.optString(k, "").trim()
        return if (HEX6.matches(v)) v else ""
    }
    val url = cleanImageUrl(o.optString("url", ""))
    val side = ThemeSide(hex("primary"), hex("bg"), hex("card"), hex("text"), url)
    val empty = side.primary.isEmpty() && side.bg.isEmpty() && side.card.isEmpty() && side.text.isEmpty() && url.isEmpty()
    return if (empty) null else side
}

class Burst(val id: Int, val x: Float, val y: Float)

private fun JSONObject.str(vararg keys: String): String {
    for (k in keys) {
        val v = opt(k)
        if (v != null && v != JSONObject.NULL) {
            val s = v.toString()
            if (s.isNotEmpty() && s != "0" && s != "false") return s
        }
    }
    return ""
}

private fun JSONObject.truthy(k: String): Boolean {
    val v = opt(k) ?: return false
    return when (v) {
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty() && v != "false" && v != "0"
        else -> false
    }
}

/** Only secure https links from the admin panel are accepted; anything else counts as "not set". */
private fun cleanLink(v: String): String {
    val t = v.trim()
    return if (t.startsWith("https://", ignoreCase = true) && t.length > 8) t else ""
}

private val SHA_RE = Regex("[0-9a-f]{64}")

/** games.json "pack": {url, version, size, sha256}. Anything incomplete or not https = no pack. */
private fun parsePack(o: JSONObject): PackInfo? {
    val p = o.optJSONObject("pack") ?: return null
    val url = cleanLink(p.optString("url", ""))
    val v = p.optInt("version", 0)
    val size = p.optLong("size", 0L)
    val sha = p.optString("sha256", "").trim().lowercase()
    if (url.isEmpty() || v <= 0 || size <= 0 || !SHA_RE.matches(sha)) return null
    return PackInfo(url, v, size, sha)
}

private fun parseGames(arr: JSONArray): List<Game> {
    val out = ArrayList<Game>()
    for (n in 0 until arr.length()) {
        val o = arr.optJSONObject(n) ?: continue
        // Admin panel switch: a game that is switched OFF ("hidden": true or "live": false) is not shown
        if (o.truthy("hidden")) continue
        if (o.has("live") && !o.truthy("live")) continue
        val title = o.str("title").ifEmpty { "Untitled" }
        val id = o.str("id").ifEmpty { title }
        var plays = o.optDouble("plays", 0.0)
        if (plays.isNaN()) plays = 0.0
        out.add(
            Game(
                id = id,
                title = title,
                logo = o.str("logo", "image", "thumb"),
                url = o.str("url", "link"),
                type = o.str("type", "category").ifEmpty { "Game" },
                openInNewTab = o.truthy("openInNewTab"),
                featured = o.truthy("featured"),
                hero = o.str("hero", "banner"),
                isNew = o.truthy("new"),
                plays = plays.toInt(),
                pack = parsePack(o)
            )
        )
    }
    // games packed inside the app run offline with their own icon / banner
    // (a game packed inside the APK never uses a downloaded pack)
    return OfflineGames.ensureAll(out.map {
        val l = OfflineGames.localize(it)
        if (OfflineGames.isLocalUrl(l.url)) l.copy(pack = null) else l
    })
}

private suspend fun httpGet(url: String, timeoutMs: Int): String? = withContext(Dispatchers.IO) {
    try {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.useCaches = false
            conn.setRequestProperty("Cache-Control", "no-cache")
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

private suspend fun httpPing(url: String, timeoutMs: Int): Boolean = withContext(Dispatchers.IO) {
    try {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "HEAD"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.useCaches = false
            conn.responseCode
            true
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        false
    }
}

/** games.json: Cloudflare first, GitHub as backup. A reply that is not JSON counts as a failure. */
private suspend fun fetchGamesJson(timeoutMs: Int): String? {
    val t = System.currentTimeMillis()
    for (base in listOf(CF_URL, GITHUB_URL)) {
        val raw = httpGet("$base?t=$t", timeoutMs) ?: continue
        val head = raw.trimStart().take(1)
        if (head == "{" || head == "[") return raw
    }
    return null
}

/** All app state: settings, favorites, recent, games list, current screen. */
class Store(context: Context) {
    private val ctx: Context = context.applicationContext
    private val prefs = ctx.getSharedPreferences("r7play", Context.MODE_PRIVATE)

    // settings
    var theme by mutableStateOf("dark")
    /** theme from the admin panel (games.json "themes" + "activeThemeId"); null = built-in colours */
    var themeDark by mutableStateOf<ThemeSide?>(null)
    var themeLight by mutableStateOf<ThemeSide?>(null)
    var lang by mutableStateOf("en")
    var sound by mutableStateOf(true)
    var vib by mutableStateOf(true)
    var anim by mutableStateOf(true)
    /** save games that are played often for offline use */
    var autoDownload by mutableStateOf(true)
    val fav = mutableStateListOf<String>()
    val rec = mutableStateListOf<String>()
    val plays = mutableStateMapOf<String, Int>()
    /** when each game was played last (ms): oldest packs are removed first when the size limit is reached */
    private val lastPlayed = HashMap<String, Long>()
    /** games.json (root object) can change these three; the defaults are used otherwise */
    private var autoDownloadAfter = 3
    private var packCapMb = 500
    private var maxPackMb = 150
    /** copy of the games' localStorage (also saved in r7save.json) */
    @Volatile private var lsBackup = JSONObject()
    private var restoredThisRun = false
    private var closing = false
    private val ioExec = java.util.concurrent.Executors.newSingleThreadExecutor()

    // data
    var games by mutableStateOf(emptyList<Game>())
    var cats by mutableStateOf(emptyList<Cat>())
    var loaded by mutableStateOf(false)

    // ui
    var tab by mutableStateOf("home")
    var rseg by mutableStateOf("r")
    var cat by mutableStateOf("")
    var query by mutableStateOf("")
    var game by mutableStateOf<Game?>(null)
    var offline by mutableStateOf(false)
    /** "", "bad" (games.json unreadable) or "empty" (no games in it) */
    var dataError by mutableStateOf("")
    /** which list is waiting for a "clear?" confirmation: "", "rec" or "fav" */
    var confirmClear by mutableStateOf("")
    /** set when the open game failed to load because of the network; game reloads when net returns */
    var gameFail by mutableStateOf(false)
    var gameFailCount = 0
    var shake by mutableIntStateOf(0)
    var toastMsg by mutableStateOf<String?>(null)
    var toastTick by mutableIntStateOf(0)
    val bursts = mutableStateListOf<Burst>()

    // game player hooks
    var gameView: WebView? = null
    /** AdMob manager (banner / interstitial / rewarded); created in MainActivity */
    var ads: AdManager? = null
    @Volatile var paused = false
    /** Links set from the admin panel (games.json: privacyUrl / termsUrl / aboutUrl). Empty = not set. */
    var privacyUrl by mutableStateOf("")
    var termsUrl by mutableStateOf("")
    var aboutUrl by mutableStateOf("")

    val seen = HashSet<String>()
    private var lastRaw = ""
    /** when games.json was last requested (SystemClock.elapsedRealtime) */
    private var lastFetchAt = 0L
    /** true until a real games.json (or a saved copy of it) has been received */
    val needsFirstLoad: Boolean get() = lastRaw.isEmpty()
    private var loading = false
    private var burstId = 0

    private var pool: SoundPool? = null
    private var clickId = 0
    private var poolReady = false

    private fun applyState(s: JSONObject) {
        theme = s.optString("theme", "dark")
        lang = s.optString("lang", "en")
        sound = s.optBoolean("sound", true)
        vib = s.optBoolean("vib", true)
        anim = s.optBoolean("anim", true)
        autoDownload = s.optBoolean("autoDownload", true)
        s.optJSONArray("fav")?.let { a -> for (i in 0 until a.length()) fav.add(a.getString(i)) }
        s.optJSONArray("rec")?.let { a -> for (i in 0 until a.length()) rec.add(a.getString(i)) }
        s.optJSONObject("plays")?.let { p ->
            val it = p.keys()
            while (it.hasNext()) {
                val k = it.next()
                plays[k] = p.optInt(k)
            }
        }
        s.optJSONObject("lp")?.let { p ->
            val it = p.keys()
            while (it.hasNext()) {
                val k = it.next()
                lastPlayed[k] = p.optLong(k)
            }
        }
    }

    init {
        // r7save.json is the safety copy of the preferences (and of the games' localStorage)
        val saved = SaveFile.read(ctx)
        lsBackup = saved?.optJSONObject("ls") ?: JSONObject()
        SaveFile.lsText = if (lsBackup.length() > 0) lsBackup.toString() else ""
        try {
            val prefText = prefs.getString("r7s", null)
            if (prefText != null) {
                applyState(JSONObject(prefText))
            } else {
                // fresh install, cleared data or restored phone: take everything from the saved file
                saved?.optJSONObject("state")?.let { applyState(it) }
            }
        } catch (e: Exception) {
            try { saved?.optJSONObject("state")?.let { applyState(it) } } catch (e2: Exception) { }
        }
        PackManager.onChanged = { refreshPackImages() }
        PackManager.cleanup(ctx)
        val raw = prefs.getString("r7raw", null)
        if (raw != null && applyRaw(raw)) {
            lastRaw = raw
            loaded = true
            // app start: continue unfinished downloads / updates
            refreshPacks()
        }
        initSound()
    }

    // ---------- translations ----------
    fun t(k: String): String = (TX[lang] ?: TX["en"]!!)[k] ?: k

    // ---------- saving ----------
    private fun buildState(): JSONObject {
        val s = JSONObject()
        s.put("theme", theme)
        s.put("lang", lang)
        s.put("sound", sound)
        s.put("vib", vib)
        s.put("anim", anim)
        s.put("autoDownload", autoDownload)
        s.put("fav", JSONArray(fav.toList()))
        s.put("rec", JSONArray(rec.toList()))
        val p = JSONObject()
        for ((k, v) in plays) p.put(k, v)
        s.put("plays", p)
        val l = JSONObject()
        for ((k, v) in lastPlayed) l.put(k, v)
        s.put("lp", l)
        return s
    }

    fun save() {
        try {
            val s = buildState()
            prefs.edit().putString("r7s", s.toString()).apply()
            writeSaveFile(s)
        } catch (e: Exception) {
        }
    }

    private fun writeSaveFile(state: JSONObject) {
        val ls = lsBackup
        try {
            ioExec.execute { SaveFile.write(ctx, state, ls) }
        } catch (e: Exception) {
        }
    }

    fun gbPos(): Pair<Float, Float>? {
        if (!prefs.contains("gbx")) return null
        return Pair(prefs.getFloat("gbx", 0f), prefs.getFloat("gby", 0f))
    }

    fun saveGb(x: Float, y: Float) {
        prefs.edit().putFloat("gbx", x).putFloat("gby", y).apply()
    }

    // ---------- feedback: sound + vibration ----------
    private fun initSound() {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            p.setOnLoadCompleteListener { _, _, status -> poolReady = status == 0 }
            clickId = p.load(ctx, R.raw.click, 1)
            pool = p
        } catch (e: Exception) {
        }
    }

    fun sfx() {
        if (!sound || !poolReady) return
        try {
            pool?.play(clickId, 0.7f, 0.7f, 1, 0, 1f)
        } catch (e: Exception) {
        }
    }

    @Suppress("DEPRECATION")
    fun vibrate(ms: Long) {
        if (!vib) return
        try {
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(ms)
            }
        } catch (e: Exception) {
        }
    }

    fun tick() {
        sfx()
        vibrate(10)
    }

    fun toast(m: String) {
        toastMsg = m
        toastTick++
    }

    // ---------- navigation ----------
    fun go(k: String) {
        if (k == "explore" && tab == "explore") cat = ""
        seen.removeAll { it.startsWith("$k:") }
        tab = k
    }

    fun playCount(g: Game): Int = g.plays + (plays[g.id] ?: 0)

    // ---------- actions ----------
    /**
     * Which address the game opens from:
     *  - downloaded pack installed (and up to date, or no internet): from the phone, works offline
     *  - not downloaded + internet: the normal online game (the pack is saved later by auto download)
     *  - not downloaded + no internet: null (the caller shows "turn on internet")
     */
    private fun resolvePack(g: Game): Game? {
        val p = g.pack ?: return g
        if (OfflineGames.isLocalUrl(g.url)) return g
        val iv = PackManager.installedVersion(ctx, g.packId)
        if (iv > 0 && (iv >= p.version || !isOnline())) {
            return g.copy(url = OfflineGames.packUrl(g.packId, PackManager.entryOf(ctx, g.packId)))
        }
        return if (isOnline()) g else null
    }

    fun play(g: Game) {
        var target = g
        val canOpen = g.url.isNotBlank() && g.url.trim().startsWith("https://", ignoreCase = true) && !g.openInNewTab
        if (canOpen) {
            target = resolvePack(g) ?: run {
                toast(t("needPack"))
                return
            }
        }
        vibrate(25)
        rec.remove(g.id)
        rec.add(0, g.id)
        while (rec.size > 20) rec.removeAt(rec.size - 1)
        plays[g.id] = (plays[g.id] ?: 0) + 1
        lastPlayed[g.id] = System.currentTimeMillis()
        PackManager.markPlayed(ctx, g.packId)
        save()
        if (g.url.isBlank()) return
        if (!g.url.trim().startsWith("https://", ignoreCase = true)) {
            toast(t("badUrl"))
            return
        }
        if (g.openInNewTab) {
            openExternal(g.url.trim())
            refreshPacks()
            return
        }
        gameFail = false
        gameFailCount = 0
        // downloads stay paused while a game is open; closeGame() starts them again
        PackManager.gameOpen = true
        game = target
        refreshPacks(enqueue = false)
    }

    // ---------- offline packs (auto download) ----------
    /**
     * Rule: a game is downloaded for offline play only after the user played it [autoDownloadAfter] times
     * (default 3) in total, on any internet, and only while "Auto download" is ON. Packs that are already
     * installed are updated when games.json has a newer version. Everything else keeps playing online.
     * This only writes the wish list; PackWorker does the downloading (also when the app is closed).
     */
    fun refreshPacks(prune: Boolean = false, enqueue: Boolean = true, replace: Boolean = false) {
        try {
            if (prune && games.isNotEmpty() && dataError.isEmpty()) {
                // games removed / hidden in games.json (or without a pack now) lose their pack
                PackManager.pruneExcept(ctx, games.filter { it.pack != null }.map { it.packId }.toSet())
            }
            if (!autoDownload) {
                PackManager.writeWanted(ctx, emptyList(), packCapMb, maxPackMb)
                PackManager.cancel(ctx)
                return
            }
            val items = ArrayList<WantedPack>()
            for (g in games) {
                val p = g.pack ?: continue
                if (OfflineGames.isLocalUrl(g.url)) continue
                val installed = PackManager.installedVersion(ctx, g.packId)
                val my = plays[g.id] ?: 0
                val want = if (installed > 0) installed < p.version else my >= autoDownloadAfter
                if (want) {
                    items.add(WantedPack(g.packId, g.id, p.url, p.version, p.size, p.sha256, my, lastPlayed[g.id] ?: 0L))
                }
            }
            PackManager.writeWanted(ctx, items, packCapMb, maxPackMb)
            if (items.isNotEmpty() && enqueue) PackManager.enqueue(ctx, replace)
        } catch (e: Exception) {
        }
    }

    fun changeAutoDownload(on: Boolean) {
        autoDownload = on
        save()
        refreshPacks(enqueue = !PackManager.gameOpen)
    }

    /** a pack was installed or removed: card icons / banners are read again (installed packs give their own) */
    private fun refreshPackImages() {
        if (lastRaw.isNotEmpty()) applyRaw(lastRaw)
    }

    // ---------- progress backup (localStorage of the games) ----------
    /**
     * First start of a downloaded / bundled game in this run: if a backup exists, a hidden page on the same
     * origin first puts the saved keys back (only keys that are missing), then opens the game.
     */
    fun launchUrl(g: Game): String {
        val u = g.url.trim()
        if (!OfflineGames.isLocalUrl(u) || restoredThisRun) return u
        restoredThisRun = true
        return if (SaveFile.lsText.isNotEmpty()) OfflineGames.restoreUrl(u) else u
    }

    /** Copies the games' localStorage into r7save.json. Local games only, never an online page. */
    fun snapshotLocal(web: WebView, done: (() -> Unit)? = null) {
        val url = try { web.url ?: "" } catch (e: Throwable) { "" }
        if (!OfflineGames.isLocalUrl(url) || url.contains("_restore.html")) {
            done?.invoke()
            return
        }
        val js = "(function(){try{var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);" +
            "o[k]=localStorage.getItem(k);}return JSON.stringify(o);}catch(e){return '';}})()"
        web.evaluateJavascript(js) { res ->
            try { handleSnapshot(res) } catch (e: Exception) { }
            done?.invoke()
        }
    }

    private fun handleSnapshot(res: String?) {
        if (res == null || res == "null") return
        val text = JSONTokener(res).nextValue() as? String ?: return
        // too big (> 5 MB) or empty: skipped, the old backup stays
        if (text.isEmpty() || text.length > 5_000_000) return
        val o = JSONObject(text)
        if (o.length() == 0 && lsBackup.length() > 0) return
        val s = o.toString()
        if (s == SaveFile.lsText) return
        lsBackup = o
        SaveFile.lsText = s
        writeSaveFile(buildState())
    }

    /** Hosts a game page may navigate to inside the app: games.json host + hosts of all game links. */
    fun allowedHosts(): Set<String> {
        val out = HashSet<String>()
        try { URL(GITHUB_URL).host?.let { out.add(it.lowercase()) } } catch (e: Exception) { }
        try { URL(CF_URL).host?.let { out.add(it.lowercase()) } } catch (e: Exception) { }
        for (g in games) {
            try {
                val u = URL(g.url.trim())
                if (u.protocol.equals("https", true)) u.host?.let { out.add(it.lowercase()) }
            } catch (e: Exception) { }
        }
        return out
    }

    /** the game page could not load: show the same No Internet dialog (game reloads when net is back) */
    fun gameNetFail() {
        if (gameFail) return
        gameFail = true
        offline = true
    }

    fun closeGame() {
        if (closing) return
        val web = gameView
        val g = game
        if (web != null && g != null && OfflineGames.isLocalUrl(g.url)) {
            // save the game's progress copy first (max 0.7 s), then close
            closing = true
            var done = false
            val finish: () -> Unit = {
                if (!done) {
                    done = true
                    closing = false
                    finishClose()
                }
            }
            try {
                snapshotLocal(web) { finish() }
            } catch (e: Throwable) {
                finish()
                return
            }
            Handler(Looper.getMainLooper()).postDelayed({ finish() }, 700)
        } else {
            finishClose()
        }
    }

    private fun finishClose() {
        gameFail = false
        gameFailCount = 0
        game = null
        PackManager.gameOpen = false
        // back on the home screen the offline games are still playable, so no blocking dialog there
        if (games.isNotEmpty()) offline = false
        // downloads were paused while the game was open: continue now
        try { ioExec.execute { PackManager.cleanup(ctx) } } catch (e: Exception) { }
        refreshPacks(replace = true)
    }

    /** returns true if the game was added to favorites */
    fun toggleFav(id: String): Boolean {
        vibrate(25)
        val added = !fav.contains(id)
        if (added) fav.add(id) else fav.remove(id)
        save()
        toast(if (added) "Added to Favorites" else "Removed from Favorites")
        return added
    }

    fun burst(x: Float, y: Float) {
        bursts.add(Burst(burstId++, x, y))
    }

    fun clearList(which: String) {
        if (which == "rec") rec.clear() else fav.clear()
        save()
        toast(t("cleared"))
    }

    /** Privacy Policy / Terms: if the admin set a link, open it in the browser, else show the built-in text screen. */
    fun openLegal(which: String) {
        val link = if (which == "privacy") privacyUrl else termsUrl
        openExternal(link.ifEmpty { if (which == "privacy") Config.PRIVACY_URL else Config.TERMS_URL })
    }

    fun openAbout() {
        openExternal(aboutUrl.ifEmpty { Config.ABOUT_URL })
    }

    fun openExternal(url: String) {
        openExternalUri(Uri.parse(url))
    }

    fun openExternalUri(uri: Uri) {
        try {
            val i = Intent(Intent.ACTION_VIEW, uri)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
        }
    }

    fun shareApp() {
        try {
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_SUBJECT, "R7 Play")
            send.putExtra(Intent.EXTRA_TEXT, "Play free games on R7 Play\n$PLAY_LINK")
            val chooser = Intent.createChooser(send, "R7 Play")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(chooser)
        } catch (e: Exception) {
        }
    }

    fun rateApp() {
        try {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + BuildConfig.APPLICATION_ID))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            openExternal(PLAY_LINK)
        }
    }

    fun sendFeedback() {
        openExternalUri(Uri.parse("mailto:" + Config.SUPPORT_EMAIL + "?subject=R7%20Play%20feedback"))
    }

    // ---------- games.json ----------
    private fun applyRaw(raw: String): Boolean {
        return try {
            val text = raw.trim()
            val arr: JSONArray
            var catArr: JSONArray? = null
            var pUrl = ""
            var tUrl = ""
            var aUrl = ""
            var themeD: ThemeSide? = null
            var themeL: ThemeSide? = null
            var dlAfter = 3
            var capMb = 500
            var maxMb = 150
            if (text.startsWith("[")) {
                arr = JSONArray(text)
            } else {
                val o = JSONObject(text)
                arr = o.optJSONArray("items") ?: JSONArray()
                catArr = o.optJSONArray("categories")
                pUrl = cleanLink(o.optString("privacyUrl", ""))
                tUrl = cleanLink(o.optString("termsUrl", ""))
                aUrl = cleanLink(o.optString("aboutUrl", ""))
                val tid = o.optString("activeThemeId", "")
                val ta = o.optJSONArray("themes")
                if (tid.isNotEmpty() && ta != null) {
                    for (i in 0 until ta.length()) {
                        val t = ta.optJSONObject(i) ?: continue
                        if (t.optString("id") == tid) {
                            themeD = parseThemeSide(t)                       // flat fields = dark mode
                            themeL = parseThemeSide(t.optJSONObject("light")) // "light" object = light mode
                            break
                        }
                    }
                }
                // optional new fields (old app versions ignore them)
                dlAfter = o.optInt("autoDownloadAfter", 3).coerceIn(1, 50)
                capMb = o.optInt("packCapMb", 500).coerceIn(50, 5000)
                maxMb = o.optInt("maxPackMb", 150).coerceIn(5, 1000)
            }
            autoDownloadAfter = dlAfter
            packCapMb = capMb
            maxPackMb = maxMb
            privacyUrl = pUrl
            termsUrl = tUrl
            aboutUrl = aUrl
            themeDark = themeD
            themeLight = themeL
            val list = parseGames(arr)
            if (list.isEmpty()) {
                // valid file but every game is switched off / none exist: show the "no games" message
                games = emptyList()
                cats = emptyList()
                dataError = "empty"
                return true
            }
            val cl = ArrayList<Cat>()
            if (catArr != null) {
                for (i in 0 until catArr.length()) {
                    val c = catArr.optJSONObject(i) ?: continue
                    val name = c.str("name")
                    if (name.isNotEmpty()) cl.add(Cat(name, c.str("icon")))
                }
            }
            games = list.map { PackManager.decorate(ctx, it) }
            cats = cl
            dataError = ""
            // save every icon / banner on the phone once (works offline afterwards)
            R7Images.prefetch(ctx, list.flatMap { listOf(it.logo, it.hero) } + cl.map { it.icon } + TRENDING_ICON + listOfNotNull(themeD?.url, themeL?.url))
            true
        } catch (e: Exception) {
            if (games.isEmpty()) dataError = "bad"
            false
        }
    }

    fun isOnline(): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(n) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            true
        }
    }

    private suspend fun netOK(): Boolean {
        if (!isOnline()) return false
        val t = System.currentTimeMillis()
        return httpPing(CF_URL + "?t=" + t, 6000) || httpPing(GITHUB_URL + "?t=" + t, 6000)
    }

    suspend fun load() {
        if (loading) return
        loading = true
        try {
            // No internet and nothing saved yet (very first start): show the offline games built into
            // the app AT ONCE, no waiting for a network timeout. They are replaced by the real list
            // as soon as the internet is back (sync() does that).
            val online = isOnline()
            if (online) lastFetchAt = android.os.SystemClock.elapsedRealtime()
            if (!online && games.isEmpty()) {
                games = OfflineGames.builtinGames()
                dataError = ""
                loaded = true
            }
            val raw = if (online) {
                fetchGamesJson(if (games.isEmpty()) 2500 else 8000)
            } else null
            if (raw == null) {
                dataError = ""
                // first start without internet and no saved list: show the offline games built into the app
                if (games.isEmpty()) games = OfflineGames.builtinGames()
            }
            if (raw != null && applyRaw(raw)) {
                lastRaw = raw
                prefs.edit().putString("r7raw", raw).apply()
                refreshPacks(prune = true, enqueue = !PackManager.gameOpen)
            } else {
                chkNet(false)
            }
        } finally {
            loading = false
            loaded = true
        }
    }

    suspend fun reload() {
        loaded = false
        load()
    }

    /**
     * One quiet refresh. There is NO timer any more: the list is fetched once when the app starts (load())
     * and, at most, again when the user comes back to the app after RESYNC_MS. Never while a game is open.
     * The saved copy stays untouched unless the new data is valid and different.
     */
    suspend fun syncIfStale() {
        if (game != null) return
        if (android.os.SystemClock.elapsedRealtime() - lastFetchAt < RESYNC_MS) return
        if (!isOnline()) return
        sync()
    }

    private suspend fun sync() {
        if (games.isEmpty()) {
            load()
            return
        }
        lastFetchAt = android.os.SystemClock.elapsedRealtime()
        val raw = fetchGamesJson(8000) ?: return
        if (raw == lastRaw) return
        if (applyRaw(raw)) {
            lastRaw = raw
            prefs.edit().putString("r7raw", raw).apply()
            refreshPacks(prune = true, enqueue = !PackManager.gameOpen)
        }
    }

    suspend fun chkNet(manual: Boolean) {
        val ok = netOK()
        if (ok) {
            if (offline) {
                offline = false
                toast(t("back"))
            }
            if (games.isEmpty() && !loading) {
                loaded = false
                load()
            }
        } else {
            // the No Internet dialog is only for online games (or when there is nothing to show at all);
            // games packed inside the app work without internet
            val g = game
            val needsNet = games.isEmpty() || (g != null && !OfflineGames.isLocalUrl(g.url))
            if (needsNet || offline) {
                offline = true
                if (manual) shake++
            }
        }
    }
}
