package cz.knendlik.finapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import uniffi.finapp_core.CoreException
import uniffi.finapp_core.Finapp

/** Období přehledu. Klíč se ukazuje v malém tlačítku jako ve staré appce. */
enum class PeriodKind(val key: String, val label: String) {
    Day("d", "den"),
    Week("t", "týden"),
    Month("m", "měsíc"),
    All("c", "celkem"),
}

enum class Group { Home, Left, Mid, Right }

enum class Screen(val title: String, val group: Group) {
    Home("Home", Group.Home),
    Hotovost("Hotovost", Group.Left),
    Stats("Statistika", Group.Left),
    Ucty("Účty", Group.Mid),
    Dluhy("Dluhy", Group.Mid),
    Cile("Cíle", Group.Mid),
    Poznamky("Poznámky", Group.Right),
    Nastaveni("Nastavení", Group.Right),
}

/**
 * Jedno místo, odkud obrazovky čtou jádro.
 * Po každé změně dat se zvýší `tick` a obrazovky si přečtou nová čísla z jádra.
 */
class Store(val core: Finapp) {
    var tick by mutableStateOf(0L)
        private set
    var screen by mutableStateOf(Screen.Home)
        private set
    var period by mutableStateOf(PeriodKind.All)
        private set
    var dark by mutableStateOf(core.setting("dark") == "1")
        private set

    /** Zamčeno: data jsou skrytá a appka čeká na odemknutí. */
    var locked by mutableStateOf(false)
        private set

    /** Sklad je skrytý, dokud se neodemkne třemi kroky; po zamčení nebo zavření appky se schová. */
    var stockOpen by mutableStateOf(false)
        private set

    /** Po odemčení má Hotovost jednou sjet dolů ke skladu. */
    var revealStock by mutableStateOf(false)

    private var stockStep = 0

    /** 1. krok: koláč ve statistice. */
    fun stockStepPie() {
        if (stockStep == 0) stockStep = 1
    }

    /** 2. krok: nová poznámka „jedna“ s detailem „dva“ (nebo 1 a 2). */
    fun stockStepNote(title: String, detail: String) {
        val titleOk = title.trim().lowercase() in listOf("jedna", "1")
        val detailOk = detail.trim().lowercase() in listOf("dva", "2")
        if (stockStep == 1 && titleOk && detailOk) stockStep = 2
    }

    /** 3. krok: velké + v Nastavení. Vrací `true`, když se sklad právě otevřel. */
    fun stockStepPlus(): Boolean {
        if (stockStep != 2) return false
        stockStep = 0
        stockOpen = true
        revealStock = true
        screen = Screen.Hotovost
        return true
    }

    /** Zpráva pro uživatele (toast). */
    var onMessage: ((String) -> Unit)? = null

    fun refresh() {
        tick++
    }

    fun go(target: Screen) {
        screen = target
    }

    fun cyclePeriod() {
        period = when (period) {
            PeriodKind.All -> PeriodKind.Day
            PeriodKind.Day -> PeriodKind.Week
            PeriodKind.Week -> PeriodKind.Month
            PeriodKind.Month -> PeriodKind.All
        }
    }

    fun toggleDark() {
        dark = !dark
        try {
            core.setSetting("dark", if (dark) "1" else "0")
        } catch (_: CoreException) {
            dark = !dark
        }
        onMessage?.invoke(if (dark) "Tmavý motiv" else "Světlý motiv")
    }

    /** Provede příkaz v jádru. Chybu ukáže uživateli a vrátí `null`. */
    fun <T> call(block: Finapp.() -> T): T? {
        return try {
            core.block().also { refresh() }
        } catch (e: CoreException) {
            onMessage?.invoke(e.message ?: "Něco se pokazilo.")
            null
        }
    }

    fun message(text: String) {
        onMessage?.invoke(text)
    }

    fun lock() {
        locked = true
        stockOpen = false
        stockStep = 0
    }

    fun unlock() {
        locked = false
    }

    /** Hranice období v milisekundách; Kotlin zná časové pásmo telefonu. */
    fun range(): Pair<Long?, Long?> = periodRange(period)
}

fun periodRange(kind: PeriodKind, now: Long = System.currentTimeMillis()): Pair<Long?, Long?> {
    if (kind == PeriodKind.All) return null to null
    val cal = java.util.Calendar.getInstance()
    cal.timeInMillis = now
    fun startOfDay() {
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
    }
    return when (kind) {
        PeriodKind.Day -> {
            startOfDay()
            val from = cal.timeInMillis
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            from to cal.timeInMillis
        }
        PeriodKind.Week -> {
            startOfDay()
            // Pondělí je začátek týdne.
            val offset = (cal.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
            cal.add(java.util.Calendar.DAY_OF_YEAR, -offset)
            val from = cal.timeInMillis
            cal.add(java.util.Calendar.DAY_OF_YEAR, 7)
            from to cal.timeInMillis
        }
        PeriodKind.Month -> {
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            startOfDay()
            val from = cal.timeInMillis
            cal.add(java.util.Calendar.MONTH, 1)
            from to cal.timeInMillis
        }
        PeriodKind.All -> null to null
    }
}
