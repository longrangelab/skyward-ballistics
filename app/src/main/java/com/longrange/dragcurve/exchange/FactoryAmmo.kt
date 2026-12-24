package com.longrange.dragcurve.exchange

import com.longrange.dragcurve.engine.DragCheck
import com.longrange.dragcurve.model.BcPoint
import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.DragModel
import com.longrange.dragcurve.model.ImportReport
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.ProfileStore
import com.longrange.dragcurve.model.Provenance
import com.longrange.dragcurve.store.JsonCodec
import com.longrange.dragcurve.store.objects
import com.longrange.dragcurve.store.optDN
import com.longrange.dragcurve.store.optSN
import kotlin.math.abs

/**
 * Factory ammo: loads you buy rather than make, each listed as its own library "bullet" named after the ammo, so
 * picking it gives the ammo its bullet, BC and box speed in one go. Rimfire comes first, from Empirical Precision's
 * rimfire database (RA4 BCs, the rimfire standard); the category is general so centerfire factory ammo can join it.
 */
object FactoryAmmo {
    const val CATEGORY = "Factory ammo"
    const val COLLECTION = "Factory ammo (Empirical Precision)"
    const val URL = "https://db.empiricalprecision.com/api/v1/rimfire"
    const val PAGE = 500
    const val KEY = "empirical.ammo"
    /** The ammo box's speed in fps, kept on the bullet so new ammo starts from it. */
    const val BOX_FPS = "factory.boxFps"
    const val MV_BOX = "the ammo box's speed (not measured)"
    const val SOURCE = "Empirical Precision rimfire database"

    fun pageUrl(offset: Int) = "$URL?limit=$PAGE&offset=$offset"

    data class Page(val total: Int, val bullets: List<Bullet>, val skipped: List<String>, val count: Int)

    /** One page of the rimfire API, `{ total, limit, offset, items: [...] }`. */
    fun parsePage(text: String, order0: Int = 0): Page {
        val o = JsonCodec.parseObject(text, "rimfire database")
        val items = o.optJSONArray("items") ?: throw IllegalArgumentException("This is not Empirical Precision's rimfire database: it has no items.")
        val out = ArrayList<Bullet>()
        val skipped = ArrayList<String>()
        var order = order0
        for (r in items.objects()) {
            val id = r.optSN("id") ?: continue
            val maker = r.optSN("manufacturer_name").orEmpty().trim()
            val name = r.optSN("name")?.trim()?.ifEmpty { null } ?: id
            val label = if (maker.isEmpty() || name.startsWith(maker, ignoreCase = true)) name else "$maker $name"
            val weight = r.optDN("bullet_weight_gr")?.takeIf { it > 0 }
            val nominal = r.optDN("nominal_bullet_diameter_in")?.takeIf { it > 0 }
            // A measured diameter far from the cartridge's nominal one is a typo (some .22 LR read 0.2 in).
            val dia = r.optDN("bullet_diameter_in")?.takeIf { d -> d > 0 && (nominal == null || abs(d - nominal) / nominal < 0.05) } ?: nominal
            val ra4 = r.optDN("bc_ra4")?.takeIf { it > 0 }
            val g1 = r.optDN("bc_g1")?.takeIf { it > 0 }
            if (weight == null || dia == null) { skipped += "$label: no bullet weight or diameter"; continue }
            if (ra4 == null && g1 == null) { skipped += "$label: no BC"; continue }
            val mv = r.optDN("muzzle_velocity_fps")?.takeIf { it > 0 }
            val cartridge = r.optSN("cartridge_name").orEmpty().trim()
            val model = if (ra4 != null) DragModel.RA4 else DragModel.G1
            val bc = ra4 ?: g1!!
            val basis = { k: String -> r.optSN(k)?.replace('_', ' ') }
            val notes = listOfNotNull(
                mv?.let { "Box speed ${BulletCsvFormat.num(it)} fps." },
                if (ra4 != null && g1 != null) "G1 BC ${BulletCsvFormat.num(g1)}${basis("bc_g1_basis")?.let { " ($it)" } ?: ""}." else null,
                r.optDN("typical_twist_in")?.takeIf { it > 0 }?.let { "Typical twist 1:${BulletCsvFormat.num(it)}." },
            ).joinToString(" ")
            out += Bullet(
                id = "fa-$id", maker = maker, name = name,
                diameterIn = dia, weightGr = weight,
                lengthIn = r.optDN("bullet_length_in")?.takeIf { it > 0 },
                dragModel = model, bcPoints = listOf(BcPoint(bc, 0.0)),
                caliber = cartridge, category = CATEGORY, source = "library", libraryOrder = order++,
                collection = COLLECTION,
                provenance = Provenance(
                    source = SOURCE,
                    method = "${model.name} BC" + ((if (ra4 != null) basis("bc_ra4_basis") else basis("bc_g1_basis"))?.let { ": $it" } ?: ""),
                    url = URL,
                ),
                externalIds = buildMap { put(KEY, id); mv?.let { put(BOX_FPS, BulletCsvFormat.num(it)) } },
                notes = notes,
            )
        }
        val (kept, dropped) = DragCheck.clean(out)
        return Page(o.optInt("total", out.size), kept, skipped + dropped, items.length())
    }

    data class Parsed(val bullets: List<Bullet>, val messages: List<String>) {
        val counts: String get() = "%,d factory ammo".format(java.util.Locale.US, bullets.size)
    }

    /** Reads every page, fetching each with [get] (url → body). */
    fun download(get: (String) -> String): Parsed {
        val pages = ArrayList<Page>()
        var offset = 0
        var total = Int.MAX_VALUE
        while (offset < total && offset < 20_000) {
            val p = parsePage(get(pageUrl(offset)), pages.sumOf { it.bullets.size })
            pages += p
            total = p.total
            if (p.count == 0) break
            offset += p.count
        }
        return combine(pages)
    }

    /** The next page's offset after [pages], or null when they hold everything (for fetching one page at a time). */
    fun nextOffset(pages: List<Page>): Int? {
        val read = pages.sumOf { it.count }
        val total = pages.lastOrNull()?.total ?: return 0
        return if (read < total && pages.last().count > 0 && read < 20_000) read else null
    }

    fun combine(pages: List<Page>): Parsed {
        val bullets = pages.flatMap { it.bullets }
        val skipped = pages.flatMap { it.skipped }
        if (bullets.isEmpty()) throw IllegalArgumentException("Empirical Precision's rimfire database has no ammo this app can use.")
        val msgs = mutableListOf("${bullets.size} factory ammo from Empirical Precision's rimfire database.")
        if (skipped.isNotEmpty()) msgs += "${skipped.size} left out: " + skipped.take(5).joinToString("; ") + if (skipped.size > 5) "…" else "."
        return Parsed(bullets.distinctBy { it.id }, msgs)
    }

    fun apply(store: ProfileStore, p: Parsed): ImportReport =
        store.updateLibraryCollection(COLLECTION, p.bullets).let { it.copy(messages = p.messages + it.messages) }

    fun remove(store: ProfileStore): Boolean = store.removeLibraryCollection(COLLECTION)

    fun isFactoryAmmo(b: Bullet) = b.category == CATEGORY

    /** The ammo box's speed for this factory ammo, if the library gave one. */
    fun boxFps(b: Bullet): Double? = b.externalIds[BOX_FPS]?.toDoubleOrNull()?.takeIf { it > 0 }

    /** New ammo's speed before anyone types one. */
    const val NEW_AMMO_FPS = 2800.0

    /**
     * Ammo picking a factory ammo bullet starts from the box speed, flagged as not measured, until you type or
     * chronograph one. A speed on saved ammo is never replaced; a box speed is, when you pick other factory ammo.
     */
    fun withBoxSpeed(l: Load, b: Bullet, newAmmo: Boolean): Load {
        val fps = boxFps(b) ?: return l
        val untouched = l.muzzleVelocitySource.isEmpty() && (l.muzzleVelocityFps < 300 || newAmmo)
        if (l.muzzleVelocitySource != MV_BOX && !untouched) return l
        return l.copy(muzzleVelocityFps = fps, muzzleVelocitySource = MV_BOX)
    }
}
