package cz.knendlik.finapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import uniffi.finapp_core.NewMovement
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.SortOrder

/** Rychlé přidání příjmu nebo výdaje do hotovosti. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashAddSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    expense: Boolean,
    onDismiss: () -> Unit,
) {
    val accent = if (expense) AppColors.expense else AppColors.income
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    val amount = Fmt.parseKc(amountText)
    val canSave = title.isNotBlank() && amount != null

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (expense) "Výdaj z hotovosti" else "Příjem do hotovosti",
                fontSize = 22.sp, fontWeight = FontWeight.Black, color = accent,
            )
            Field("Název", title, { title = it }, pal, accent, placeholder = "Popis záznamu…")
            Field("Poznámka (volitelná)", note, { note = it }, pal, accent, placeholder = "Poznámka…")
            Field(
                "Částka (Kč)", amountText,
                { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                pal, accent, placeholder = "0", numeric = true,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Přidat", accent, pal, modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val value = amount ?: return@AppButton
                        val res = store.call {
                            val cashId = cashId()
                            addMovement(
                                NewMovement(
                                    fromId = if (expense) cashId else null,
                                    toId = if (expense) null else cashId,
                                    amount = value,
                                    title = title.trim(),
                                    note = note.trim(),
                                    at = System.currentTimeMillis(),
                                ),
                            )
                        }
                        if (res != null) {
                            store.message(if (expense) "Výdaj přidán." else "Příjem přidán.")
                            onDismiss()
                        }
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** Přidání nebo ubrání kusů na skladě (bez peněz). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockChangeSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    add: Boolean,
    onDismiss: () -> Unit,
) {
    val accent = PocketKind.CASH.color(dark)
    var countText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val count = countText.toLongOrNull()
    val canSave = count != null && count in 1..1_000_000

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (add) "Přidat na sklad" else "Ubrat ze skladu",
                fontSize = 22.sp, fontWeight = FontWeight.Black,
                color = if (add) AppColors.income else AppColors.expense,
            )
            Field(
                "Počet kusů", countText,
                { countText = it.filter { ch -> ch.isDigit() } },
                pal, accent, placeholder = "0", numeric = true,
            )
            Field("Poznámka (volitelná)", note, { note = it }, pal, accent, placeholder = "Poznámka…")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Potvrdit", if (add) AppColors.income else AppColors.expense, pal,
                    modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val n = count ?: return@AppButton
                        val res = store.call {
                            changeStock(
                                delta = if (add) n else -n,
                                note = note.trim(),
                                at = System.currentTimeMillis(),
                            )
                        }
                        if (res != null) {
                            store.message(if (add) "Přidáno na sklad." else "Ubráno ze skladu.")
                            onDismiss()
                        }
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

private data class TargetChip(val id: Long, val name: String, val kind: PocketKind, val category: Int)

/** Prodej kusů ze skladu: ubere kusy a peníze připíše do vybrané kapsy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockSellSheet(
    store: Store,
    pal: Palette,
    dark: Boolean,
    onDismiss: () -> Unit,
) {
    val tick = store.tick
    val accent = AppColors.income
    val targets = remember(tick) {
        val cash = runCatching { store.core.pockets(PocketKind.CASH, SortOrder.OLDEST) }.getOrNull().orEmpty()
        val accounts = runCatching { store.core.pockets(PocketKind.ACCOUNT, SortOrder.OLDEST) }.getOrNull().orEmpty()
        (cash + accounts).map {
            TargetChip(it.pocket.id, it.pocket.name, it.pocket.kind, it.pocket.category.toInt())
        }
    }
    var selected by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(targets) {
        if (selected == null || targets.none { it.id == selected }) {
            selected = targets.firstOrNull()?.id
        }
    }
    var countText by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val count = countText.toLongOrNull()
    val amountOk = amountText.isBlank() || Fmt.parseKc(amountText) != null
    val canSave = count != null && count in 1..1_000_000 && selected != null && amountOk

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Prodat ze skladu", fontSize = 22.sp, fontWeight = FontWeight.Black, color = accent)
            Field(
                "Počet kusů", countText,
                { countText = it.filter { ch -> ch.isDigit() } },
                pal, accent, placeholder = "0", numeric = true,
            )
            if (targets.isEmpty()) {
                Text("Nejdřív přidej účet. Peníze nemá kam přijít.", fontSize = 13.sp, color = pal.sub)
            } else {
                Text("KAM PENÍZE PŘIJDOU?", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { t ->
                        val active = t.id == selected
                        val c = if (t.kind == PocketKind.CASH) AppColors.cash else categoryColor(PocketKind.ACCOUNT, t.category)
                        Row(
                            Modifier
                                .clip(CircleShape)
                                .background(if (active) c.copy(alpha = 0.18f) else pal.card)
                                .border(1.5.dp, if (active) c else pal.border, CircleShape)
                                .clickable { selected = t.id }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Marker(t.kind, c, 12.dp)
                            Spacer(Modifier.width(7.dp))
                            Text(t.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = pal.text, maxLines = 1)
                        }
                    }
                }
            }
            Field(
                "Částka (Kč, prázdné = počet × 1 200 Kč)", amountText,
                { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } },
                pal, accent, placeholder = "0", numeric = true,
            )
            if (!amountOk) Text("Částka není platné číslo.", fontSize = 12.sp, color = AppColors.expense)
            Field("Poznámka (volitelná)", note, { note = it }, pal, accent, placeholder = "Poznámka…")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Prodat", accent, pal, modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val n = count ?: return@AppButton
                        val to = selected ?: return@AppButton
                        val amount = if (amountText.isBlank()) null else Fmt.parseKc(amountText) ?: return@AppButton
                        val res = store.call {
                            sellStock(n, to, amount, note.trim(), System.currentTimeMillis())
                        }
                        if (res != null) {
                            store.message("Prodáno.")
                            onDismiss()
                        }
                    },
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
