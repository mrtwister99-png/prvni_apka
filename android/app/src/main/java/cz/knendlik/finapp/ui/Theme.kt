package cz.knendlik.finapp.ui

import androidx.compose.ui.graphics.Color
import cz.knendlik.finapp.data.Screen
import uniffi.finapp_core.PocketKind

/** Barvy podle staré appky. Tmavý motiv je skoro černý kvůli AMOLED. */
data class Palette(
    val bg: Color,
    val card: Color,
    val text: Color,
    val sub: Color,
    val border: Color,
    val menu: Color,
)

val LightPalette = Palette(
    bg = Color(0xFFEBEEFF),
    card = Color(0xFFFFFFFF),
    text = Color(0xFF111827),
    sub = Color(0xFF6B7280),
    border = Color(0x14192414),
    menu = Color(0xFFEBEEFF),
)

val DarkPalette = Palette(
    bg = Color(0xFF00082B),
    card = Color(0xFF0A1238),
    text = Color(0xFFF1F5F9),
    sub = Color(0xFF94A3B8),
    border = Color(0xFF1B2A66),
    menu = Color(0xFF00082B),
)

object AppColors {
    val green = Color(0xFF00B055)
    val income = Color(0xFF16A34A)
    val expense = Color(0xFFDC2626)
    val cash = Color(0xFF8EB341)
    val account = Color(0xFF00B4F0)
    val debtor = Color(0xFFE8073B)
    val goal = Color(0xFFC900D4)
}

fun PocketKind.color(dark: Boolean): Color = when (this) {
    PocketKind.CASH -> AppColors.cash
    PocketKind.ACCOUNT -> if (dark) Color(0xFF4206BA) else AppColors.account
    PocketKind.DEBTOR -> if (dark) Color(0xFF464647) else AppColors.debtor
    PocketKind.GOAL -> AppColors.goal
}

fun Screen.color(dark: Boolean): Color = when (this) {
    Screen.Home, Screen.Stats, Screen.Poznamky, Screen.Nastaveni -> AppColors.green
    Screen.Hotovost -> PocketKind.CASH.color(dark)
    Screen.Ucty -> PocketKind.ACCOUNT.color(dark)
    Screen.Dluhy -> PocketKind.DEBTOR.color(dark)
    Screen.Cile -> PocketKind.GOAL.color(dark)
}

private val AccountCats = listOf(Color(0xFF00B4F0), Color(0xFF79DB00), Color(0xFF4206BA))
private val DebtorCats = listOf(Color(0xFFE8073B), Color(0xFFCFB300), Color(0xFF464647))
private val GoalCats = listOf(Color(0xFFC900D4), Color(0xFF00FF6E), Color(0xFFFF6200))
private val CashCats = listOf(Color(0xFF8EB341), Color(0xFF8EB341), Color(0xFF8EB341))

/** Tři barvy kategorií pro daný druh kapsy. */
fun categories(kind: PocketKind): List<Color> = when (kind) {
    PocketKind.CASH -> CashCats
    PocketKind.ACCOUNT -> AccountCats
    PocketKind.DEBTOR -> DebtorCats
    PocketKind.GOAL -> GoalCats
}

fun categoryColor(kind: PocketKind, category: Int): Color {
    val list = categories(kind)
    return list.getOrElse(category) { list[0] }
}

/** Druh značky pro obrazovku s penězi; `null` pro ostatní obrazovky. */
fun Screen.pocketKind(): PocketKind? = when (this) {
    Screen.Hotovost -> PocketKind.CASH
    Screen.Ucty -> PocketKind.ACCOUNT
    Screen.Dluhy -> PocketKind.DEBTOR
    Screen.Cile -> PocketKind.GOAL
    else -> null
}
