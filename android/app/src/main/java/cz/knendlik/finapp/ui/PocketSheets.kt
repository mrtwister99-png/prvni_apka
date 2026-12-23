package cz.knendlik.finapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.Direction
import uniffi.finapp_core.MovementQuery
import uniffi.finapp_core.MovementView
import uniffi.finapp_core.NewMovement
import uniffi.finapp_core.NewPocket
import uniffi.finapp_core.Pocket
import uniffi.finapp_core.PocketBalance
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.SortOrder

/** Formulář pro nový nebo upravený účet, dlužníka nebo cíl. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketFormSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    kind: PocketKind,
    existing: Pocket?,
    onDismiss: () -> Unit,
) {
    val accent = kind.color(dark)
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var opening by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(existing?.category?.toInt() ?: 0) }
    var targetText by remember { mutableStateOf(existing?.target?.let { Fmt.plain(it) } ?: "") }
    var due by remember { mutableStateOf(existing?.due ?: "") }

    val isGoal = kind == PocketKind.GOAL
    val target = if (isGoal) Fmt.parseKc(targetText) else null
    val openingValue = Fmt.parseSignedKc(opening)
    val dueClean = due.trim().ifEmpty { null }
    val dueOk = dueClean == null || Regex("\\d{4}-\\d{2}-\\d{2}").matches(dueClean)
    val canSave = name.isNotBlank() &&
        (!isGoal || target != null) &&
        (existing != null || openingValue != null) &&
        dueOk

    val title = when (kind) {
        PocketKind.ACCOUNT -> if (existing == null) "Přidat účet" else "Upravit účet"
        PocketKind.DEBTOR -> if (existing == null) "Přidat dlužníka" else "Upravit dlužníka"
        PocketKind.GOAL -> if (existing == null) "Přidat cíl" else "Upravit cíl"
        PocketKind.CASH -> "Hotovost"
    }
    val nameLabel = when (kind) {
        PocketKind.ACCOUNT -> "Název účtu"
        PocketKind.DEBTOR -> "Jméno"
        PocketKind.GOAL -> "Název cíle"
        PocketKind.CASH -> "Název"
    }
    val openingLabel = when (kind) {
        PocketKind.DEBTOR -> "Počáteční dluh (volitelně)"
        PocketKind.GOAL -> "Počáteční částka (volitelně)"
        else -> "Počáteční zůstatek (volitelně)"
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black, color = accent)
            Field(
                nameLabel, name, { name = it }, pal, accent,
                placeholder = if (kind == PocketKind.DEBTOR) "Jméno" else "Název",
            )
            if (isGoal) {
                Field(
                    "Cílová částka (Kč)", targetText,
                    { targetText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                    pal, accent, placeholder = "0", numeric = true,
                )
            }
            if (existing == null) {
                Field(
                    openingLabel, opening,
                    { opening = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' || ch == '-' } },
                    pal, accent, placeholder = "0", numeric = true,
                )
            }
            if (isGoal) {
                Field("Termín (volitelně, RRRR-MM-DD)", due, { due = it }, pal, accent, placeholder = "2027-01-01")
                if (!dueOk) Text("Termín zadej jako RRRR-MM-DD.", fontSize = 12.sp, color = AppColors.expense)
            }
            Column {
                Text("KATEGORIE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    categories(kind).forEachIndexed { index, c ->
                        val active = index == category
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (active) c else c.copy(alpha = 0.22f))
                                .border(3.dp, c, CircleShape)
                                .clickable { category = index },
                            contentAlignment = Alignment.Center,
                        ) {
                            Marker(kind, if (active) Color.White else c, 18.dp)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    if (existing == null) "Přidat" else "Uložit", accent, pal,
                    modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val cat = category.toUByte()
                        val saved = store.call {
                            if (existing == null) {
                                createPocket(
                                    NewPocket(
                                        kind = kind,
                                        name = name.trim(),
                                        category = cat,
                                        target = target,
                                        due = dueClean,
                                        openingBalance = openingValue ?: 0L,
                                    ),
                                )
                            } else {
                                updatePocket(existing.id, name.trim(), cat, target, dueClean)
                            }
                        }
                        if (saved != null) {
                            store.message(if (existing == null) "Přidáno." else "Uloženo.")
                            onDismiss()
                        }
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private data class ChipItem(val id: Long, val name: String, val color: Color, val kind: PocketKind)

/** Přidání nebo odebrání částky u účtu, dluhu nebo cíle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketMoveSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    kind: PocketKind,
    presetId: Long?,
    expense: Boolean,
    onDismiss: () -> Unit,
) {
    val tick = store.tick
    val accent = kind.color(dark)
    val pockets = remember(tick, kind) {
        runCatching { store.core.pockets(kind, SortOrder.OLDEST) }.getOrNull().orEmpty()
    }
    val cash = remember(tick) { runCatching { store.core.cashId() }.getOrNull() }
    // Pro cíl: odkud peníze jdou (vklad) nebo kam jdou (výběr).
    val others = remember(tick, kind) {
        if (kind != PocketKind.GOAL) {
            emptyList()
        } else {
            val cashP = runCatching { store.core.pockets(PocketKind.CASH, SortOrder.OLDEST) }.getOrNull().orEmpty()
            val acc = runCatching { store.core.pockets(PocketKind.ACCOUNT, SortOrder.OLDEST) }.getOrNull().orEmpty()
            cashP + acc
        }
    }
    var selected by remember { mutableStateOf<Long?>(presetId) }
    var other by remember { mutableStateOf<Long?>(cash) }
    LaunchedEffect(pockets) {
        if (selected == null || pockets.none { it.pocket.id == selected }) {
            selected = pockets.firstOrNull()?.pocket?.id
        }
    }
    LaunchedEffect(others) {
        if (other == null || others.none { it.pocket.id == other }) {
            other = others.firstOrNull()?.pocket?.id
        }
    }
    var amountText by remember { mutableStateOf("") }
    val amount = Fmt.parseKc(amountText)
    val canSave = amount != null && selected != null && (kind != PocketKind.GOAL || other != null)

    val title = when (kind) {
        PocketKind.ACCOUNT -> if (expense) "Odebrat z účtu" else "Přidat na účet"
        PocketKind.DEBTOR -> if (expense) "Já půjčuji dlužníkovi" else "Dlužník vrací"
        PocketKind.GOAL -> if (expense) "Odebrat z cíle" else "Přidat do cíle"
        PocketKind.CASH -> if (expense) "Odebrat z hotovosti" else "Přidat do hotovosti"
    }
    val pickLabel = when (kind) {
        PocketKind.ACCOUNT -> "Vyber účet"
        PocketKind.DEBTOR -> "Vyber dlužníka"
        PocketKind.GOAL -> "Vyber cíl"
        PocketKind.CASH -> "Hotovost"
    }
    val buttonColor = if (expense) AppColors.expense else AppColors.income

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontSize = 22.sp, fontWeight = FontWeight.Black, color = accent)
            if (pockets.isEmpty()) {
                Text(
                    "Nejdřív přidej položku. Podrž + na tlačítku dole.",
                    fontSize = 14.sp, color = pal.sub, fontWeight = FontWeight.SemiBold,
                )
            } else {
                Text(pickLabel.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
                ChipRow(
                    items = pockets.map {
                        ChipItem(it.pocket.id, it.pocket.name, categoryColor(kind, it.pocket.category.toInt()), kind)
                    },
                    selected = selected, pal = pal, onPick = { selected = it },
                )
                if (kind == PocketKind.GOAL) {
                    Text(
                        (if (expense) "Kam peníze půjdou?" else "Odkud peníze vezmeš?").uppercase(),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp,
                    )
                    ChipRow(
                        items = others.map {
                            ChipItem(
                                it.pocket.id, it.pocket.name,
                                if (it.pocket.kind == PocketKind.CASH) AppColors.cash else categoryColor(PocketKind.ACCOUNT, it.pocket.category.toInt()),
                                it.pocket.kind,
                            )
                        },
                        selected = other, pal = pal, onPick = { other = it },
                    )
                }
                Field(
                    "Částka (Kč)", amountText,
                    { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                    pal, accent, placeholder = "0", numeric = true,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                    AppButton(
                        "Potvrdit", buttonColor, pal, modifier = Modifier.weight(1f), enabled = canSave,
                        onClick = {
                            val id = selected ?: return@AppButton
                            val value = amount ?: return@AppButton
                            val cashId = cash
                            val otherId = other
                            val move: Triple<Long?, Long?, String> = when (kind) {
                                PocketKind.ACCOUNT -> if (expense) Triple(id, null, "Výdaj z účtu") else Triple(null, id, "Příjem na účet")
                                PocketKind.DEBTOR -> if (expense) Triple(cashId, id, "Půjčka") else Triple(id, cashId, "Splacení dluhu")
                                PocketKind.GOAL -> if (expense) Triple(id, otherId, "Výběr z cíle") else Triple(otherId, id, "Vklad do cíle")
                                PocketKind.CASH -> if (expense) Triple(id, null, "Výdaj z hotovosti") else Triple(null, id, "Příjem do hotovosti")
                            }
                            val from = move.first
                            val to = move.second
                            val t = move.third
                            val res = store.call {
                                addMovement(
                                    NewMovement(
                                        fromId = from,
                                        toId = to,
                                        amount = value,
                                        title = t,
                                        note = "",
                                        at = System.currentTimeMillis(),
                                    ),
                                )
                            }
                            if (res != null) {
                                store.message(if (expense) "Odebráno." else "Přidáno.")
                                onDismiss()
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun ChipRow(items: List<ChipItem>, selected: Long?, pal: Palette, onPick: (Long) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { chip ->
            val active = chip.id == selected
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) chip.color.copy(alpha = 0.18f) else pal.card)
                    .border(1.5.dp, if (active) chip.color else pal.border, CircleShape)
                    .clickable { onPick(chip.id) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Marker(chip.kind, chip.color, 12.dp)
                Spacer(Modifier.width(7.dp))
                Text(chip.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = pal.text, maxLines = 1)
            }
        }
    }
}

/** Detail kapsy: zůstatek, historie pohybů a akce. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketDetailSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    item: PocketBalance,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onMove: (expense: Boolean) -> Unit,
) {
    val tick = store.tick
    val p = item.pocket
    val kind = p.kind
    val target = p.target
    val due = p.due
    val accent = kind.color(dark)
    val c = categoryColor(kind, p.category.toInt())
    var confirmDelete by remember { mutableStateOf(false) }
    val history = remember(tick, p.id) {
        runCatching {
            store.core.movements(
                MovementQuery(
                    pocketId = p.id,
                    direction = Direction.BOTH,
                    fromMs = null,
                    toMs = null,
                    sort = SortOrder.NEWEST,
                    limit = null,
                ),
            )
        }.getOrNull().orEmpty()
    }
    val balanceColor = when {
        item.balance < 0 -> AppColors.expense
        kind == PocketKind.DEBTOR -> accent
        else -> AppColors.income
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Marker(kind, c, 22.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontSize = 24.sp, fontWeight = FontWeight.Black, color = pal.text, maxLines = 1)
                    Text(
                        "od ${Fmt.date(p.createdAt)}",
                        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = pal.sub,
                    )
                }
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(pal.card)
                        .border(1.dp, pal.border, CircleShape)
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = pal.text)
                }
            }
            Text(Fmt.plusKc(item.balance), fontSize = 26.sp, fontWeight = FontWeight.Black, color = balanceColor)
            if (kind == PocketKind.GOAL && target != null) {
                Box(
                    Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.copy(alpha = 0.16f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(goalFraction(item.balance, target)).height(10.dp)
                            .clip(CircleShape).background(c),
                    )
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${Fmt.kc(item.balance)} z ${Fmt.kc(target)}",
                        fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.sub,
                        modifier = Modifier.weight(1f),
                    )
                    if (!due.isNullOrBlank()) {
                        Text("do ${Fmt.dueDate(due)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.sub)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Přidat", AppColors.income, pal, onClick = { onMove(false) }, modifier = Modifier.weight(1f))
                AppButton("Odebrat", AppColors.expense, pal, onClick = { onMove(true) }, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Upravit", accent, pal, onClick = onEdit, modifier = Modifier.weight(1f), filled = false)
                AppButton("Smazat", AppColors.expense, pal, onClick = { confirmDelete = true }, modifier = Modifier.weight(1f), filled = false)
            }
            Text("HISTORIE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
            if (history.isEmpty()) {
                Text("Zatím žádné pohyby.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.sub)
            } else {
                history.forEach { mv ->
                    HistoryRow(mv, p.id, kind, pal) {
                        store.call { deleteMovement(mv.movement.id) }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = pal.bg,
            title = { Text("Smazat ${p.name}?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = AppColors.expense) },
            text = { Text("Položka se přesune do koše. Historie zůstane.", fontSize = 14.sp, color = pal.text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    val res = store.call { deletePocket(p.id) }
                    if (res != null) store.message("Přesunuto do koše.")
                    onDismiss()
                }) {
                    Text("Smazat", color = AppColors.expense, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Zrušit", color = pal.sub, fontWeight = FontWeight.Bold)
                }
            },
        )
    }
}

@Composable
private fun HistoryRow(mv: MovementView, pocketId: Long, kind: PocketKind, pal: Palette, onDelete: () -> Unit) {
    val m = mv.movement
    val incoming = m.toId == pocketId
    val amountColor = if (incoming) AppColors.income else AppColors.expense
    val amountText = if (incoming) "+${Fmt.kc(m.amount)}" else "-${Fmt.kc(m.amount)}"
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            Marker(kind, amountColor, 12.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(m.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1)
            val sub = buildString {
                append(Fmt.dateTime(m.at))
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
