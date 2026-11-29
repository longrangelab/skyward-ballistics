package com.longrange.dragcurve.web.screens.calc

import com.longrange.dragcurve.model.Bullet
import com.longrange.dragcurve.model.Load
import com.longrange.dragcurve.model.ProfileStore
import com.longrange.dragcurve.model.Rifle
import com.longrange.dragcurve.ui.calc.Num
import com.longrange.dragcurve.ui.calc.WindText
import com.longrange.dragcurve.web.WebFs
import org.json.JSONObject

internal data class Selected(val rifle: Rifle?, val load: Load?, val bullet: Bullet?) {
    val complete get() = rifle != null && load != null && bullet != null

    companion object {
        fun resolve(store: ProfileStore): Selected {
            val (rid, lid) = store.selection()
            val rifles = store.rifles()
            val rifle = rifles.firstOrNull { it.id == rid } ?: rifles.firstOrNull()
            val loads = rifle?.let { store.loads(it.id) }.orEmpty()
            val load = loads.firstOrNull { it.id == lid } ?: loads.firstOrNull()
            if (rifle?.id != rid || load?.id != lid) store.saveSelection(rifle?.id, load?.id)
            return Selected(rifle, load, load?.let { store.bullet(it.bulletId) })
        }
    }
}

internal object CalcPrefs {
    private const val DIR = "/data/ui"
    private const val PATH = "$DIR/calc_ui.json"
    private var cache: JSONObject? = null

    private fun obj(): JSONObject = cache ?: (WebFs.read(PATH)?.let { runCatching { JSONObject(it.decodeToString()) }.getOrNull() }
        ?: JSONObject()).also { cache = it }

    private fun save() {
        runCatching {
            WebFs.mkdirs(DIR)
            WebFs.write(PATH, obj().toString().encodeToByteArray())
        }
    }

    fun bool(key: String, def: Boolean): Boolean = obj().optBoolean(key, def)
    fun putBool(key: String, v: Boolean) { if (!obj().has(key) || bool(key, !v) != v) { obj().put(key, v); save() } }
    fun long(key: String): Long = obj().optLong(key, 0L)
    fun putLong(key: String, v: Long) { obj().put(key, v); save() }
    fun string(key: String): String? = obj().optString(key, "").takeIf { it.isNotEmpty() }
    fun putString(key: String, v: String) { if (string(key) != v) { obj().put(key, v); save() } }
}

internal object Recents {
    const val MAX = 8

    fun push(list: List<String>, id: String?): List<String> =
        if (id.isNullOrBlank()) list else (listOf(id) + list.filter { it != id }).take(MAX)

    fun order(ids: List<String>, recent: List<String>): List<String> {
        val have = ids.toSet()
        val first = recent.filter { it in have }.distinct()
        return first + ids.filter { it !in first.toSet() }
    }

    fun encode(list: List<String>): String = list.joinToString("\n")
    fun decode(text: String?): List<String> = text.orEmpty().split('\n').filter { it.isNotBlank() }
}

internal object RecentGear {
    fun rifles() = Recents.decode(CalcPrefs.string("recentRifles"))
    fun loads() = Recents.decode(CalcPrefs.string("recentLoads"))

    fun used(rifleId: String?, loadId: String?) {
        val r = Recents.push(rifles(), rifleId); val l = Recents.push(loads(), loadId)
        if (r != rifles()) CalcPrefs.putString("recentRifles", Recents.encode(r))
        if (l != loads()) CalcPrefs.putString("recentLoads", Recents.encode(l))
    }
}

internal object BackupReminder {
    const val INTERVAL_MS = 30L * 24 * 3600 * 1000

    fun due(now: Long, firstSeenAt: Long, lastShownAt: Long, hasGear: Boolean): Boolean {
        if (!hasGear) return false
        if (firstSeenAt <= 0L) return false
        val since = maxOf(firstSeenAt, lastShownAt)
        return now - since >= INTERVAL_MS
    }
}

internal object WindWords {
    val SIDES: List<String> = listOf("head wind, in your face", "tail wind, from behind", "from your right", "from your left")

    fun hour(deg: Double): String = WindText.clock(deg).substringBefore(" · ")

    fun side(deg: Double): String = when (WindText.clock(deg).substringAfter(" · ")) {
        "head" -> SIDES[0]
        "tail" -> SIDES[1]
        "from right" -> SIDES[2]
        else -> SIDES[3]
    }

    fun direction(adjustText: String): String = when (adjustText.firstOrNull()) {
        'U' -> "Up · "
        'D' -> "Down · "
        'R' -> "Right · "
        'L' -> "Left · "
        else -> ""
    }
}

internal object NorthText {
    fun describe(magneticDeg: Double): String = Num.fixed(WindText.normalize(magneticDeg), 0) + "° magnetic"
}

internal fun shortestTurn(from: Double, to: Double): Double {
    val d = ((to - from) % 360 + 540) % 360 - 180
    return if (d == -180.0) 180.0 else d
}

internal fun rint(v: Double): Double = kotlin.math.round(v)
