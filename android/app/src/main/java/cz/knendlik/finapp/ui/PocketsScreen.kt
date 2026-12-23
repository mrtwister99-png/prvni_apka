package cz.knendlik.finapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.PocketBalance
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.SortOrder
import kotlin.math.roundToInt

/** Co je zrovna otevřené na obrazovkách Účty, Dluhy a Cíle. */
sealed interface PocketDialog {
    data class Detail(val pocketId: Long) : PocketDialog
    data class Edit(val pocketId: Long?) : PocketDialog
    data class Move(val pocketId: Long?, val expense: Boolean) : PocketDialog
}

/** Kolik z cíle je hotovo, 0..1 (jen pro kreslení ukazatele). */
internal fun goalFraction(balance: Long, target: Long): Float {
    if (target <= 0) return 0f
    return (balance.toDouble() / target.toDouble()).coerceIn(0.0, 1.0).toFloat()
}

internal fun goalPercent(balance: Long, target: Long): Int = (goalFraction(balance, target) * 100).roundToInt()

private fun nextSort(sort: SortOrder): SortOrder = when (sort) {
    SortOrder.NEWEST -> SortOrder.HIGHEST
    SortOrder.HIGHEST -> SortOrder.LOWEST
    SortOrder.LOWEST -> SortOrder.NEWEST
    SortOrder.OLDEST -> SortOrder.NEWEST
}

fun sortLabel(kind: PocketKind, sort: SortOrder): String = when (sort) {
    SortOrder.NEWEST -> "Nejnovější"
    SortOrder.OLDEST -> "Nejstarší"
    SortOrder.HIGHEST -> when (kind) {
        PocketKind.DEBTOR -> "Nejvyšší dluh"
        PocketKind.GOAL -> "Nejvýše naspořeno"
        else -> "Nejvyšší zůstatek"
    }
    SortOrder.LOWEST -> when (kind) {
        PocketKind.DEBTOR -> "Nejnižší dluh"
        PocketKind.GOAL -> "Nejméně naspořeno"
        else -> "Nejnižší zůstatek"
    }
}

private fun summaryLabel(kind: PocketKind): String = when (kind) {
    PocketKind.ACCOUNT -> "celkem u vybraných účtů"
    PocketKind.DEBTOR -> "celkem u vybraných dluhů"
    PocketKind.GOAL -> "celkem u vybraných cílů"
    PocketKind.CASH -> "celkem v hotovosti"
}

private fun emptyTitle(kind: PocketKind): String = when (kind) {
    PocketKind.ACCOUNT -> "Žádné účty"
    PocketKind.DEBTOR -> "Žádní dlužníci"
    PocketKind.GOAL -> "Žádné cíle"
    PocketKind.CASH -> "Žádná hotovost"
}

/** Společná obrazovka pro Účty, Dluhy a Cíle. Čísla a součty počítá jádro. */
@Composable
fun PocketsScreen(
    store: Store,
    pal: Palette,
    dark: Boolean,
    kind: PocketKind,
    dialog: PocketDialog?,
    onDialog: (PocketDialog?) -> Unit,
) {
    val tick = store.tick
    val accent = kind.color(dark)
    var sort by remember { mutableStateOf(SortOrder.NEWEST) }
    var activeCats by remember { mutableStateOf(setOf(0, 1, 2)) }
    var pickFavSlot by remember { mutableStateOf<Int?>(null) }

    val all = remember(tick, kind, sort) {
        runCatching { store.core.pockets(kind, sort) }.getOrNull().orEmpty()
    }
    val visible = all.filter { it.pocket.category.toInt() in activeCats }
    val ids = visible.map { it.pocket.id }
    val total = remember(tick, kind, ids) {
        runCatching { store.core.selectedTotal(kind, ids) }.getOrNull() ?: 0L
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Filtry kategorií a řazení
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            categories(kind).forEachIndexed { index, c ->
                val active = index in activeCats
                Box(
                    Modifier
                        .padding(end = 12.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (active) c else c.copy(alpha = 0.2f))
                        .border(2.dp, c, CircleShape)
                        .clickable {
                            val next = if (active) activeCats - index else activeCats + index
                            activeCats = if (next.isEmpty()) setOf(0, 1, 2) else next
                        },
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                    .clickable { sort = nextSort(sort) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(sortLabel(kind, sort), fontSize = 12.sp, fontWeight = FontWeight.Black, color = pal.text)
            }
        }

        // Součet u vybraných
        AppCard(accent, pal) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Black, fontSize = 21.sp)) {
                        append(Fmt.kc(total))
                    }
                    withStyle(SpanStyle(color = pal.text)) {
                        append(" ${summaryLabel(kind)}")
                    }
                },
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Seznam
        AppCard(accent, pal) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (visible.isEmpty()) {
                    Text(
                        emptyTitle(kind),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black,
                        color = pal.sub,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                } else {
                    visible.forEach { item ->
                        PocketRow(item, kind, pal, dark) { onDialog(PocketDialog.Detail(item.pocket.id)) }
                    }
                }
            }
        }

        // Oblíbené (u účtů dva, u cílů jeden)
        if (visible.isNotEmpty() && kind != PocketKind.DEBTOR) {
            val slots = if (kind == PocketKind.ACCOUNT) listOf(1, 2) else listOf(1)
            slots.forEach { slot ->
                val fav = all.firstOrNull { it.pocket.favoriteSlot?.toInt() == slot }
                val label = if (kind == PocketKind.ACCOUNT) "Přidej oblíbený účet $slot" else "Nastavit vybraný cíl"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.08f))
                        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .clickable { pickFavSlot = slot }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.Black, color = pal.text)
                    Spacer(Modifier.weight(1f))
                    Text(
                        fav?.pocket?.name ?: "zatím nevybraný",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = pal.sub,
                        maxLines = 1,
                    )
                }
            }
        }
    }

    // Výběr oblíbené položky
    val slot = pickFavSlot
    if (slot != null) {
        val current = all.firstOrNull { it.pocket.favoriteSlot?.toInt() == slot }
        AlertDialog(
            onDismissRequest = { pickFavSlot = null },
            containerColor = pal.bg,
            title = {
                Text(
                    if (kind == PocketKind.ACCOUNT) "Vyber účet pro oblíbený $slot" else "Vyber aktuální cíl",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                )
            },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (all.isEmpty()) {
                        Text("Žádné položky.", fontSize = 14.sp, color = pal.sub)
                    }
                    all.forEach { item ->
                        val active = item.pocket.favoriteSlot?.toInt() == slot
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) accent.copy(alpha = 0.14f) else pal.card)
                                .border(1.5.dp, if (active) accent else pal.border, RoundedCornerShape(12.dp))
                                .clickable {
                                    store.call { setFavorite(item.pocket.id, slot.toUByte()) }
                                    pickFavSlot = null
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Marker(kind, categoryColor(kind, item.pocket.category.toInt()), 13.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                item.pocket.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = pal.text,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            if (active) Text("✓", fontSize = 16.sp, fontWeight = FontWeight.Black, color = accent)
                        }
                    }
                    if (current != null) {
                        Spacer(Modifier.height(2.dp))
                        AppButton(
                            "Odebrat oblíbený", AppColors.expense, pal,
                            onClick = {
                                store.call { setFavorite(current.pocket.id, null) }
                                pickFavSlot = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            filled = false,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickFavSlot = null }) {
                    Text("Zavřít", color = accent, fontWeight = FontWeight.Bold)
                }
            },
        )
    }

    // Otevřený formulář, pohyb nebo detail
    when (dialog) {
        is PocketDialog.Detail -> {
            val item = all.firstOrNull { it.pocket.id == dialog.pocketId }
            if (item != null) {
                PocketDetailSheet(
                    store = store,
                    pal = pal,
                    dark = dark,
                    item = item,
                    onDismiss = { onDialog(null) },
                    onEdit = { onDialog(PocketDialog.Edit(item.pocket.id)) },
                    onMove = { expense -> onDialog(PocketDialog.Move(item.pocket.id, expense)) },
                )
            }
        }
        is PocketDialog.Edit -> {
            val existing = dialog.pocketId?.let { id -> all.firstOrNull { it.pocket.id == id }?.pocket }
            PocketFormSheet(store, pal, dark, kind, existing, onDismiss = { onDialog(null) })
        }
        is PocketDialog.Move -> {
            PocketMoveSheet(store, pal, dark, kind, dialog.pocketId, dialog.expense, onDismiss = { onDialog(null) })
        }
        null -> {}
    }
}

@Composable
private fun PocketRow(item: PocketBalance, kind: PocketKind, pal: Palette, dark: Boolean, onClick: () -> Unit) {
    val p = item.pocket
    val target = p.target
    val due = p.due
    val c = categoryColor(kind, p.category.toInt())
    val accent = kind.color(dark)
    val balanceColor = when {
        item.balance < 0 -> AppColors.expense
        kind == PocketKind.DEBTOR -> accent
        else -> AppColors.income
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.copy(alpha = 0.08f))
            .border(1.dp, c.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Marker(kind, c, 15.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(p.name, fontSize = 15.sp, fontWeight = FontWeight.Black, color = pal.text, maxLines = 1)
                Text(Fmt.date(p.createdAt), fontSize = 11.sp, color = pal.sub)
            }
            if (kind == PocketKind.GOAL && target != null) {
                Text(
                    "${goalPercent(item.balance, target)} %",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    color = pal.text,
                )
            } else {
                Text(
                    Fmt.plusKc(item.balance),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    color = balanceColor,
                )
            }
        }
        if (kind == PocketKind.GOAL && target != null) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier.fillMaxWidth(goalFraction(item.balance, target)).height(8.dp)
                        .clip(CircleShape).background(c),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${Fmt.kc(item.balance)} z ${Fmt.kc(target)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.sub,
                    modifier = Modifier.weight(1f),
                )
                if (!due.isNullOrBlank()) {
                    Text("do ${Fmt.dueDate(due)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.sub)
                }
            }
        }
    }
}
