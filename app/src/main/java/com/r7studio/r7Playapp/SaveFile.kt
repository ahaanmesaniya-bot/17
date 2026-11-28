package com.r7studio.r7Playapp

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * filesDir/r7save.json = a copy of everything the user would be sad to lose:
 * settings, favorites, recent, play counts, auto-download switch and a copy of the games' localStorage.
 * It lives ONLY on the phone (and in the phone's own Android Auto Backup). Nothing is sent to our servers.
 *
 * SharedPreferences stay the main store; this file is the safety copy. It is written atomically
 * (temp file, then rename) and the previous good copy is kept as r7save.json.bak.
 */
object SaveFile {
    const val SCHEMA = 2
    private const val NAME = "r7save.json"

    /** JSON text of the localStorage backup (served to the hidden restore page). */
    @Volatile var lsText: String = ""

    private fun main(ctx: Context) = File(ctx.filesDir, NAME)
    private fun bak(ctx: Context) = File(ctx.filesDir, "$NAME.bak")

    /** Writes text to a file so that a crash in the middle can never leave a half-written file behind. */
    fun writeAtomic(target: File, text: String) {
        val tmp = File(target.path + ".tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
            try { out.fd.sync() } catch (e: Exception) { }
        }
        if (!tmp.renameTo(target)) {
            // some file systems refuse to rename over an existing file
            target.delete()
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw java.io.IOException("rename failed")
            }
        }
    }

    @Synchronized
    fun write(ctx: Context, state: JSONObject, ls: JSONObject) {
        try {
            val root = JSONObject()
            root.put("schemaVersion", SCHEMA)
            root.put("state", state)
            root.put("ls", ls)
            val f = main(ctx)
            // keep the last good copy
            if (f.exists() && parse(f) != null) {
                try { f.copyTo(bak(ctx), overwrite = true) } catch (e: Exception) { }
            }
            writeAtomic(f, root.toString())
        } catch (e: Exception) {
            // never crash the app because of the save file
        }
    }

    private fun parse(f: File): JSONObject? {
        return try {
            if (!f.exists() || f.length() == 0L) return null
            migrate(JSONObject(f.readText(Charsets.UTF_8)))
        } catch (e: Exception) {
            null
        }
    }

    /** Old / unknown layouts are turned into the current one. Never throws. */
    private fun migrate(o: JSONObject): JSONObject {
        var v = o.optInt("schemaVersion", 0)
        var cur = o
        if (v < 2) {
            // version 0/1: the file was just the flat state (theme, lang, fav ...)
            if (!cur.has("state")) {
                val wrapped = JSONObject()
                wrapped.put("state", cur)
                wrapped.put("ls", JSONObject())
                cur = wrapped
            }
            cur.put("schemaVersion", 2)
            v = 2
        }
        if (cur.optJSONObject("state") == null) cur.put("state", JSONObject())
        if (cur.optJSONObject("ls") == null) cur.put("ls", JSONObject())
        return cur
    }

    /** The saved copy, or null. A broken main file falls back to the previous good copy. */
    fun read(ctx: Context): JSONObject? {
        return parse(main(ctx)) ?: parse(bak(ctx))
    }
}
