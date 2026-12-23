package cz.knendlik.finapp.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.data.Group
import cz.knendlik.finapp.data.Screen
import cz.knendlik.finapp.data.Store
import uniffi.finapp_core.PocketKind

/**
 * Spodní menu podle staré appky: Home, levá skupina, prostřední skupina, velké +, pravá skupina.
 * Skupiny se rozbalí jako malý seznam nad tlačítkem.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BottomBar(
    store: Store,
    pal: Palette,
    dark: Boolean,
    openGroup: Group?,
    onGroup: (Group?) -> Unit,
    onPlus: (expense: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val screen = store.screen
    val accent = AppColors.green
    val iconTint = if (dark) Color.White else Color(0xFF111827)
    val inactiveBg = if (dark) Color(0xFF1E2235) else Color.White
    val activeBorder = if (dark) Color.White else Color.Black

    Box(modifier) {
        Column(Modifier.fillMaxWidth().background(pal.menu)) {
            Box(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(4.dp)
                    .clip(CircleShape).background(accent),
            )
            Row(
                Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                // Home
                NavButton(
                    active = screen == Screen.Home,
                    onClick = { store.go(Screen.Home); onGroup(null) },
                    accent = accent, inactiveBg = inactiveBg, activeBorder = activeBorder,
                ) {
                    ScreenGlyph(Screen.Home, if (screen == Screen.Home && !dark) Color.White else iconTint, 27.dp, dark, white = true)
                }

                // Levá skupina
                GroupButton(Group.Left, store, pal, dark, openGroup, onGroup, iconTint, inactiveBg, activeBorder)

                // Prostřední skupina
                GroupButton(Group.Mid, store, pal, dark, openGroup, onGroup, iconTint, inactiveBg, activeBorder)

                // Plus
                Box(Modifier.width(88.dp).height(80.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .offset(y = (-14).dp)
                            .size(82.dp)
                            .clip(CircleShape)
                            .background(accent)
                            .border(2.5.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                            .combinedClickable(onClick = { onPlus(false) }, onLongClick = { onPlus(true) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Normal)
                    }
                }

                // Pravá skupina
                GroupButton(Group.Right, store, pal, dark, openGroup, onGroup, iconTint, inactiveBg, activeBorder)
            }
        }

        // Rozbalená skupina nad lištou.
        if (openGroup != null && openGroup != Group.Home) {
            val items = Screen.entries.filter { it.group == openGroup }
            val align = when (openGroup) {
                Group.Left -> Alignment.TopStart
                Group.Mid -> Alignment.TopCenter
                Group.Right -> Alignment.TopEnd
                else -> Alignment.TopCenter
            }
            val popupHeight = items.size * 44 + (items.size - 1) * 6 + 16
            Column(
                Modifier
                    .align(align)
                    .padding(horizontal = 10.dp)
                    .offset(y = (-(popupHeight + 6)).dp)
                    .width(178.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(pal.menu)
                    .border(2.dp, accent, RoundedCornerShape(18.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items.forEach { item ->
                    val active = item == screen
                    val c = item.color(dark)
                    Row(
                        Modifier
                            .fillMaxWidth().height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (active && !dark) c.copy(alpha = 0.11f) else Color.Transparent)
                            .border(1.5.dp, if (active) c else accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .clickable { store.go(item); onGroup(null) }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScreenGlyph(item, if (active) c else iconTint, 20.dp, dark)
                        Box(Modifier.width(10.dp))
                        Text(
                            item.title,
                            fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.Black else FontWeight.Bold,
                            color = if (dark) Color.White else Color(0xFF374151),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupButton(
    group: Group,
    store: Store,
    pal: Palette,
    dark: Boolean,
    openGroup: Group?,
    onGroup: (Group?) -> Unit,
    iconTint: Color,
    inactiveBg: Color,
    activeBorder: Color,
) {
    val screen = store.screen
    val inGroup = screen.group == group
    NavButton(
        active = inGroup || openGroup == group,
        accent = if (inGroup) screen.color(dark) else AppColors.green,
        inactiveBg = inactiveBg,
        activeBorder = activeBorder,
        onClick = { onGroup(if (openGroup == group) null else group) },
    ) {
        if (inGroup && screen.pocketKind() == null) {
            ScreenGlyph(screen, iconTint, 26.dp, dark)
        } else if (inGroup) {
            val kind = screen.pocketKind() ?: PocketKind.CASH
            Marker(kind, if (dark) Color.White else Color.White, 22.dp)
        } else {
            Icon(Icons.Default.Menu, null, tint = iconTint, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun NavButton(
    active: Boolean,
    accent: Color,
    inactiveBg: Color,
    activeBorder: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) accent else inactiveBg)
            .border(1.5.dp, if (active) activeBorder else AppColors.green.copy(alpha = 0.27f), RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
