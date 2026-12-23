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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.Direction
import uniffi.finapp_core.MovementQuery
import uniffi.finapp_core.MovementView
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.SortOrder
import uniffi.finapp_core.StockMove

/** Co je zrovna otevřené na obrazovce Hotovost (Hotovost a Sklad). */
sealed interface CashDialog {
    data class Add(val expense: Boolean) : CashDialog
    data object StockAdd : CashDialog
    data object StockRemove : CashDialog
    data object StockSell : CashDialog
}

private val FlowOrder = listOf(Direction.BOTH, Direction.IN, Direction.OUT)

private fun flowLabel(d: Direction): String = when (d) {
    Direction.BOTH -> "+/-"
    Direction.IN -> "+"
    Direction.OUT -> "-"
}

private fun flowColor(d: Direction): androidx.compose.ui.graphics.Color = when (d) {
    Direction.BOTH -> AppColors.cash
    Direction.IN -> AppColors.income
    Direction.OUT -> AppColors.expense
}

private val FilterKinds = listOf(PocketKind.CASH, PocketKind.ACCOUNT, PocketKind.DEBTOR, PocketKind.GOAL)

/** Hotovost (pohyby hotovostní kapsy) a Sklad. Čísla počítá jádro. */
@Composable
fun HotovostScreen(
    store: Store,
    pal: Palette,
    dark: Boolean,
    dialog: CashDialog?,
    onDialog: (CashDialog?) -> Unit,
) {
    val tick = store.tick
    val period = store.period
    val accent = PocketKind.CASH.color(dark)

    val cashList = remember(tick) {
        runCatching { store.core.pockets(PocketKind.CASH, SortOrder.OLDEST) }.getOrNull().orEmpty()
    }
    val cash = cashList.firstOrNull()
    val cashId = cash?.pocket?.id
    val total = cash?.balance ?: 0L

    var flow by remember { mutableStateOf(Direction.BOTH) }
    var shownKinds by remember { mutableStateOf(FilterKinds.toSet()) }

    val (fromMs, toMs) = remember(period) { store.range() }
    val moves = remember(tick, cashId, flow, period) {
        if (cashId == null) emptyList() else runCatching {
            store.core.movements(
                MovementQuery(
                    pocketId = cashId,
                    direction = flow,
                    fromMs = fromMs,
                    toMs = toMs,
                    sort = SortOrder.NEWEST,
                    limit = null,
                ),
            )
        }.getOrNull().orEmpty()
    }
    val visible = moves.filter { mv ->
        val other = if (mv.from?.id == cashId) mv.to?.kind else mv.from?.kind
        (other ?: PocketKind.CASH) in shownKinds
    }

    val stock = remember(tick, period) {
        runCatching { store.core.stockSummary(fromMs, toMs) }.getOrNull()
    }
    val stockHistory = remember(tick) {
        runCatching { store.core.stockHistory() }.getOrNull().orEmpty()
    }

    val scroll = rememberScrollState()
    LaunchedEffect(store.revealStock) {
        if (store.revealStock) {
            // Počkej, až se karta skladu rozloží, ať je kam sjet.
            withFrameNanos { }
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
            store.revealStock = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Celková hotovost
        AppCard(accent, pal) {
            Column {
                Heading("Celková hotovost", accent, pal.text, 22.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    Fmt.kc(total),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = if (total >= 0) accent else AppColors.expense,
                )
            }
        }

        // Ovládání: směr, období, druhy
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val fc = flowColor(flow)
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(fc.copy(alpha = 0.12f))
                    .border(1.5.dp, fc, CircleShape)
                    .clickable {
                        val i = FlowOrder.indexOf(flow)
                        flow = FlowOrder[(i + 1) % FlowOrder.size]
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(flowLabel(flow), fontSize = 13.sp, fontWeight = FontWeight.Black, color = fc)
            }
            Spacer(Modifier.width(10.dp))
            FilterKinds.forEach { kind ->
                val active = kind in shownKinds
                val c = if (kind == PocketKind.CASH) AppColors.cash else kind.color(dark)
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (active) c else c.copy(alpha = 0.2f))
                        .border(2.dp, c, CircleShape)
                        .clickable {
                            shownKinds = if (active) shownKinds - kind else shownKinds + kind
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Marker(kind, if (active) pal.bg else c, 12.dp)
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.12f))
                    .border(1.dp, accent.copy(alpha = 0.5f), CircleShape)
                    .clickable { store.cyclePeriod() },
                contentAlignment = Alignment.Center,
            ) {
                Text(period.key, fontSize = 12.sp, fontWeight = FontWeight.Black, color = accent)
            }
        }

        // Pohyby hotovosti
        AppCard(accent, pal) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (visible.isEmpty()) {
                    Text(
                        "Zatím žádné záznamy.",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.sub,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                } else {
                    visible.forEach { mv ->
                        CashRow(
                            mv = mv,
                            cashId = cashId ?: 0L,
                            pal = pal,
                            dark = dark,
                            onDelete = { store.call { deleteMovement(mv.movement.id) } },
                        )
                    }
                }
            }
        }

        // Sklad (skrytý, dokud se neodemkne)
        if (store.stockOpen) AppCard(accent, pal) {
            Column {
                Heading("Sklad", accent, pal.text, 22.sp)
                Spacer(Modifier.height(8.dp))
                if (stock == null) {
                    Text("Sklad se nepodařilo načíst.", fontSize = 13.sp, color = pal.sub)
                } else {
                    Text(
                        Fmt.kc(stock.value),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = pal.text,
                    )
                    Text(
                        "${stock.count} ks · ${Fmt.kc(stock.piecePrice)}/kus",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = pal.sub,
                    )
                    Spacer(Modifier.height(6.dp))
                    val change = stock.periodChange
                    Text(
                        "Změna za období: ${if (change > 0) "+" else ""}$change ks · prodáno za ${Fmt.kc(stock.soldAmount)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pal.sub,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppButton("+ Kusy", accent, pal, onClick = { onDialog(CashDialog.StockAdd) }, modifier = Modifier.weight(1f))
                        AppButton("− Kusy", AppColors.expense, pal, onClick = { onDialog(CashDialog.StockRemove) }, modifier = Modifier.weight(1f))
                        AppButton("Prodat", AppColors.income, pal, onClick = { onDialog(CashDialog.StockSell) }, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("HISTORIE SKLADU", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
                Spacer(Modifier.height(4.dp))
                if (stockHistory.isEmpty()) {
                    Text("Zatím žádné změny.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.sub)
                } else {
                    stockHistory.forEach { sm ->
                        StockRow(sm, pal, onDelete = { store.call { deleteStockMove(sm.id) } })
                    }
                }
            }
        }
    }

    when (dialog) {
        is CashDialog.Add -> CashAddSheet(store, pal, dark, dialog.expense, onDismiss = { onDialog(null) })
        CashDialog.StockAdd -> StockChangeSheet(store, pal, dark, add = true, onDismiss = { onDialog(null) })
        CashDialog.StockRemove -> StockChangeSheet(store, pal, dark, add = false, onDismiss = { onDialog(null) })
        CashDialog.StockSell -> StockSellSheet(store, pal, dark, onDismiss = { onDialog(null) })
        null -> {}
    }
}

@Composable
private fun CashRow(
    mv: MovementView,
    cashId: Long,
    pal: Palette,
    dark: Boolean,
    onDelete: () -> Unit,
) {
    val m = mv.movement
    val incoming = m.toId == cashId
    val amountColor = if (incoming) AppColors.income else AppColors.expense
    val amountText = (if (incoming) "+" else "-") + Fmt.kc(m.amount)
    val other = if (mv.from?.id == cashId) mv.to else mv.from
    val kind = other?.kind ?: PocketKind.CASH
    val c = if (other == null) AppColors.cash else categoryColor(kind, other.category.toInt())
    val kindText = when {
        m.fromId == null -> "Příjem"
        m.toId == null -> "Výdaj"
        else -> "Převod"
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            Marker(kind, c, 12.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(m.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1)
            val sub = buildString {
                append(kindText)
                append(" · ")
                append(Fmt.dateTime(m.at))
                if (other != null) {
                    append(" · ")
                    append(other.name)
                }
                if (m.note.isNotBlank()) {
                    append(" · ")
                    append(m.note)
                }
            }
            Text(sub, fontSize = 11.sp, color = pal.sub, maxLines = 1)
        }
        Text(amountText, fontSize = 14.sp, fontWeight = FontWeight.Black, color = amountColor)
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(AppColors.expense.copy(alpha = 0.12f))
                .clickable { onDelete() },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.expense)
        }
    }
}

@Composable
private fun StockRow(sm: StockMove, pal: Palette, onDelete: () -> Unit) {
    val plus = sm.delta > 0
    val color = if (plus) AppColors.income else AppColors.expense
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                "${if (plus) "+" else ""}${sm.delta} ks",
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                color = color,
            )
            val sub = buildString {
                append(Fmt.dateTime(sm.at))
                if (sm.note.isNotBlank()) {
                    append(" · ")
                    append(sm.note)
                }
            }
            Text(sub, fontSize = 11.sp, color = pal.sub, maxLines = 1)
        }
        Box(
            Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(AppColors.expense.copy(alpha = 0.12f))
                .clickable { onDelete() },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.expense)
        }
    }
}
