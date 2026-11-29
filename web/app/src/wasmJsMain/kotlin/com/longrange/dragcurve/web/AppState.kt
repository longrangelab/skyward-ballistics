package com.longrange.dragcurve.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.longrange.dragcurve.model.AppSettings
import com.longrange.dragcurve.store.JsonProfileStore

object Intake {
    var file: PickedFile? = null
}

enum class Tab(val title: String) { CALCULATOR("Calculator"), GEAR("My gear"), ANALYSIS("Analysis"), MORE("More") }

class Route(val id: ScreenId, val args: Map<String, String> = emptyMap(), val onResult: ((String?) -> Unit)? = null) {
    fun arg(name: String): String? = args[name]?.takeIf { it.isNotEmpty() }
    fun flag(name: String): Boolean = args[name] == "true"
    var key by mutableStateOf(0)
}

class Snack(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null, val long: Boolean = false) {
    val id = ++counter
    private companion object { var counter = 0 }
}

sealed class Dialog {
    class Alert(val title: String, val text: String, val ok: String = "OK", val onOk: () -> Unit = {}) : Dialog()
    class Confirm(val title: String, val text: String, val yes: String, val no: String = "Cancel", val danger: Boolean = false,
                  val neutral: String? = null, val onNeutral: () -> Unit = {}, val onNo: () -> Unit = {}, val onYes: () -> Unit) : Dialog()
    class Choose(val title: String, val options: List<String>, val selected: Int = -1, val subs: List<String?> = emptyList(),
                 val onPick: (Int) -> Unit) : Dialog()
    class Input(val title: String, val label: String, val initial: String, val ok: String = "OK", val note: String? = null,
                val numeric: Boolean = false, val multiline: Boolean = false, val validate: (String) -> String? = { null },
                val onOk: (String) -> Unit) : Dialog()
    class Busy(val text: String) : Dialog()
    class Custom(val content: @androidx.compose.runtime.Composable () -> Unit) : Dialog()
}

object AppState {
    val store: JsonProfileStore get() = WebStores.store

    var rev by mutableStateOf(0)
        private set
    var settings: AppSettings by mutableStateOf(AppSettings())
        private set

    val stack = mutableStateListOf<Route>()
    val dialogs = mutableStateListOf<Dialog>()
    var snack by mutableStateOf<Snack?>(null)

    val top: Route get() = stack.last()
    val tab: Tab get() = stack.lastOrNull { it.id.tab != null }?.id?.tab ?: Tab.CALCULATOR

    fun start() {
        settings = store.settings()
        WebStores.onDataChanged = { changed(); dataListeners.forEach { it() } }
        stack.clear()
        stack.add(Route(ScreenId.CALCULATOR))
        Browser.onBack { popFromBrowser() }
        Browser.onVisible { WebStores.dailyCopyIfDue(); changed() }
    }

    private val dataListeners = ArrayList<() -> Unit>()

    fun addDataListener(l: () -> Unit) { dataListeners += l }

    fun changed() {
        settings = store.settings()
        rev++
    }

    fun saveSettings(s: AppSettings) {
        store.saveSettings(s)
        changed()
    }

    fun open(route: Route) {
        stack.add(route)
        Browser.pushHistory()
    }

    fun open(id: ScreenId, vararg args: Pair<String, String?>, onResult: ((String?) -> Unit)? = null) =
        open(Route(id, args.filter { it.second != null }.associate { it.first to it.second!! }, onResult))

    fun openTab(t: Tab) {
        val target = when (t) {
            Tab.CALCULATOR -> ScreenId.CALCULATOR
            Tab.GEAR -> ScreenId.GEAR
            Tab.ANALYSIS -> ScreenId.ANALYSIS
            Tab.MORE -> ScreenId.MORE
        }
        if (stack.size == 1 && target == ScreenId.CALCULATOR) return
        if (stack.size == 2 && stack[1].id == target) return
        val extra = stack.size - 1
        while (stack.size > 1) stack.removeAt(stack.size - 1)
        if (target != ScreenId.CALCULATOR) stack.add(Route(target))
        val diff = extra - (stack.size - 1)
        if (diff > 0) { ignoreBacks++; Browser.historyGo(-diff) }
        else if (diff < 0) Browser.pushHistory()
    }

    private var ignoreBacks = 0

    fun back() {
        if (stack.size <= 1) return
        stack.removeAt(stack.size - 1)
        ignoreBacks++
        Browser.historyBack()
    }

    fun finish(result: String? = null) {
        val r = top
        back()
        if (result != null) r.onResult?.invoke(result)
    }

    private fun popFromBrowser() {
        if (ignoreBacks > 0) { ignoreBacks--; return }
        if (dialogs.isNotEmpty()) { dialogs.removeAt(dialogs.size - 1); Browser.pushHistory(); return }
        if (stack.size > 1) stack.removeAt(stack.size - 1)
    }

    fun show(d: Dialog) { dialogs.add(d) }
    fun dismiss(d: Dialog? = null) { if (d == null) { if (dialogs.isNotEmpty()) dialogs.removeAt(dialogs.size - 1) } else dialogs.remove(d) }

    fun alert(title: String, text: String, onOk: () -> Unit = {}) = show(Dialog.Alert(title, text, onOk = onOk))
    fun confirm(title: String, text: String, yes: String, danger: Boolean = false, onYes: () -> Unit) =
        show(Dialog.Confirm(title, text, yes, danger = danger, onYes = onYes))
    fun choose(title: String, options: List<String>, selected: Int = -1, subs: List<String?> = emptyList(), onPick: (Int) -> Unit) =
        show(Dialog.Choose(title, options, selected, subs, onPick))
    fun input(title: String, label: String, initial: String = "", ok: String = "OK", note: String? = null, numeric: Boolean = false,
              multiline: Boolean = false, validate: (String) -> String? = { null }, onOk: (String) -> Unit) =
        show(Dialog.Input(title, label, initial, ok, note, numeric, multiline, validate, onOk))

    fun toast(text: String, long: Boolean = false) { snack = Snack(text, long = long) }
    fun snack(text: String, action: String, onAction: () -> Unit) { snack = Snack(text, action, onAction, long = true) }

    fun busy(text: String, work: () -> Unit) {
        val d = Dialog.Busy(text)
        show(d)
        Browser.later(60) {
            try { work() } catch (e: Throwable) { alert("Something went wrong", e.message ?: e::class.simpleName ?: "Error") }
            finally { dismiss(d) }
        }
    }
}
