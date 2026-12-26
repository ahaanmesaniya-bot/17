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
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URL

/** Play Store link of THIS build: always built from the real applicationId (app/build.gradle) */
val PLAY_LINK: String get() = "https://play.google.com/store/apps/details?id=" + BuildConfig.APPLICATION_ID
const val TRENDING_ICON = ""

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
    val plays: Int
)

data class Cat(val name: String, val icon: String)

class Burst(val id: Int, val x: Float, val y: Float)

/** All app state: settings, favorites, recent, games list, current screen. */
class Store(context: Context) {
    private val ctx: Context = context.applicationContext
    private val prefs = ctx.getSharedPreferences("r7play", Context.MODE_PRIVATE)

    // settings
    var theme by mutableStateOf("dark")
    var lang by mutableStateOf("en")
    var sound by mutableStateOf(true)
    var vib by mutableStateOf(true)
    var anim by mutableStateOf(true)
    var accent by mutableStateOf("blue")
    var noNet by mutableStateOf(false)
    val fav = mutableStateListOf<String>()
    val rec = mutableStateListOf<String>()
    val plays = mutableStateMapOf<String, Int>()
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
    val seen = HashSet<String>()
    private var burstId = 0

    private var pool: SoundPool? = null
    private var clickId = 0
    private var poolReady = false

    private fun applyState(s: JSONObject) {
        theme = s.optString("theme", "dark")
        accent = s.optString("accent", "blue")
        lang = s.optString("lang", "en")
        sound = s.optBoolean("sound", true)
        vib = s.optBoolean("vib", true)
        anim = s.optBoolean("anim", true)
        s.optJSONArray("fav")?.let { a -> for (i in 0 until a.length()) fav.add(a.getString(i)) }
        s.optJSONArray("rec")?.let { a -> for (i in 0 until a.length()) rec.add(a.getString(i)) }
        s.optJSONObject("plays")?.let { p ->
            val it = p.keys()
            while (it.hasNext()) {
                val k = it.next()
                plays[k] = p.optInt(k)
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
        initSound()
    }

    // ---------- translations ----------
    fun t(k: String): String = (TX[lang] ?: TX["en"]!!)[k] ?: k

    // ---------- saving ----------
    private fun buildState(): JSONObject {
        val s = JSONObject()
        s.put("theme", theme)
        s.put("accent", accent)
        s.put("lang", lang)
        s.put("sound", sound)
        s.put("vib", vib)
        s.put("anim", anim)
        s.put("fav", JSONArray(fav.toList()))
        s.put("rec", JSONArray(rec.toList()))
        val p = JSONObject()
        for ((k, v) in plays) p.put(k, v)
        s.put("plays", p)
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
    fun play(g: Game) {
        // fully offline app: only the games packed inside the APK can be opened
        if (!OfflineGames.isLocalUrl(g.url)) return
        if (OfflineGames.of(g.url)?.net == true && !isOnline()) {
            noNet = true
            return
        }
        vibrate(25)
        rec.remove(g.id)
        rec.add(0, g.id)
        while (rec.size > 20) rec.removeAt(rec.size - 1)
        plays[g.id] = (plays[g.id] ?: 0) + 1
        save()
        gameFail = false
        gameFailCount = 0
        game = g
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
        offline = false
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

    /** Privacy Policy / Terms / About open in the browser */
    fun openLegal(which: String) {
        openExternal(if (which == "privacy") Config.PRIVACY_URL else Config.TERMS_URL)
    }

    fun openAbout() {
        openExternal(Config.ABOUT_URL)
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

    // ---------- network (only ads and web links need it) ----------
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

    /** the games list is fixed: the games packed inside the app */
    fun load() {
        games = OfflineGames.builtinGames()
        loaded = true
    }
}
