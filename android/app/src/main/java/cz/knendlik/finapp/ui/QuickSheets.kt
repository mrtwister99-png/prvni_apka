package cz.knendlik.finapp.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Calc
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.NoteKind
import kotlin.math.abs

/** Co je otevřené jako rychlé gesto: kalkulačka zdola nebo poznámka shora. */
sealed interface QuickSheet {
    data object Calculator : QuickSheet
    data object QuickNote : QuickSheet
}

/**
 * Gesta na obrazovce: zdola nahoru = kalkulačka, shora dolů = rychlá poznámka,
 * doleva/doprava = předchozí a další stránka. Gesta neblokují posouvání obsahu.
 */
fun Modifier.appGestures(
    enabled: Boolean,
    onCalculator: () -> Unit,
    onQuickNote: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
): Modifier = this.pointerInput(enabled) {
    if (!enabled) return@pointerInput
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position
        val height = size.height.toFloat()
        var last = start
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            last = change.position
            if (!change.pressed) {
                val dx = last.x - start.x
                val dy = last.y - start.y
                val ax = abs(dx)
                val ay = abs(dy)
                val dist = 110.dp.toPx()
                when {
                    ax > ay * 1.5f && ax > dist -> if (dx < 0) onLeft() else onRight()
                    ay > ax * 1.2f && ay > dist -> {
                        if (dy < 0 && start.y > height * 0.72f) onCalculator()
                        else if (dy > 0 && start.y < 170.dp.toPx()) onQuickNote()
                    }
                }
                break
            }
        }
    }
}

/** Obrazovka, když je appka zamčená. Data jsou skrytá. */
@Composable
fun LockedScreen(pal: Palette, onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(12.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppCard(AppColors.expense, pal) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Heading("Zamčeno", AppColors.expense, pal.text, 24.sp)
                Spacer(Modifier.height(10.dp))
                Text(
                    "!!?!  !!?!  !!?!",
                    fontSize = 26.sp, fontWeight = FontWeight.Black, color = pal.text,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Data jsou skrytá. Odemkni otiskem nebo PINem telefonu.",
                    fontSize = 13.sp, color = pal.sub, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                AppButton("Odemknout", AppColors.green, pal, onClick = onUnlock, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorSheet(store: Store, pal: Palette, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var expr by remember { mutableStateOf("") }
    val result = remember(expr) { Calc.evaluate(expr) }
    val resultText = result?.let { Calc.format(it) } ?: ""
    val accent = AppColors.green

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Rychlá kalkulačka", fontSize = 20.sp, fontWeight = FontWeight.Black, color = accent)
            // Displej
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(pal.card)
                    .border(1.5.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    Text(
                        if (expr.isEmpty()) "0" else expr,
                        fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pal.sub,
                        maxLines = 1, textAlign = TextAlign.End,
                    )
                    Text(
                        if (resultText.isEmpty()) " " else "= $resultText",
                        fontSize = 30.sp, fontWeight = FontWeight.Black, color = pal.text,
                        maxLines = 1, textAlign = TextAlign.End,
                    )
                }
            }
            val keys = listOf(
                listOf("C", "⌫", "(", ")"),
                listOf("7", "8", "9", "÷"),
                listOf("4", "5", "6", "×"),
                listOf("1", "2", "3", "−"),
                listOf("0", ",", "=", "+"),
            )
            keys.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key ->
                        val isOp = key in setOf("÷", "×", "−", "+", "=", "C", "⌫", "(", ")")
                        val isEquals = key == "="
                        Box(
                            Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isEquals -> accent
                                        isOp -> accent.copy(alpha = 0.12f)
                                        else -> pal.card
                                    },
                                )
                                .border(
                                    1.5.dp,
                                    if (isEquals) accent else accent.copy(alpha = 0.3f),
                                    RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    when (key) {
                                        "C" -> expr = ""
                                        "⌫" -> if (expr.isNotEmpty()) expr = expr.dropLast(1)
                                        "=" -> if (resultText.isNotEmpty()) expr = resultText
                                        else -> expr += key
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                key,
                                fontSize = if (isEquals) 24.sp else 19.sp,
                                fontWeight = FontWeight.Black,
                                color = if (isEquals) Color.White else if (isOp) accent else pal.text,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zavřít", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Zkopírovat výsledek", accent, pal,
                    enabled = resultText.isNotEmpty(),
                    modifier = Modifier.weight(1.4f),
                    onClick = {
                        if (resultText.isNotEmpty()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Výsledek", resultText))
                            store.message("Výsledek zkopírován.")
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickNoteSheet(store: Store, pal: Palette, onDismiss: () -> Unit) {
    val accent = AppColors.green
    var kind by remember { mutableStateOf(NoteKind.NOTE) }
    var title by remember { mutableStateOf("") }
    val canSave = title.isNotBlank()

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = pal.bg) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Rychle, než zapomeneš", fontSize = 20.sp, fontWeight = FontWeight.Black, color = accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val noteColor = Color(0xFFBC8400)
                val taskColor = Color(0xFF7A02BF)
                Row(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (kind == NoteKind.NOTE) noteColor else pal.card)
                        .border(1.5.dp, noteColor, RoundedCornerShape(12.dp))
                        .clickable { kind = NoteKind.NOTE },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) { Text("Poznámka", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (kind == NoteKind.NOTE) Color.White else noteColor) }
                Row(
                    Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (kind == NoteKind.TASK) taskColor else pal.card)
                        .border(1.5.dp, taskColor, RoundedCornerShape(12.dp))
                        .clickable { kind = NoteKind.TASK },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) { Text("Úkol", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (kind == NoteKind.TASK) Color.White else taskColor) }
            }
            Field("Nadpis", title, { title = it }, pal, accent, placeholder = "Na co nezapomenout…")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Zrušit", pal.sub, pal, onClick = onDismiss, modifier = Modifier.weight(1f), filled = false)
                AppButton(
                    "Uložit", accent, pal, modifier = Modifier.weight(1f), enabled = canSave,
                    onClick = {
                        val res = store.call { addNote(kind, title.trim(), "") }
                        if (res != null) {
                            store.message(if (kind == NoteKind.TASK) "Úkol přidán." else "Poznámka přidána.")
                            onDismiss()
                        }
                    },
                )
            }
        }
    }
}
