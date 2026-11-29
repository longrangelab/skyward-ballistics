package com.longrange.dragcurve.web

import com.longrange.dragcurve.exchange.FormatRegistry
import com.longrange.dragcurve.store.JsonProfileStore
import com.longrange.dragcurve.store.SafetySnapshots
import java.io.File

object WebStores {
    val storeDir = File("/data/calc")
    val snapshotDir = File("/data/snapshots")

    lateinit var store: JsonProfileStore
        private set
    lateinit var snapshots: SafetySnapshots
        private set

    var onDataChanged: () -> Unit = {}

    const val COALESCE_MS = 60_000L
    private const val DAY_MS = 24L * 3600 * 1000

    fun load(done: (String?) -> Unit) {
        WebFs.onChange = { _, _, _ -> }
        Browser.loadAll { json ->
            if (json.startsWith("ERROR:")) { done("This browser won't let the app keep data (${json.removePrefix("ERROR:")}). Private Browsing keeps nothing; open the page in a normal tab."); return@loadAll }
            try {
                val arr = org.json.JSONArray(json)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    WebFs.restore(o.getString("p"), java.util.Base64.getDecoder().decode(o.getString("d")), o.optLong("t"))
                }
            } catch (e: Exception) {
                done("The saved data couldn't be read: ${e.message}")
                return@loadAll
            }
            WebFs.onChange = { path, bytes, t -> if (bytes == null) Browser.remove(path) else Browser.put(path, bytes, t) }
            storeDir.mkdirs()
            snapshotDir.mkdirs()
            open()
            done(null)
        }
    }

    private fun open() {
        val s = JsonProfileStore(storeDir)
        FormatRegistry.libraryBullets = { s.libraryBullets() }
        snapshots = SafetySnapshots(storeDir, snapshotDir)
        s.safetyHook = { reason -> snapshots.take(reason, skipIfNewerThanMs = COALESCE_MS) }
        s.onDataChanged = { onDataChanged() }
        store = s
        dailyCopyIfDue()
    }

    private var checkedAt = 0L

    fun dailyCopyIfDue() {
        val now = nowMs()
        if (now - checkedAt < 3_600_000L) return
        checkedAt = now
        runCatching {
            val last = snapshots.latest()
            if (last == null || now - last.takenAt >= DAY_MS) store.safetySnapshot("Daily copy")
        }
    }

    fun restore(id: String) {
        val content = snapshots.read(id)
        snapshots.take("Before restoring an earlier copy")
        store.restoreFrom(content.libs, content.library, content.settings)
    }
}

fun nowMs(): Long = jsNow().toLong()
