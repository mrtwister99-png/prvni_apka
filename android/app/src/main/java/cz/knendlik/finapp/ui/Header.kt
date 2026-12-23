package cz.knendlik.finapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Header(
    store: Store,
    pal: Palette,
    dark: Boolean,
    locked: Boolean = false,
    onLock: () -> Unit = {},
) {
    val screen = store.screen
    val accent = screen.color(dark)
    val iconColor = if (dark) Color.White else Color(0xFF111827)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            now = System.currentTimeMillis()
        }
    }

    val clock = remember(now) { SimpleDateFormat("H:mm", Locale.forLanguageTag("cs-CZ")).format(Date(now)) }

    Column(Modifier.fillMaxWidth().background(pal.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(92.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(54.dp).clip(RoundedCornerShape(15.dp)).background(accent),
                contentAlignment = Alignment.Center,
            ) {
                ScreenGlyph(screen, Color.White, 30.dp, dark, white = true)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Heading(screen.title, accent, if (dark) Color.White else Color(0xFF111827), 26.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Fmt.date(now), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.sub)
                    Spacer(Modifier.width(12.dp))
                    Text(clock, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = pal.sub)
                }
            }
            val btnBg = if (dark) Color(0xFF1E2235) else Color.White
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(btnBg)
                        .border(1.5.dp, accent.copy(alpha = 0.33f), RoundedCornerShape(11.dp))
                        .clickable(enabled = !locked) { store.toggleDark() },
                    contentAlignment = Alignment.Center,
                ) {
                    ThemeGlyph(dark, iconColor, btnBg)
                }
                // Zámek: zamkne appku, nebo ji nechá odemknout.
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (locked) AppColors.expense.copy(alpha = 0.25f) else btnBg)
                        .border(
                            1.5.dp,
                            if (locked) AppColors.expense else accent.copy(alpha = 0.33f),
                            RoundedCornerShape(11.dp),
                        )
                        .clickable { onLock() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = if (locked) "Odemknout" else "Zamknout",
                        tint = if (locked) AppColors.expense else iconColor,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Box(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}
