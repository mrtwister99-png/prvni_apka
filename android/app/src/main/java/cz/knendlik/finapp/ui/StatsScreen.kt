package cz.knendlik.finapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Fmt
import cz.knendlik.finapp.data.Screen
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.PocketKind
import uniffi.finapp_core.StatGroup
import java.util.Locale

private fun kindLabel(kind: PocketKind): String = when (kind) {
    PocketKind.CASH -> "Hotovost"
    PocketKind.ACCOUNT -> "Účty"
    PocketKind.DEBTOR -> "Dluhy"
    PocketKind.GOAL -> "Cíle"
}

private fun groupColor(g: StatGroup): Color = when (g.kind) {
    PocketKind.CASH -> AppColors.cash
    else -> categoryColor(g.kind, g.category.toInt())
}

private fun groupLabel(g: StatGroup): String = kindLabel(g.kind)

/** Statistika: příjmy a výdaje za období podle druhu kapsy. Čísla počítá jádro. */
@Composable
fun StatsScreen(store: Store, pal: Palette, dark: Boolean) {
    val tick = store.tick
    val period = store.period
    val accent = Screen.Stats.color(dark)
    val (fromMs, toMs) = remember(period) { store.range() }
    val stats = remember(tick, period) {
        runCatching { store.core.stats(fromMs, toMs) }.getOrNull()
    }
    var pie by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Ovládání: typ grafu a období
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChartChip("Sloupy", !pie, accent, pal) { pie = false }
            Spacer(Modifier.width(8.dp))
            ChartChip("Koláč", pie, accent, pal) {
                pie = true
                store.stockStepPie()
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

        if (stats == null) {
            AppCard(accent, pal) { Text("Statistiku se nepodařilo načíst.", color = pal.sub, fontSize = 14.sp) }
            return@Column
        }

        // Příjmy
        AppCard(AppColors.income, pal) {
            Column {
                Text("PŘÍJMY", fontSize = 12.sp, fontWeight = FontWeight.Black, color = AppColors.income, letterSpacing = 0.5.sp)
                Spacer(Modifier.height(4.dp))
                Text(Fmt.kc(stats.income), fontSize = 28.sp, fontWeight = FontWeight.Black, color = pal.text)
                Spacer(Modifier.height(12.dp))
                StatChart(stats.incomeGroups, pie, pal)
                Spacer(Modifier.height(6.dp))
                Text(
                    "*${period.label}*",
                    fontSize = 12.sp, fontWeight = FontWeight.Black, color = AppColors.income,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }

        // Výdaje
        AppCard(AppColors.expense, pal) {
            Column {
                Text("VÝDAJE", fontSize = 12.sp, fontWeight = FontWeight.Black, color = AppColors.expense, letterSpacing = 0.5.sp)
                Spacer(Modifier.height(4.dp))
                Text(Fmt.kc(stats.expense), fontSize = 28.sp, fontWeight = FontWeight.Black, color = pal.text)
                Spacer(Modifier.height(12.dp))
                StatChart(stats.expenseGroups, pie, pal)
                Spacer(Modifier.height(6.dp))
                Text(
                    "*${period.label}*",
                    fontSize = 12.sp, fontWeight = FontWeight.Black, color = AppColors.expense,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }

        // Bilance
        AppCard(accent, pal) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("Bilance", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pal.sub)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (stats.balance >= 0) "+${Fmt.kc(stats.balance)}" else "-${Fmt.kc(-stats.balance)}",
                    fontSize = 30.sp, fontWeight = FontWeight.Black,
                    color = if (stats.balance >= 0) AppColors.income else AppColors.expense,
                )
            }
        }
    }
}

@Composable
private fun ChartChip(label: String, active: Boolean, color: Color, pal: Palette, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) color.copy(alpha = 0.16f) else pal.card)
            .border(1.dp, if (active) color else color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (active) color else pal.sub)
    }
}

@Composable
private fun StatChart(groups: List<StatGroup>, pie: Boolean, pal: Palette) {
    if (groups.isEmpty()) {
        Text(
            "Žádná data.",
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = pal.sub,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            textAlign = TextAlign.Center,
        )
        return
    }
    val max = groups.maxOf { it.amount }.coerceAtLeast(1L)
    if (!pie) {
        // Sloupce
        Row(
            Modifier.fillMaxWidth().height(150.dp).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            groups.forEach { g ->
                val fraction = (g.amount.toDouble() / max.toDouble()).coerceIn(0.02, 1.0).toFloat()
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(Fmt.kc(g.amount), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = pal.sub, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height((104 * fraction).dp + 3.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(groupColor(g)),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        groupLabel(g),
                        fontSize = 10.sp, fontWeight = FontWeight.Bold, color = pal.sub,
                        maxLines = 1, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    } else {
        // Koláč a legenda
        val total = groups.sumOf { it.amount }.coerceAtLeast(1L)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(132.dp)) {
                var start = -90f
                groups.forEach { g ->
                    val sweep = (g.amount.toDouble() / total.toDouble() * 360.0).toFloat()
                    drawArc(
                        color = groupColor(g),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = true,
                    )
                    start += sweep
                }
                drawCircle(pal.card, radius = size.minDimension * 0.28f)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.forEach { g ->
                    val percent = g.amount.toDouble() / total.toDouble() * 100.0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(11.dp).clip(RoundedCornerShape(3.dp)).background(groupColor(g)))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(groupLabel(g), fontSize = 12.sp, fontWeight = FontWeight.Black, color = pal.text, maxLines = 1)
                            Text(
                                "${Fmt.kc(g.amount)} (${String.format(Locale.forLanguageTag("cs-CZ"), "%.1f", percent)} %)",
                                fontSize = 10.sp, color = pal.sub, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
