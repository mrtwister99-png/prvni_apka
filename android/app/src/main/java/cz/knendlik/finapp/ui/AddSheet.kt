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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.NewMovement
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.SortOrder

/** Rychlé přidání příjmu (klepnutí na +) nebo výdaje (podržení +) na Home. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(store: Store, pal: Palette, dark: Boolean, expense: Boolean, onDismiss: () -> Unit) {
    val tick = store.tick
    val pockets = remember(tick) {
        listOf(PocketKind.CASH, PocketKind.ACCOUNT, PocketKind.GOAL).flatMap { kind ->
            runCatching { store.core.pockets(kind, SortOrder.OLDEST) }.getOrNull().orEmpty()
        }
    }
    var selected by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(pockets) {
        if (selected == null || pockets.none { it.pocket.id == selected }) {
            selected = pockets.firstOrNull()?.pocket?.id
        }
    }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    val accent = if (expense) AppColors.expense else AppColors.income
    val amount = Fmt.parseKc(amountText)
    val canSave = title.isNotBlank() && amount != null && selected != null

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (expense) "Přidat výdaj" else "Přidat příjem",
                fontSize = 22.sp, fontWeight = FontWeight.Black, color = accent,
            )
            Text(
                if (expense) "Odkud peníze odešly?" else "Kam peníze přišly?",
                fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp,
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pockets.forEach { pb ->
                    val id = pb.pocket.id
                    val active = id == selected
                    val c = pb.pocket.kind.color(dark)
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(if (active) c.copy(alpha = 0.18f) else pal.card)
                            .border(1.5.dp, if (active) c else pal.border, CircleShape)
                            .clickable { selected = id }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Marker(pb.pocket.kind, c, 12.dp)
                        Spacer(Modifier.width(7.dp))
                        Text(pb.pocket.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = pal.text)
                    }
                }
            }
            Field("Název", title, { title = it }, pal, accent, placeholder = "Popis…")
            Field("Poznámka (volitelná)", note, { note = it }, pal, accent, placeholder = "Poznámka…")
            Field("Částka (Kč)", amountText, { amountText = it.filter { ch -> ch.isDigit() || ch == ',' || ch == '.' } }, pal, accent, placeholder = "0", numeric = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Přidat", accent, pal, modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val id = selected ?: return@AppButton
                        val value = amount ?: return@AppButton
                        val result = store.call {
                            addMovement(
                                NewMovement(
                                    fromId = if (expense) id else null,
                                    toId = if (expense) null else id,
                                    amount = value,
                                    title = title.trim(),
                                    note = note.trim(),
                                    at = System.currentTimeMillis(),
                                ),
                            )
                        }
                        if (result != null) {
                            store.message(if (expense) "Výdaj přidán." else "Příjem přidán.")
                            onDismiss()
                        }
                    },
                )
            }
            Box(Modifier.height(4.dp))
        }
    }
}
