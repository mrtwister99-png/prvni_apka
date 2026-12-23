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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Screen
import cz.knendlik.finapp.data.Store
import cz.knendlik.finapp.system.Backup
import uniffi.finapp_core.Closing
import uniffi.finapp_core.TrashItem
import uniffi.finapp_core.TrashKind

private fun trashKindLabel(kind: TrashKind): String = when (kind) {
    TrashKind.POCKET -> "Kapsa"
    TrashKind.MOVEMENT -> "Pohyb"
    TrashKind.STOCK_MOVE -> "Sklad"
    TrashKind.NOTE -> "Poznámka"
}

private fun trashKindColor(kind: TrashKind): Color = when (kind) {
    TrashKind.POCKET -> AppColors.account
    TrashKind.MOVEMENT -> AppColors.income
    TrashKind.STOCK_MOVE -> Color(0xFF92400E)
    TrashKind.NOTE -> Color(0xFFBC8400)
}

@Composable
private fun SectionTitle(text: String, pal: Palette) {
    Text(
        text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = pal.sub,
        letterSpacing = 0.7.sp,
        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
    )
}

@Composable
fun SettingsScreen(
    store: Store,
    backup: Backup,
    pal: Palette,
    dark: Boolean,
    onPickFolder: () -> Unit,
    onRestore: () -> Unit,
    onLock: () -> Unit,
) {
    val tick = store.tick
    val period = store.period
    val accent = Screen.Nastaveni.color(dark)
    val folderName = remember(tick) { backup.folderName() }
    val count = remember(tick) { backup.backupFiles().size }
    val trash = remember(tick) { runCatching { store.core.trash() }.getOrNull().orEmpty() }
    val closings = remember(tick) { runCatching { store.core.closings() }.getOrNull().orEmpty() }
    var confirmEmpty by remember { mutableStateOf(false) }
    var closingToDelete by remember { mutableStateOf<Closing?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Zálohy
        AppCard(accent, pal) {
            Column {
                Heading("Zálohy", accent, pal.text, 22.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    if (folderName != null) "Složka: $folderName · záloh: $count / 30"
                    else "Složka pro zálohy zatím není vybraná.",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = pal.text,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Záloha je čitelný soubor JSON. Appka se zálohuje sama při odchodu, když se něco změnilo. Drží se posledních 30 souborů.",
                    fontSize = 13.sp, color = pal.sub,
                )
                Spacer(Modifier.height(14.dp))
                AppButton(
                    if (folderName == null) "Vybrat složku pro zálohy" else "Změnit složku pro zálohy",
                    accent, pal, onClick = onPickFolder, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                AppButton(
                    "Zálohovat teď", accent, pal,
                    onClick = { backup.backupNow(); store.refresh() },
                    modifier = Modifier.fillMaxWidth(), filled = false, enabled = folderName != null,
                )
                Spacer(Modifier.height(8.dp))
                AppButton(
                    "Obnovit ze zálohy", AppColors.expense, pal, onClick = onRestore,
                    modifier = Modifier.fillMaxWidth(), filled = false,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Před obnovením se uloží současný stav. Záloha není šifrovaná.",
                    fontSize = 12.sp, color = pal.sub,
                )
            }
        }

        // Koš
        SectionTitle("Data", pal)
        AppCard(accent, pal) {
            Column {
                Heading("Koš", accent, pal.text, 22.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (trash.isEmpty()) "Koš je prázdný." else "Položek v koši: ${trash.size}",
                    fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.sub,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Co smažeš, jde do koše. Odtud to vrátíš zpátky, nebo koš vysypeš natrvalo.",
                    fontSize = 12.sp, color = pal.sub,
                )
                if (trash.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        trash.forEach { item -> TrashRow(item, pal) { store.call { restore(item.kind, item.id) }; store.message("Vráceno zpět.") } }
                    }
                    Spacer(Modifier.height(10.dp))
                    AppButton(
                        "Vysypat koš", AppColors.expense, pal,
                        onClick = { confirmEmpty = true },
                        modifier = Modifier.fillMaxWidth(), filled = false,
                    )
                }
            }
        }

        // Uzávěrky
        AppCard(accent, pal) {
            Column {
                Heading("Uzávěrky", accent, pal.text, 22.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Uloží souhrn období. Záznamy zůstávají.",
                    fontSize = 12.sp, color = pal.sub,
                )
                Spacer(Modifier.height(10.dp))
                AppButton(
                    "Uložit období (${period.label})", accent, pal,
                    onClick = {
                        val (from, to) = store.range()
                        val start = from ?: 0L
                        val end = to ?: (System.currentTimeMillis() + 1)
                        val res = store.call { saveClosing(start, end) }
                        if (res != null) store.message("Uzávěrka uložena.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                if (closings.isEmpty()) {
                    Text("Zatím žádná uzávěrka.", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.sub)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        closings.forEach { c -> ClosingRow(c, pal) { closingToDelete = c } }
                    }
                }
            }
        }

        // Zámek
        AppCard(accent, pal) {
            Column {
                Heading("Zámek", accent, pal.text, 22.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Appku zamkneš tlačítkem zámku vpravo nahoře v hlavičce. Data se skryjí a odemkneš je otiskem nebo PINem telefonu.",
                    fontSize = 13.sp, color = pal.sub,
                )
                Spacer(Modifier.height(12.dp))
                AppButton("Zamknout teď", accent, pal, onClick = onLock, modifier = Modifier.fillMaxWidth(), filled = false)
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            containerColor = pal.bg,
            title = { Text("Vysypat koš?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = AppColors.expense) },
            text = { Text("Všechny položky v koši se nenávratně smažou.", fontSize = 14.sp, color = pal.text) },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    val res = store.call { emptyTrash() }
                    if (res != null) store.message("Koš vysypán.")
                }) { Text("Vysypat", color = AppColors.expense, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmpty = false }) { Text("Zrušit", color = pal.sub, fontWeight = FontWeight.Bold) }
            },
        )
    }

    val deleting = closingToDelete
    if (deleting != null) {
        AlertDialog(
            onDismissRequest = { closingToDelete = null },
            containerColor = pal.bg,
            title = { Text("Smazat uzávěrku?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = AppColors.expense) },
            text = { Text("Uzávěrka ${Fmt.date(deleting.fromMs)} – ${Fmt.date(deleting.toMs)} se smaže. Záznamy zůstanou.", fontSize = 14.sp, color = pal.text) },
            confirmButton = {
                TextButton(onClick = {
                    closingToDelete = null
                    val res = store.call { deleteClosing(deleting.id) }
                    if (res != null) store.message("Uzávěrka smazána.")
                }) { Text("Smazat", color = AppColors.expense, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { closingToDelete = null }) { Text("Zrušit", color = pal.sub, fontWeight = FontWeight.Bold) }
            },
        )
    }
}

@Composable
private fun TrashRow(item: TrashItem, pal: Palette, onRestore: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.card)
            .border(1.dp, trashKindColor(item.kind).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(trashKindColor(item.kind)))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1)
            val meta = buildString {
                append(trashKindLabel(item.kind))
                append(" · ")
                append(Fmt.dateTime(item.deletedAt))
                val amount = item.amount
                if (amount != null) {
                    append(" · ")
                    append(Fmt.plusKc(amount))
                }
            }
            Text(meta, fontSize = 11.sp, color = pal.sub, maxLines = 1)
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(pal.card)
                .border(1.2.dp, AppColors.green, RoundedCornerShape(10.dp))
                .clickable { onRestore() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text("Obnovit", fontSize = 12.sp, fontWeight = FontWeight.Black, color = AppColors.green)
        }
    }
}

@Composable
private fun ClosingRow(c: Closing, pal: Palette, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(pal.bg.copy(alpha = 0.5f))
            .border(1.dp, pal.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                "${Fmt.date(c.fromMs)} – ${Fmt.date(c.toMs)}",
                fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1,
            )
            Text(
                "Příjmy +${Fmt.kc(c.income)} · Výdaje -${Fmt.kc(c.expense)} · Sklad ${Fmt.kc(c.stockValue)}",
                fontSize = 11.sp, color = pal.sub,
            )
            Text("Uloženo: ${Fmt.dateTime(c.savedAt)}", fontSize = 11.sp, color = pal.sub)
        }
        Box(
            Modifier
                .size(28.dp)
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
fun PlaceholderScreen(screen: Screen, pal: Palette, dark: Boolean) {
    val accent = screen.color(dark)
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        AppCard(accent, pal) {
            Column {
                Heading(screen.title, accent, pal.text, 22.sp)
                Spacer(Modifier.height(10.dp))
                Text("Tahle část ještě není hotová.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = pal.sub)
            }
        }
    }
}
