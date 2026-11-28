package com.r7studio.r7Playapp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** games.json -> "pack": {url, version, size, sha256} */
data class PackInfo(val url: String, val version: Int, val size: Long, val sha256: String)

/** One entry of packs/wanted.json (written by the Store, read by the worker). */
class WantedPack(
    val id: String,        // safe folder name
    val rawId: String,     // id as written in games.json (must equal manifest.json "id")
    val url: String,
    val version: Int,
    val size: Long,
    val sha256: String,
    val plays: Int,
    val lp: Long           // last played (ms)
) {
    val key: String get() = "$id:$version:$sha256"
}

private class Wanted(val items: List<WantedPack>, val capMb: Int, val maxMb: Int)

/**
 * Offline game packs (zip of html / js / css / images / audio / fonts only).
 *
 * Folder layout (all inside filesDir/packs, nothing outside the app):
 *   g/<id>/<version>/...   installed pack
 *   tmp/                   downloads (.part) and unzip work folders
 *   installed.json         {id: {v, bytes, entry, lp}}
 *   wanted.json            what the Store wants downloaded (Wi-Fi only, see Store.refreshPacks)
 *   bad.json               packs that failed verification (not retried for 24 h)
 */
object PackManager {
    const val WORK_NAME = "r7_pack_download"
    private const val MB = 1024L * 1024L
    private const val MAX_ENTRIES = 6000
    private const val MAX_UNZIP_BYTES = 600L * MB
    private const val BAD_MS = 24L * 60 * 60 * 1000
    /** no program code may come inside a pack (Google Play rule) */
    private val BLOCKED_EXT = listOf(".dex", ".so", ".jar", ".apk", ".aab", ".odex", ".oat", ".vdex")

    private val lock = Any()

    /** true while a game is open: downloads pause and old versions are not deleted */
    @Volatile var gameOpen = false
    /** called on the main thread after a pack was installed / removed */
    @Volatile var onChanged: (() -> Unit)? = null
    private var meta: JSONObject? = null

    fun safeId(id: String): String {
        val s = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
        return if (s.isEmpty()) "game" else s
    }

    // ---------------------------------------------------------------- folders
    private fun root(ctx: Context) = File(ctx.filesDir, "packs")
    private fun tmpDir(ctx: Context) = File(root(ctx), "tmp")
    private fun gamesDir(ctx: Context) = File(root(ctx), "g")
    private fun versionDir(ctx: Context, id: String, v: Int) = File(gamesDir(ctx), "$id/$v")

    // ---------------------------------------------------------------- installed.json
    private fun loadMeta(ctx: Context): JSONObject {
        meta?.let { return it }
        val o = try {
            JSONObject(File(root(ctx), "installed.json").readText())
        } catch (e: Exception) {
            JSONObject()
        }
        meta = o
        return o
    }

    private fun saveMeta(ctx: Context) {
        val o = meta ?: return
        try {
            root(ctx).mkdirs()
            SaveFile.writeAtomic(File(root(ctx), "installed.json"), o.toString())
        } catch (e: Exception) {
        }
    }

    /** installed version of a pack, 0 if none (or its folder is gone) */
    fun installedVersion(ctx: Context, id: String): Int {
        synchronized(lock) {
            val o = loadMeta(ctx).optJSONObject(id) ?: return 0
            val v = o.optInt("v", 0)
            return if (v > 0 && versionDir(ctx, id, v).isDirectory) v else 0
        }
    }

    fun entryOf(ctx: Context, id: String): String = synchronized(lock) {
        loadMeta(ctx).optJSONObject(id)?.optString("entry", "index.html")?.ifEmpty { "index.html" } ?: "index.html"
    }

    /** the folder a /games/<id>/... request is served from, or null */
    fun installedDir(ctx: Context, id: String): File? {
        val v = installedVersion(ctx, id)
        return if (v > 0) versionDir(ctx, id, v) else null
    }

    fun markPlayed(ctx: Context, id: String) {
        synchronized(lock) {
            val o = loadMeta(ctx).optJSONObject(id) ?: return
            o.put("lp", System.currentTimeMillis())
            saveMeta(ctx)
        }
    }

    private fun installedIds(ctx: Context): List<String> = synchronized(lock) {
        val out = ArrayList<String>()
        val k = loadMeta(ctx).keys()
        while (k.hasNext()) out.add(k.next())
        out
    }

    private fun bytesOf(ctx: Context, id: String): Long = synchronized(lock) {
        loadMeta(ctx).optJSONObject(id)?.optLong("bytes", 0L) ?: 0L
    }

    private fun lpOf(ctx: Context, id: String): Long = synchronized(lock) {
        loadMeta(ctx).optJSONObject(id)?.optLong("lp", 0L) ?: 0L
    }

    private fun installedTotal(ctx: Context): Long = installedIds(ctx).sumOf { bytesOf(ctx, it) }

    /** Removes a whole pack (all versions) */
    fun remove(ctx: Context, id: String) {
        synchronized(lock) {
            File(gamesDir(ctx), id).deleteRecursively()
            loadMeta(ctx).remove(id)
            saveMeta(ctx)
        }
    }

    /** Games removed / hidden in games.json (or without a pack any more) lose their pack. */
    fun pruneExcept(ctx: Context, liveIds: Set<String>) {
        var changed = false
        for (id in installedIds(ctx)) {
            if (id !in liveIds) {
                remove(ctx, id)
                changed = true
            }
        }
        // folders without an entry in installed.json (interrupted install)
        gamesDir(ctx).listFiles()?.forEach { d ->
            if (d.isDirectory && d.name !in liveIds && installedVersion(ctx, d.name) == 0) d.deleteRecursively()
        }
        if (changed) notifyChanged()
    }

    /** Old version folders and unzip leftovers. Skipped while a game is open. */
    fun cleanup(ctx: Context) {
        if (gameOpen) return
        try {
            tmpDir(ctx).listFiles()?.forEach { if (it.isDirectory) it.deleteRecursively() }
            for (id in installedIds(ctx)) {
                val cur = installedVersion(ctx, id)
                File(gamesDir(ctx), id).listFiles()?.forEach { d ->
                    if (d.name != cur.toString()) d.deleteRecursively()
                }
            }
        } catch (e: Exception) {
        }
    }

    /** Card icon / banner from the installed pack (works offline), else the games.json link stays. */
    fun decorate(ctx: Context, g: Game): Game {
        val p = g.pack ?: return g
        val id = safeId(g.id)
        val dir = installedDir(ctx, id) ?: return g
        val icon = File(dir, "icon.webp")
        val banner = File(dir, "banner.webp")
        return g.copy(
            logo = if (icon.isFile) "file://" + icon.path else g.logo,
            hero = if (banner.isFile) "file://" + banner.path else g.hero
        )
    }

    private fun notifyChanged() {
        Handler(Looper.getMainLooper()).post { onChanged?.invoke() }
    }

    // ---------------------------------------------------------------- wanted.json / bad.json
    fun writeWanted(ctx: Context, items: List<WantedPack>, capMb: Int, maxMb: Int) {
        try {
            root(ctx).mkdirs()
            val a = JSONArray()
            for (w in items) {
                a.put(
                    JSONObject().put("id", w.id).put("raw", w.rawId).put("url", w.url).put("v", w.version)
                        .put("size", w.size).put("sha", w.sha256).put("plays", w.plays).put("lp", w.lp)
                )
            }
            val o = JSONObject().put("cap", capMb).put("max", maxMb).put("items", a)
            SaveFile.writeAtomic(File(root(ctx), "wanted.json"), o.toString())
        } catch (e: Exception) {
        }
    }

    private fun readWanted(ctx: Context): Wanted {
        return try {
            val o = JSONObject(File(root(ctx), "wanted.json").readText())
            val a = o.optJSONArray("items") ?: JSONArray()
            val list = ArrayList<WantedPack>()
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                list.add(
                    WantedPack(
                        x.optString("id"), x.optString("raw"), x.optString("url"), x.optInt("v"),
                        x.optLong("size"), x.optString("sha"), x.optInt("plays"), x.optLong("lp")
                    )
                )
            }
            Wanted(list, o.optInt("cap", 500), o.optInt("max", 150))
        } catch (e: Exception) {
            Wanted(emptyList(), 500, 150)
        }
    }

    private fun isBad(ctx: Context, key: String): Boolean = synchronized(lock) {
        try {
            val o = JSONObject(File(root(ctx), "bad.json").readText())
            val ts = o.optLong(key, 0L)
            ts > 0 && System.currentTimeMillis() - ts < BAD_MS
        } catch (e: Exception) {
            false
        }
    }

    private fun markBad(ctx: Context, key: String) = synchronized(lock) {
        try {
            val f = File(root(ctx), "bad.json")
            val o = try { JSONObject(f.readText()) } catch (e: Exception) { JSONObject() }
            o.put(key, System.currentTimeMillis())
            SaveFile.writeAtomic(f, o.toString())
        } catch (e: Exception) {
        }
    }

    // ---------------------------------------------------------------- scheduling
    fun enqueue(ctx: Context, replace: Boolean) {
        try {
            val c = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED) // Wi-Fi only, never mobile data
                .setRequiresStorageNotLow(true)
                .build()
            val req = OneTimeWorkRequestBuilder<PackWorker>()
                .setConstraints(c)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
                WORK_NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                req
            )
        } catch (e: Throwable) {
        }
    }

    fun cancel(ctx: Context) {
        try {
            WorkManager.getInstance(ctx.applicationContext).cancelUniqueWork(WORK_NAME)
        } catch (e: Throwable) {
        }
    }

    // ---------------------------------------------------------------- the download loop
    /** @return true = nothing left to do, false = try again later (WorkManager backoff) */
    fun runQueue(ctx: Context, stopped: () -> Boolean): Boolean {
        cleanup(ctx)
        val tried = HashSet<String>()
        while (true) {
            if (stopped() || gameOpen) return false
            val wanted = readWanted(ctx)
            val next = wanted.items
                .filter { it.id.isNotEmpty() && installedVersion(ctx, it.id) < it.version && !isBad(ctx, it.key) && it.key !in tried }
                .maxByOrNull { it.plays } ?: return true
            tried.add(next.key)
            when (process(ctx, next, wanted, stopped)) {
                R.OK, R.SKIP -> {}
                R.NET, R.PAUSED -> return false
            }
        }
    }

    private enum class R { OK, NET, PAUSED, SKIP }

    private fun process(ctx: Context, w: WantedPack, wanted: Wanted, stopped: () -> Boolean): R {
        val maxBytes = wanted.maxMb * MB
        if (w.size <= 0 || w.size > maxBytes) return R.SKIP
        // free space: 2 x pack size + 50 MB, otherwise this game is skipped (it keeps playing online)
        val free = try { StatFs(ctx.filesDir.path).availableBytes } catch (e: Exception) { Long.MAX_VALUE }
        if (free < w.size * 2 + 50 * MB) return R.SKIP
        if (!makeRoom(ctx, w, wanted.capMb * MB)) return R.SKIP

        val tmp = tmpDir(ctx)
        tmp.mkdirs()
        val part = File(tmp, "${w.id}-${w.version}.part")
        val stale = Regex("^" + Regex.escape(w.id) + "-\\d+\\.part$")
        tmp.listFiles()?.forEach { if (it != part && stale.matches(it.name)) it.delete() }

        when (download(w, part, maxBytes, stopped)) {
            DL_OK -> {}
            DL_NET -> return R.NET
            DL_PAUSED -> return R.PAUSED
            else -> {
                part.delete()
                markBad(ctx, w.key)
                return R.SKIP
            }
        }
        // integrity: a wrong sha256 means the file is thrown away
        if (!sha256(part).equals(w.sha256, ignoreCase = true)) {
            part.delete()
            markBad(ctx, w.key)
            return R.SKIP
        }
        val x = File(tmp, "${w.id}-${w.version}-x")
        x.deleteRecursively()
        val err = unzipSafe(part, x)
        part.delete()
        if (err != null) {
            x.deleteRecursively()
            markBad(ctx, w.key)
            return R.SKIP
        }
        val entry = checkManifest(x, w.rawId)
        if (entry == null) {
            x.deleteRecursively()
            markBad(ctx, w.key)
            return R.SKIP
        }
        val bytes = dirSize(x)
        // game was opened while we were unpacking: do not touch folders now, try again later
        if (gameOpen) {
            x.deleteRecursively()
            return R.PAUSED
        }
        val target = versionDir(ctx, w.id, w.version)
        target.parentFile?.mkdirs()
        if (target.exists()) target.deleteRecursively()
        if (!x.renameTo(target)) { // atomic: the pack is either complete or not there
            x.deleteRecursively()
            return R.SKIP
        }
        synchronized(lock) {
            val old = loadMeta(ctx).optJSONObject(w.id)
            val lp = maxOf(w.lp, old?.optLong("lp", 0L) ?: 0L)
            loadMeta(ctx).put(
                w.id,
                JSONObject().put("v", w.version).put("bytes", bytes).put("entry", entry).put("lp", lp)
            )
            saveMeta(ctx)
        }
        cleanup(ctx)
        enforceCap(ctx, wanted.capMb * MB, w.id)
        notifyChanged()
        return R.OK
    }

    private const val DL_OK = 0
    private const val DL_NET = 1
    private const val DL_PAUSED = 2
    private const val DL_BAD = 3

    /** https only (also after redirects), resumes from the .part file with HTTP Range. */
    private fun download(w: WantedPack, part: File, maxBytes: Long, stopped: () -> Boolean): Int {
        var existing = if (part.exists()) part.length() else 0L
        if (existing > w.size) {
            part.delete()
            existing = 0L
        }
        if (existing == w.size) return DL_OK
        var conn: HttpURLConnection? = null
        try {
            var url = URL(w.url)
            var hops = 0
            while (true) {
                if (!url.protocol.equals("https", ignoreCase = true)) return DL_BAD
                val c = url.openConnection() as HttpURLConnection
                c.instanceFollowRedirects = false
                c.connectTimeout = 15000
                c.readTimeout = 20000
                c.setRequestProperty("Accept-Encoding", "identity")
                if (existing > 0) c.setRequestProperty("Range", "bytes=$existing-")
                val code = c.responseCode
                if (code in 301..308 && code != 304) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc == null || ++hops > 5) return DL_BAD
                    url = URL(url, loc)
                    continue
                }
                conn = c
                break
            }
            val c = conn!!
            val append: Boolean
            when (val code = c.responseCode) {
                206 -> append = true
                200 -> {
                    append = false // server ignored Range: start again from zero
                    existing = 0L
                }
                416 -> {
                    part.delete()
                    return DL_NET
                }
                else -> return if (code >= 500 || code == 429 || code == 408) DL_NET else DL_BAD
            }
            var total = existing
            c.inputStream.use { ins ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        if (stopped() || gameOpen) return DL_PAUSED
                        val n = ins.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        if (total > maxBytes || total > w.size) {
                            part.delete()
                            return DL_BAD
                        }
                    }
                }
            }
            return if (total == w.size) DL_OK else DL_NET
        } catch (e: Exception) {
            return DL_NET
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { }
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Unzips into a work folder. Refuses: ../ paths and absolute paths (zip-slip), too many files,
     * too much data after unzipping (zip bomb; real bytes are counted, headers are not trusted),
     * and any program code (.dex / .so / .jar / .apk).
     * @return null if fine, otherwise the reason
     */
    private fun unzipSafe(zip: File, dest: File): String? {
        val root = dest.canonicalFile
        root.mkdirs()
        val rootPath = root.path + File.separator
        var count = 0
        var total = 0L
        try {
            ZipFile(zip).use { zf ->
                val en = zf.entries()
                while (en.hasMoreElements()) {
                    val e = en.nextElement()
                    if (++count > MAX_ENTRIES) return "too many files"
                    val name = e.name
                    if (name.startsWith("__MACOSX/")) continue
                    if (name.startsWith("/") || name.contains('\\') || name.contains('\u0000') ||
                        name.split('/').any { it == ".." }
                    ) return "bad path"
                    val out = File(root, name).canonicalFile
                    if (out.path != root.path && !out.path.startsWith(rootPath)) return "zip-slip"
                    if (e.isDirectory) {
                        out.mkdirs()
                        continue
                    }
                    val lower = name.lowercase()
                    if (BLOCKED_EXT.any { lower.endsWith(it) }) return "code file not allowed"
                    out.parentFile?.mkdirs()
                    zf.getInputStream(e).use { ins ->
                        FileOutputStream(out).use { os ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = ins.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > MAX_UNZIP_BYTES) return "too big after unzip"
                                os.write(buf, 0, n)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            return "unreadable zip"
        }
        return null
    }

    /** manifest.json must exist and its id must match games.json. @return the entry file or null */
    private fun checkManifest(dir: File, rawId: String): String? {
        val mf = File(dir, "manifest.json")
        if (!mf.isFile) return null
        val o = try { JSONObject(mf.readText()) } catch (e: Exception) { return null }
        if (o.optString("id") != rawId) return null
        val entry = o.optString("entry", "index.html").ifEmpty { "index.html" }
        if (entry.startsWith("/") || entry.contains("..") || entry.contains('\\')) return null
        return try {
            val base = dir.canonicalFile
            val ef = File(base, entry).canonicalFile
            if (ef.isFile && ef.path.startsWith(base.path + File.separator)) entry else null
        } catch (e: Exception) {
            null
        }
    }

    private fun dirSize(d: File): Long {
        var s = 0L
        d.walkTopDown().forEach { if (it.isFile) s += it.length() }
        return s
    }

    // ---------------------------------------------------------------- total size limit (LRU)
    /** Makes room for [w]: removes the least recently played packs that were played BEFORE this one. */
    private fun makeRoom(ctx: Context, w: WantedPack, capBytes: Long): Boolean {
        while (true) {
            val total = installedTotal(ctx) - bytesOf(ctx, w.id)
            if (total + w.size <= capBytes) return true
            val victim = installedIds(ctx)
                .filter { it != w.id && lpOf(ctx, it) < w.lp }
                .minByOrNull { lpOf(ctx, it) } ?: return false
            remove(ctx, victim)
            notifyChanged()
        }
    }

    /** after an install the real unzipped sizes are known: stay under the limit */
    private fun enforceCap(ctx: Context, capBytes: Long, keepId: String) {
        while (installedTotal(ctx) > capBytes) {
            val victim = installedIds(ctx).filter { it != keepId }.minByOrNull { lpOf(ctx, it) } ?: return
            remove(ctx, victim)
            notifyChanged()
        }
    }
}

/** Runs even when the app is closed. One pack at a time; Wi-Fi only (see PackManager.enqueue). */
class PackWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            if (PackManager.runQueue(applicationContext) { isStopped }) Result.success() else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
