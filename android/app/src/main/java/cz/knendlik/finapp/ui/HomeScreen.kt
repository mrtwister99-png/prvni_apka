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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import cz.knendlik.finapp.data.periodRange
import uniffi.finapp_core.MovementView
import uniffi.finapp_core.Overview
import uniffi.finapp_core.PocketKind

@Composable
fun HomeScreen(store: Store, pal: Palette, dark: Boolean) {
    val tick = store.tick
    val period = store.period
    val overview = remember(tick, period) {
        val (from, to) = periodRange(period)
        runCatching { store.core.overview(from, to) }.getOrNull()
    }
    val accent = Screen.Home.color(dark)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (overview == null) {
            AppCard(accent, pal) {
                Text("Data se nepodařilo načíst.", color = pal.sub, fontSize = 14.sp)
            }
            return@Column
        }

        // Přehled
        AppCard(accent, pal) {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Heading("Přehled", accent, pal.text, 26.sp)
                    Box(
                        Modifier.size(32.dp).clip(CircleShape)
                            .background(accent.copy(alpha = 0.07f))
                            .border(1.dp, accent.copy(alpha = 0.4f), CircleShape)
                            .clickable { store.cyclePeriod() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(period.key, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
                Spacer(Modifier.height(8.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Hotovost
                    Column(
                        Modifier.weight(1.05f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(AppColors.cash.copy(alpha = 0.1f))
                            .border(1.dp, pal.border, RoundedCornerShape(20.dp))
                            .clickable { store.go(Screen.Hotovost) }
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Marker(PocketKind.CASH, AppColors.cash, 14.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Hotovost", fontSize = 16.sp, fontWeight = FontWeight.Black, color = pal.text)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            Fmt.plusKc(overview.cash),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            color = if (overview.cash >= 0) AppColors.cash else AppColors.expense,
                            modifier = Modifier.align(Alignment.End),
                        )
                    }
                    // Účty, Dluhy, Cíle
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        MiniPill("Účty", overview.accounts, PocketKind.ACCOUNT, dark, pal) { store.go(Screen.Ucty) }
                        MiniPill("Dluhy", overview.debts, PocketKind.DEBTOR, dark, pal) { store.go(Screen.Dluhy) }
                        MiniPill("Cíle", overview.goals, PocketKind.GOAL, dark, pal) { store.go(Screen.Cile) }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).clip(CircleShape).background(accent.copy(alpha = 0.3f)))
                Spacer(Modifier.height(10.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PeriodPill("PŘÍJMY", "+${Fmt.kc(overview.income)}", AppColors.income, pal.text, pal.sub, Modifier.weight(1f)) {
                        store.go(Screen.Stats)
                    }
                    PeriodPill("VÝDAJE", "-${Fmt.kc(overview.expense)}", AppColors.expense, pal.text, pal.sub, Modifier.weight(1f)) {
                        store.go(Screen.Stats)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "*${period.label}*",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        Box(Modifier.fillMaxWidth().height(3.dp).background(accent))

        // Poslední záznamy
        AppCard(accent, pal) {
            Column {
                Heading("Poslední záznamy", accent, pal.text, 22.sp)
                Spacer(Modifier.height(6.dp))
                if (overview.recent.isEmpty()) {
                    Text("Zatím žádné záznamy.", color = pal.sub, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                } else {
                    overview.recent.forEach { item -> RecentRow(item, pal, dark) }
                }
            }
        }
    }
}

@Composable
private fun MiniPill(
    label: String,
    value: Long,
    kind: PocketKind,
    dark: Boolean,
    pal: Palette,
    onClick: () -> Unit,
) {
    val c = kind.color(dark)
    Row(
        Modifier.fillMaxWidth()
            .clip(CircleShape)
            .background(c.copy(alpha = 0.1f))
            .border(1.dp, pal.border, CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Marker(kind, c, 12.dp)
            Spacer(Modifier.width(8.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Black, color = pal.text)
        }
        Text(
            Fmt.plusKc(value),
            fontSize = 13.sp,
            fontWeight = FontWeight.Black,
            color = if (value >= 0) AppColors.income else AppColors.expense,
        )
    }
}

@Composable
private fun PeriodPill(
    label: String,
    value: String,
    color: Color,
    textColor: Color,
    subColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.1f))
            .border(1.dp, Color(0x14192414), CircleShape)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Black, color = subColor)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = color)
    }
}

@Composable
private fun RecentRow(item: MovementView, pal: Palette, dark: Boolean) {
    val m = item.movement
    val kind = item.from?.kind ?: item.to?.kind ?: PocketKind.CASH
    val isIncome = m.fromId == null
    val isExpense = m.toId == null
    val amountColor = when {
        isIncome -> AppColors.income
        isExpense -> AppColors.expense
        else -> pal.sub
    }
    val amountText = when {
        isIncome -> "+${Fmt.kc(m.amount)}"
        isExpense -> "-${Fmt.kc(m.amount)}"
        else -> Fmt.kc(m.amount)
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
            Marker(kind, kind.color(dark), 13.dp)
        }
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(m.title, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = pal.text, maxLines = 1)
            val path = buildString {
                append(item.from?.name ?: "Příjem")
                append(" → ")
                append(item.to?.name ?: "Výdaj")
            }
            Text("${Fmt.dateTime(m.at)} · $path", fontSize = 11.sp, color = pal.sub, maxLines = 1)
        }
        Text(amountText, fontSize = 13.sp, fontWeight = FontWeight.Black, color = amountColor)
    }
}
