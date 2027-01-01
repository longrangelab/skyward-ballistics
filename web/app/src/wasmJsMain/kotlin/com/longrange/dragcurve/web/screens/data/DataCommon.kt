package com.longrange.dragcurve.web.screens.data

import com.longrange.dragcurve.exchange.ComponentLibrary
import com.longrange.dragcurve.exchange.EmpiricalLink
import com.longrange.dragcurve.exchange.EpCatalog
import com.longrange.dragcurve.exchange.FormatRegistry
import com.longrange.dragcurve.exchange.ImportResult
import com.longrange.dragcurve.exchange.LibraryIngest
import com.longrange.dragcurve.exchange.Parts
import com.longrange.dragcurve.exchange.ProfileBrowser
import com.longrange.dragcurve.exchange.SharedIntake
import com.longrange.dragcurve.exchange.SkywardFormat
import com.longrange.dragcurve.model.ImportReport
import com.longrange.dragcurve.model.Libraries
import com.longrange.dragcurve.model.LibraryFormat
import com.longrange.dragcurve.model.LibraryKind
import com.longrange.dragcurve.model.ProfileSource
import com.longrange.dragcurve.store.newId
import com.longrange.dragcurve.sync.SharedFileAccess
import com.longrange.dragcurve.sync.SharedFileSync
import com.longrange.dragcurve.web.AppState
import com.longrange.dragcurve.web.Browser
import com.longrange.dragcurve.web.Dialog
import com.longrange.dragcurve.web.Intake
import com.longrange.dragcurve.web.PickedFile
import com.longrange.dragcurve.web.Route
import com.longrange.dragcurve.web.ScreenId
import com.longrange.dragcurve.web.nowMs
import java.io.File
import java.io.FileNotFoundException
import org.json.JSONObject

internal object DataPrefs {
    private val file = File("/data/web/data-screens.json")
    private var cache: JSONObject? = null

    private fun obj(): JSONObject = cache ?: (runCatching { JSONObject(file.readText()) }.getOrNull() ?: JSONObject()).also { cache = it }

    fun str(k: String): String? = obj().optString(k, "").ifEmpty { null }
    fun long(k: String): Long = obj().optLong(k, 0L)
    fun bool(k: String, def: Boolean): Boolean = obj().optBoolean(k, def)

    fun edit(block: JSONObject.() -> Unit) {
        val o = obj()
        o.block()
        file.parentFile?.mkdirs()
        file.writeText(o.toString())
    }
}

internal object RouteState {
    private val map = HashMap<Route, Any>()

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> of(route: Route, make: () -> T): T {
        val live = AppState.stack.toSet()
        map.keys.retainAll { it in live || it === route }
        return map.getOrPut(route, make) as T
    }
}

internal object ReportText {
    fun short(r: ImportReport): String =
        if (r.summary.isNotBlank()) r.summary else "${r.added} added, ${r.updated} updated" +
            (if (r.renamed > 0) ", ${r.renamed} renamed" else "") +
            (if (r.skipped > 0) ", ${r.skipped} skipped" else "")

    fun long(r: ImportReport): String = buildString {
        append(short(r))
        if (r.messages.isNotEmpty()) { append("\n\n"); r.messages.forEach { append("• ").append(it).append('\n') } }
    }
}

internal fun ago(t: Long): String {
    if (t == 0L) return "never"
    val d = nowMs() - t
    val min = d / 60_000L
    return when {
        d < 0 -> Browser.localTime(t)
        min < 1 -> "just now"
        min < 60 -> if (min == 1L) "1 minute ago" else "$min minutes ago"
        min < 24 * 60 -> (min / 60).let { if (it == 1L) "1 hour ago" else "$it hours ago" }
        min < 7 * 24 * 60 -> (min / (24 * 60)).let { if (it == 1L) "yesterday" else "$it days ago" }
        else -> Browser.localDate(t)
    }
}

private fun civil(ms: Long): Triple<Int, Int, Int> {
    fun floorDiv(a: Long, b: Long): Long { val q = a / b; return if (a % b != 0L && (a xor b) < 0) q - 1 else q }
    val local = ms + Browser.tzOffsetMinutes(ms) * 60_000L
    val z = floorDiv(local, 86_400_000L) + 719468
    val era = floorDiv(z, 146097L)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    var y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    if (m <= 2) y++
    return Triple(y.toInt(), m.toInt(), d.toInt())
}

private fun two(n: Int) = n.toString().padStart(2, '0')

internal fun dayStamp(): String = civil(nowMs()).let { (y, m, d) -> "$y${two(m)}${two(d)}" }

internal fun isoDay(): String = civil(nowMs()).let { (y, m, d) -> "$y-${two(m)}-${two(d)}" }

internal fun reportSave(result: String, name: String, failTitle: String = "Export failed", onSaved: () -> Unit = {}) {
    when {
        result == "shared" -> { AppState.toast("Exported $name"); onSaved() }
        result == "downloaded" -> { AppState.toast("Downloaded $name", long = true); onSaved() }
        result.startsWith("error:") -> AppState.alert(failTitle, result.removePrefix("error:").trim().ifEmpty { "The file couldn't be saved." })
    }
}

internal fun show(d: Dialog) = AppState.show(d)

internal object DataFiles {
    val root = File("/data")
    private val dir = File("/data/databases")
    val empiricalCopy = File(dir, "empirical-link.json")

    fun readSource(src: ProfileSource): String {
        val f = fileOf(src.uri) ?: throw FileNotFoundException(src.uri)
        if (!f.isFile) throw FileNotFoundException(src.uri)
        return LibraryIngest.decode(f.readBytes())
    }

    fun fileOf(uri: String): File? = when {
        uri.startsWith("file://") -> File(uri.removePrefix("file://"))
        uri.startsWith("/") -> File(uri)
        else -> null
    }

    fun reachable(src: ProfileSource): Boolean = fileOf(src.uri)?.isFile == true

    fun explain(e: Throwable): String = when (e) {
        is FileNotFoundException -> "can't open it: the copy kept in this browser is gone. Add the file again"
        is IllegalArgumentException -> e.message ?: "not a database file"
        else -> "can't open it (${e.message ?: e::class.simpleName}). Add the file again"
    }

    fun link(file: PickedFile): ProfileSource {
        if (file.bytes.size > SharedIntake.MAX_BYTES) throw IllegalArgumentException("That file is larger than ${SharedIntake.MAX_BYTES / (1024 * 1024)} MB.")
        val text = LibraryIngest.decode(file.bytes)
        val reader = ProfileBrowser.readerFor(text)
        val copy = File(dir, EmpiricalLink.hash(text).take(20) + ".json")
        dir.mkdirs()
        copy.writeText(text)
        val name = file.name.substringBeforeLast('.').ifBlank { reader.formatName }
        val src = ProfileBrowser.add(AppState.store, copy.path, name)
        AppState.changed()
        return src
    }

    fun unlink(source: ProfileSource) {
        val store = AppState.store
        if (source.id == SharedIntake.SHARED_EP_ID) { SharedIntake.remove(store, root); AppState.changed(); return }
        if (source.id == ProfileBrowser.LINKED_EP_ID) { EmpiricalWeb.unlink(); return }
        ProfileBrowser.remove(store, source.id)
        if (store.empiricalLink() != source.uri && store.profileSources().none { it.uri == source.uri }) fileOf(source.uri)?.delete()
        AppState.changed()
    }

    fun openShared(sourceId: String) {
        val s = AppState.store
        val current = s.selection().first?.takeIf { id -> s.rifles().any { it.id == id } }
        AppState.open(ScreenId.PROFILE_BROWSER, "kind" to (if (current == null) "1" else "0"), "rifle" to current, "shared" to sourceId)
    }
}

internal const val WEB_EP_HELP = "In Empirical Precision: Custom Data → Back Up and Move → Prepare Backup → Share Backup → Save to Files. " +
    "Then choose that file here with Add a database…"

internal object PendingParts {
    var file: ImportResult? = null
    var name: String = ""
}

internal object FileFlows {
    val formats: List<LibraryFormat> get() = FormatRegistry.all

    fun export(kind: LibraryKind, library: Boolean = false) {
        val fmts = formats.filter { kind in it.exportKinds }
        when {
            fmts.isEmpty() -> AppState.alert("Export", "No export format is available for this yet.")
            fmts.size == 1 -> startExport(kind, fmts[0], library)
            else -> AppState.choose("Format", fmts.map { it.displayName }) { i -> startExport(kind, fmts[i], library) }
        }
    }

    fun exportText(kind: LibraryKind, fmt: LibraryFormat, library: Boolean): String {
        val s = AppState.store
        val libs = when {
            library -> Libraries(bullets = s.libraryBullets())
            kind == LibraryKind.MASTER && fmt.id == SkywardFormat.id -> Parts.everything(s)
            else -> s.snapshot()
        }
        return fmt.export(kind, libs) { id -> s.bullet(id) }
    }

    fun fileName(kind: LibraryKind, fmt: LibraryFormat, library: Boolean): String {
        val what = when (kind) {
            LibraryKind.RIFLES -> "firearms"; LibraryKind.LOADS -> "ammo"
            LibraryKind.BULLETS -> if (library) "bullet-library" else "bullets"; LibraryKind.MASTER -> "master"
        }
        val prefix = if (fmt.id == SkywardFormat.id) "skyward" else fmt.id
        return "$prefix-$what-${dayStamp()}.${fmt.fileExtension}"
    }

    private fun startExport(kind: LibraryKind, fmt: LibraryFormat, library: Boolean) {
        val text = try { exportText(kind, fmt, library) } catch (e: Exception) { AppState.alert("Export failed", e.message ?: e.toString()); return }
        val name = fileName(kind, fmt, library)
        Browser.saveText(name, text, fmt.mimeType) { r -> reportSave(r, name) }
    }

    fun importFiles() = Browser.openFile("") { f -> if (f != null) readImport(f) }

    fun readImport(f: PickedFile) {
        AppState.busy("Reading the file…") {
            val p = try {
                if (f.bytes.size > LibraryIngest.MAX_BYTES) throw IllegalArgumentException("That file is larger than ${LibraryIngest.MAX_BYTES / (1024 * 1024)} MB.")
                LibraryIngest.prepare(f.bytes, f.name)
            } catch (e: Exception) {
                AppState.alert("Can't import", e.message ?: e.toString()); return@busy
            }
            confirmImport(p)
        }
    }

    fun confirmImport(p: LibraryIngest.Prepared) {
        p.items.singleOrNull()?.takeIf { p.skipped.isEmpty() }?.let { item ->
            PendingParts.file = item.result; PendingParts.name = item.name
            Intake.file = null
            AppState.open(ScreenId.PARTS, "import" to "true")
            return
        }
        val what = p.formatNames.singleOrNull() ?: "${p.items.size} files"
        val files = if (p.items.size > 1) "${p.items.size} files. " else ""
        val origin = p.items.flatMap { it.result.libs.bullets }.mapNotNull { it.provenance?.license?.takeIf { l -> l.isNotBlank() } }.distinct()
        AppState.confirm("Import $what?", files + "${p.rifles} firearms, ${p.loads} ammo, ${p.bullets} bullets." +
            (if (p.skipped.isNotEmpty()) "\n\n${p.skipped.size} file(s) could not be read and will be left out." else "") +
            (if (origin.isNotEmpty()) "\n\nLicence / terms: " + origin.joinToString("; ") else ""), "Import") {
            AppState.busy("Importing…") {
                try {
                    val rep = LibraryIngest.commit(AppState.store, p)
                    AppState.changed()
                    AppState.alert("Import finished", ReportText.long(rep))
                } catch (e: Exception) { AppState.changed(); AppState.alert("Import failed", e.message ?: e.toString()) }
            }
        }
    }

    fun importBulletLibrary() = Browser.openFile(".json,.txt") { f ->
        if (f == null) return@openFile
        AppState.busy("Importing the bullet library…") {
            try {
                val libs = SkywardFormat.import(LibraryIngest.decode(f.bytes))
                if (libs.bullets.isEmpty()) throw IllegalArgumentException("This file has no bullets.")
                val rep = AppState.store.importBulletLibrary(Libraries(bullets = libs.bullets))
                AppState.changed()
                val total = AppState.store.libraryBullets().size
                AppState.alert("Bullet library imported", "$total bullets in the library.\n\n" + ReportText.long(rep))
            } catch (e: Exception) {
                AppState.changed()
                AppState.alert("Couldn't import the bullet library", e.message ?: e.toString())
            }
        }
    }

    fun askUrl() = AppState.input(
        "Download a bullet or drag file", "Web address", "", ok = "Download",
        note = "Type the address of a file you are allowed to use: a bullet library, a table (.csv), a drag file (.drg) or a .zip of them. Only that file is fetched; nothing of yours is sent.",
    ) { typed ->
        val url = try { LibraryIngest.checkUrl(typed) } catch (e: IllegalArgumentException) { AppState.alert("Can't download", e.message ?: "That is not a web address."); return@input }
        val busy = Dialog.Busy("Downloading…")
        AppState.show(busy)
        Browser.fetch(url) { bytes, err, _ ->
            AppState.dismiss(busy)
            if (bytes == null) { AppState.alert("Can't download", err); return@fetch }
            if (bytes.size > LibraryIngest.MAX_BYTES) { AppState.alert("Can't download", "That file is larger than ${LibraryIngest.MAX_BYTES / (1024 * 1024)} MB."); return@fetch }
            val name = url.substringAfterLast('/').substringBefore('?').ifEmpty { "download" }
            val p = try { LibraryIngest.prepare(bytes, name, url, isoDay()) } catch (e: Exception) { AppState.alert("Can't download", e.message ?: e.toString()); return@fetch }
            confirmImport(p)
        }
    }

    fun removeCollection(name: String, count: Int) =
        AppState.confirm("Remove \"$name\"?", "Its $count bullets are removed. Everything else stays. You can import it again later, and a safety copy is kept.", "Remove", danger = true) {
            if (!AppState.store.removeLibraryCollection(name))
                AppState.alert("Library in use", "Some ammo uses a bullet from \"$name\". Change or delete that ammo (or copy the bullet to My bullets and pick the copy) first.")
            AppState.changed()
        }

    fun removeMainLibrary() =
        AppState.confirm("Remove the bullet library?", "Your firearms, ammo and own bullets stay. You can import the library again later, and a safety copy is kept.", "Remove", danger = true) {
            if (!AppState.store.removeLibraryCollection(""))
                AppState.alert("Library in use", "Some ammo uses a library bullet. Change or delete that ammo (or copy the bullet to My bullets and pick the copy) before removing the library.")
            AppState.changed()
        }
}

internal object EmpiricalWeb {
    private const val K_TIME = "epTime"
    private const val K_RESULT = "epResult"
    private const val K_NAME = "epName"

    fun linked(): String? = AppState.store.empiricalLink()
    fun lastRefresh(): Long = DataPrefs.long(K_TIME)
    fun lastResult(): String? = DataPrefs.str(K_RESULT)
    fun fileName(): String = DataPrefs.str(K_NAME) ?: "Empirical Precision backup"

    fun pickAndLink() = Browser.openFile("") { f -> if (f != null) link(f) }

    fun link(f: PickedFile) {
        AppState.busy("Reading the backup…") {
            when (val got = SharedIntake.sniff(f.bytes, f.name)) {
                is SharedIntake.Received.EmpiricalBackup -> {
                    DataFiles.empiricalCopy.parentFile?.mkdirs()
                    DataFiles.empiricalCopy.writeText(got.text)
                    val s = AppState.store
                    if (s.empiricalLink() != DataFiles.empiricalCopy.path) { s.saveEmpiricalLink(DataFiles.empiricalCopy.path); s.saveEmpiricalLastHash(null) }
                    DataPrefs.edit { put(K_NAME, f.name) }
                    refresh(got.text, force = true)
                }
                is SharedIntake.Received.Library -> AppState.alert("Can't link that file", "This is not an Empirical Precision backup. To bring in its records, use Import files… on Backup & sync.")
                is SharedIntake.Received.Refused -> AppState.alert("Can't link that file", got.message)
            }
        }
    }

    fun refresh(text: String, force: Boolean) {
        val store = AppState.store
        try {
            if (!force && store.empiricalLastHash() == EmpiricalLink.hash(text)) return
            store.safetySnapshot("Before Empirical refresh")
            val (libs, report) = EmpiricalLink.refresh(text, store.snapshot(), { id -> store.bullet(id) }, store.libraryBullets())
            store.replaceAll(libs)
            store.saveEmpiricalLastHash(EmpiricalLink.hash(text))
            rememberCatalog(text)
            DataPrefs.edit { put(K_TIME, nowMs()); put(K_RESULT, ReportText.short(report)) }
            AppState.changed()
            AppState.alert("Empirical refresh", ReportText.long(report))
        } catch (e: Exception) {
            DataPrefs.edit { put(K_TIME, nowMs()); put(K_RESULT, "Failed: ${e.message ?: e::class.simpleName}") }
            AppState.changed()
            AppState.alert("Empirical refresh failed", e.message ?: e.toString())
        }
    }

    private fun rememberCatalog(text: String) {
        runCatching {
            val store = AppState.store
            store.saveEmpiricalCatalog(EpCatalog.fromJson(store.empiricalCatalog()).plus(EmpiricalLink.catalog(text)).toJson())
        }
    }

    fun unlink() {
        val s = AppState.store
        val link = s.empiricalLink()
        s.saveEmpiricalLink(null)
        s.saveEmpiricalLastHash(null)
        if (link != null && s.profileSources().none { it.uri == link }) DataFiles.fileOf(link)?.delete()
        DataPrefs.edit { remove(K_TIME); remove(K_RESULT); remove(K_NAME) }
        AppState.changed()
    }

    fun manage() {
        show(Dialog.Confirm(
            ProfileBrowser.LINKED_EP_NAME,
            "Skyward keeps a copy of the backup you picked, in this browser. To bring in what changed in Empirical, prepare a new backup there, " +
                "save it to Files, and pick it with Refresh: the firearms and ammo from it here are updated. Profiles from it show an \"Empirical\" tag.",
            yes = "Refresh from a newer backup…", no = "Cancel", neutral = "Unlink", onNeutral = { unlink() },
        ) { pickAndLink() })
    }
}

internal object ComponentWeb {
    private const val K_AUTO = "clAuto"
    private const val K_CHECKED = "clChecked"
    private const val K_UPDATED = "clUpdated"
    private const val K_HASH = "clHash"
    private const val K_ERROR = "clError"
    private var busy = false
    private var checkedThisRun = false

    data class Status(val installed: Boolean, val bullets: Int, val catalog: EpCatalog, val autoUpdate: Boolean,
                      val checkedAt: Long, val updatedAt: Long, val lastError: String, val factoryAmmo: Int = 0) {
        val counts: String get() = ComponentLibrary.counts(bullets, catalog) +
            if (factoryAmmo > 0) " · $factoryAmmo factory ammo" else ""
    }

    fun status(): Status {
        val store = AppState.store
        val lib = store.libraryBullets().filter { it.replacedBy.isEmpty() }
        val n = lib.count { it.collection == ComponentLibrary.COLLECTION }
        return Status(n > 0, n, EpCatalog.fromJson(store.componentCatalog()), DataPrefs.bool(K_AUTO, false),
            DataPrefs.long(K_CHECKED), DataPrefs.long(K_UPDATED), DataPrefs.str(K_ERROR).orEmpty(),
            lib.count { it.collection == com.longrange.dragcurve.exchange.FactoryAmmo.COLLECTION })
    }

    fun setAutoUpdate(on: Boolean) { DataPrefs.edit { put(K_AUTO, on) }; AppState.changed() }

    fun download() {
        if (busy) { AppState.toast("The component library is already downloading."); return }
        busy = true
        AppState.toast("Downloading the component library…")
        val d = Dialog.Busy("Downloading the component library…")
        AppState.show(d)
        fetch { r ->
            AppState.dismiss(d)
            r.onSuccess { (rep, counts) ->
                AppState.alert(if (rep == null) "Component library is up to date" else "Component library ready",
                    "$counts." + if (rep == null) "\n\nThere is no newer copy yet." else "\n\n" + ReportText.long(rep) +
                        "\n\nThe bullets are listed as \"${ComponentLibrary.COLLECTION}\" beside your other libraries, and the powders, " +
                        "primers, cases and cartridges are in the reloading recipe of your ammo.")
            }.onFailure { e ->
                DataPrefs.edit { put(K_ERROR, e.message ?: e::class.simpleName ?: "Error") }
                AppState.changed()
                AppState.alert("Couldn't download the component library",
                    (e.message ?: e.toString()) + "\n\nCheck the internet connection and try again under More → Libraries.")
            }
        }
    }

    fun checkIfDue() {
        if (busy || checkedThisRun || !DataPrefs.bool(K_AUTO, false) || !ComponentLibrary.due(DataPrefs.long(K_CHECKED), nowMs())) return
        if (!status().installed) return
        checkedThisRun = true
        busy = true
        fetch { r ->
            r.onFailure { e -> DataPrefs.edit { put(K_ERROR, e.message ?: "Error"); put(K_CHECKED, nowMs()) }; AppState.changed() }
        }
    }

    /** Factory ammo is small, so it is fetched whole on every check; a failure there leaves the component library alone. */
    private fun fetchFactoryAmmo(pages: List<com.longrange.dragcurve.exchange.FactoryAmmo.Page> = emptyList(), done: (ImportReport?) -> Unit) {
        val fa = com.longrange.dragcurve.exchange.FactoryAmmo
        val next = fa.nextOffset(pages)
        if (next == null) {
            val rep = runCatching { fa.apply(AppState.store, fa.combine(pages)) }
            done(rep.fold({ r -> r.takeIf { it.added + it.updated + it.renamed + it.deleted > 0 } },
                { e -> ImportReport(0, 0, 0, 0, listOf("Factory ammo couldn't be read this time: ${e.message}")) }))
            return
        }
        Browser.fetch(fa.pageUrl(next)) { bytes, err, _ ->
            val page = runCatching { fa.parsePage(LibraryIngest.decode(bytes ?: throw IllegalStateException(err)), pages.sumOf { it.bullets.size }) }
            page.onSuccess { fetchFactoryAmmo(pages + it, done) }
                .onFailure { e -> done(ImportReport(0, 0, 0, 0, listOf("Factory ammo couldn't be downloaded this time: ${e.message}"))) }
        }
    }

    private fun merged(a: ImportReport?, b: ImportReport?): ImportReport? = when {
        a == null -> b
        b == null -> a
        else -> ImportReport(a.added + b.added, a.updated + b.updated, a.renamed + b.renamed, a.skipped + b.skipped,
            a.messages + b.messages, a.deleted + b.deleted)
    }

    private fun fetch(done: (Result<Pair<ImportReport?, String>>) -> Unit) =
        fetchMaster { r ->
            if (r.isFailure) { busy = false; AppState.changed(); done(r); return@fetchMaster }
            fetchFactoryAmmo { fa -> busy = false; AppState.changed(); done(r.map { (rep, _) -> merged(rep, fa) to status().counts }) }
        }

    private fun fetchMaster(done: (Result<Pair<ImportReport?, String>>) -> Unit) {
        Browser.fetch(ComponentLibrary.URL) { bytes, err, _ ->
            val r = runCatching {
                if (bytes == null) throw IllegalStateException(err)
                val have = status()
                val fresh = !have.installed || have.catalog.isEmpty
                val text = LibraryIngest.decode(bytes)
                val hash = ComponentLibrary.hash(text)
                val now = nowMs()
                if (!fresh && hash == DataPrefs.str(K_HASH)) {
                    DataPrefs.edit { put(K_CHECKED, now); remove(K_ERROR) }
                    null to have.counts
                } else {
                    val parsed = ComponentLibrary.parse(text)
                    val rep = ComponentLibrary.apply(AppState.store, parsed)
                    DataPrefs.edit { put(K_CHECKED, now); put(K_UPDATED, now); put(K_HASH, hash); remove(K_ERROR) }
                    rep to parsed.counts
                }
            }
            AppState.changed()
            done(r)
        }
    }

    fun remove(): Boolean {
        if (!ComponentLibrary.removeAll(AppState.store)) return false
        DataPrefs.edit { remove(K_HASH); remove(K_UPDATED); remove(K_ERROR); put(K_AUTO, false) }
        AppState.changed()
        return true
    }
}

private class MemoryFileAccess(override val name: String, val original: String?) : SharedFileAccess {
    var current: String? = original
    override fun read(): String? = current
    override fun write(text: String) { current = text }
}

internal object WebSharedSync {
    private const val K_NAME = "syncName"
    private const val K_DEVICE = "syncDevice"
    private const val K_LAST_OK = "syncLastOk"
    private const val K_RESULT = "syncResult"
    private const val K_RESULT_OK = "syncResultOk"

    data class Status(val on: Boolean, val fileName: String, val lastSyncAt: Long, val lastResult: String?, val lastOk: Boolean)

    var unsaved: Pair<String, String>? = null
        private set

    fun status(): Status {
        val name = DataPrefs.str(K_NAME)
        return Status(name != null, name.orEmpty(), DataPrefs.long(K_LAST_OK), DataPrefs.str(K_RESULT), DataPrefs.bool(K_RESULT_OK, true))
    }

    private fun deviceId(): String = DataPrefs.str(K_DEVICE) ?: newId().also { id -> DataPrefs.edit { put(K_DEVICE, id) } }

    fun turnOff() {
        unsaved = null
        DataPrefs.edit { remove(K_NAME); remove(K_LAST_OK); remove(K_RESULT); remove(K_RESULT_OK) }
        AppState.changed()
    }

    fun run(name: String, text: String?, allowDeletions: Int, allowEmptyFile: Boolean): Pair<SharedFileSync.Outcome, String?> {
        val same = DataPrefs.str(K_NAME) == name
        val access = MemoryFileAccess(name, text)
        val o = try {
            SharedFileSync.run(AppState.store, access, SharedFileSync.Options(deviceId(), if (same && text != null) DataPrefs.long(K_LAST_OK) else 0L,
                allowDeletions = allowDeletions, allowEmptyFile = allowEmptyFile))
        } catch (e: Exception) {
            SharedFileSync.Outcome.Failed("The sync didn't finish: ${e.message ?: e::class.simpleName}")
        }
        val merged = access.current?.takeIf { it != text }
        DataPrefs.edit {
            when (o) {
                is SharedFileSync.Outcome.Done -> {
                    put(K_NAME, name); put(K_LAST_OK, nowMs()); put(K_RESULT, o.text.substringBefore('\n')); put(K_RESULT_OK, true)
                }
                is SharedFileSync.Outcome.NeedsConfirmation -> { put(K_RESULT, "Waiting for you: the shared file would remove ${o.count} record(s) here. Tap Sync to see what."); put(K_RESULT_OK, false) }
                is SharedFileSync.Outcome.FileEmptied -> { put(K_RESULT, "Waiting for you: the shared file is ${if (o.missing) "missing" else "empty"}. Tap Sync to decide."); put(K_RESULT_OK, false) }
                is SharedFileSync.Outcome.Failed -> { put(K_RESULT, o.text); put(K_RESULT_OK, false) }
            }
        }
        unsaved = if (o is SharedFileSync.Outcome.Done && merged != null) name to merged else if (o is SharedFileSync.Outcome.Done) null else unsaved
        AppState.changed()
        return o to (if (o is SharedFileSync.Outcome.Done) merged else null)
    }

    fun saveMerged() {
        val (name, text) = unsaved ?: return
        Browser.saveText(name, text, com.longrange.dragcurve.sync.SyncFile.MIME) { r ->
            reportSave(r, name, failTitle = "Couldn't save the shared file") { unsaved = null; AppState.changed() }
        }
    }
}
