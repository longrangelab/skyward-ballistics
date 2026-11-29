package com.longrange.dragcurve.web.screens.gear

import com.longrange.dragcurve.exchange.ComponentLibrary
import com.longrange.dragcurve.exchange.EpCatalog
import com.longrange.dragcurve.exchange.LibraryIngest
import com.longrange.dragcurve.model.ImportReport
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.nowMs

object ComponentLibraryUi {
    private const val P = "component_library."
    private const val K_OFFERED = P + "offered"
    private const val K_AUTO = P + "autoUpdate"
    private const val K_CHECKED = P + "checkedAt"
    private const val K_UPDATED = P + "updatedAt"
    private const val K_HASH = P + "hash"
    private const val K_ERROR = P + "lastError"

    private var busy = false
    private var checkedThisRun = false

    data class Status(
        val installed: Boolean, val bullets: Int, val catalog: EpCatalog, val autoUpdate: Boolean,
        val checkedAt: Long, val updatedAt: Long, val lastError: String,
    ) {
        val counts: String get() = ComponentLibrary.counts(bullets, catalog)
    }

    fun status(): Status {
        val store = AppState.store
        val n = store.libraryBullets().count { it.collection == ComponentLibrary.COLLECTION && it.replacedBy.isEmpty() }
        return Status(n > 0, n, EpCatalog.fromJson(store.componentCatalog()), GearPrefs.bool(K_AUTO),
            GearPrefs.long(K_CHECKED), GearPrefs.long(K_UPDATED), GearPrefs.get(K_ERROR).orEmpty())
    }

    fun setAutoUpdate(on: Boolean) = GearPrefs.set(K_AUTO, on.toString())

    fun offerPending(): Boolean {
        if (GearPrefs.bool(K_OFFERED)) return false
        val s = status()
        return !s.installed || s.catalog.isEmpty
    }

    fun offer(onDone: () -> Unit = {}) {
        GearPrefs.set(K_OFFERED, "true")
        AppState.show(Dialog.Confirm("Download the component library?",
            "A free library from Empirical Precision, to get you started:\n\n" +
                "•  about 1,100 bullets with their G7 BCs, some with measured drag curves\n" +
                "•  powders, primers, case makers and cartridge names for your reloading recipes\n\n" +
                "It is about 1 MB, downloaded from empiricalprecision.com. Nothing about you is sent. " +
                "Skyward then checks for a newer copy about once a week; ammo you have set up never changes without you.\n\n" +
                "You can download it later, turn updates off or remove it under More → Libraries.",
            yes = "Download", no = "Not now", onNo = onDone) {
            setAutoUpdate(true)
            download(onDone)
        })
    }

    fun download(onDone: () -> Unit = {}) {
        if (busy) { AppState.toast("The component library is already downloading."); onDone(); return }
        busy = true
        AppState.toast("Downloading the component library…")
        update(force = false) { result ->
            busy = false
            result.onSuccess { o ->
                val rep = o.report
                AppState.alert(if (rep == null) "Component library is up to date" else "Component library ready",
                    o.counts + "." + if (rep == null) "\n\nThere is no newer copy yet." else "\n\n" + ReportText.long(rep) +
                        "\n\nThe bullets are listed as \"${ComponentLibrary.COLLECTION}\" beside your other libraries, and the powders, " +
                        "primers, cases and cartridges are in the reloading recipe of your ammo.", onOk = onDone)
            }.onFailure { e ->
                GearPrefs.set(K_ERROR, e.message ?: e::class.simpleName ?: "Error")
                AppState.alert("Couldn't download the component library",
                    (e.message ?: e.toString()) + "\n\nCheck the internet connection and try again under More → Libraries.", onOk = onDone)
            }
        }
    }

    fun checkIfDue() {
        if (!GearPrefs.bool(K_AUTO) || !ComponentLibrary.due(GearPrefs.long(K_CHECKED), nowMs())) return
        if (!status().installed || checkedThisRun || busy) return
        checkedThisRun = true
        busy = true
        update(force = false) { r ->
            busy = false
            r.onFailure { e -> GearPrefs.set(K_ERROR, e.message ?: e::class.simpleName ?: "Error"); GearPrefs.set(K_CHECKED, nowMs().toString()) }
        }
    }

    class Outcome(val report: ImportReport?, val counts: String)

    private fun update(force: Boolean, done: (Result<Outcome>) -> Unit) {
        val have = status()
        val fresh = force || !have.installed || have.catalog.isEmpty
        Browser.fetch(ComponentLibrary.URL) { bytes, etagOrError, _ ->
            val r = runCatching {
                if (bytes == null) throw IllegalStateException(etagOrError)
                val now = nowMs()
                val text = LibraryIngest.decode(bytes)
                val hash = ComponentLibrary.hash(text)
                if (!fresh && hash == GearPrefs.get(K_HASH)) {
                    GearPrefs.set(K_CHECKED, now.toString()); GearPrefs.set(K_ERROR, null)
                    Outcome(null, have.counts)
                } else {
                    val parsed = ComponentLibrary.parse(text)
                    val rep = ComponentLibrary.apply(AppState.store, parsed)
                    GearPrefs.set(K_CHECKED, now.toString()); GearPrefs.set(K_UPDATED, now.toString())
                    GearPrefs.set(K_HASH, hash); GearPrefs.set(K_ERROR, null)
                    AppState.changed()
                    Outcome(rep, parsed.counts)
                }
            }
            done(r)
        }
    }

    fun remove(): Boolean {
        if (!ComponentLibrary.remove(AppState.store)) return false
        listOf(K_HASH, K_UPDATED, K_ERROR).forEach { GearPrefs.set(it, null) }
        setAutoUpdate(false)
        AppState.changed()
        return true
    }
}
