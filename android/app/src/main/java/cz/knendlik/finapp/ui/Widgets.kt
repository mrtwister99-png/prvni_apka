package cz.knendlik.finapp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.knendlik.finapp.R
import cz.knendlik.finapp.data.Group
import cz.knendlik.finapp.data.Screen
import uniffi.finapp_core.PocketKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Nadpis velkými písmeny; poslední písmeno podtržené není – jako ve staré appce.
 */
@Composable
fun Heading(text: String, accent: Color, color: Color, size: TextUnit = 26.sp) {
    val raw = text.uppercase()
    val styled = buildAnnotatedString {
        if (raw.length > 1) {
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline, color = color)) {
                append(raw.dropLast(1))
            }
            withStyle(SpanStyle(color = color)) { append(raw.takeLast(1)) }
        } else {
            withStyle(SpanStyle(color = color)) { append(raw) }
        }
    }
    Text(
        text = styled,
        fontSize = size,
        fontWeight = FontWeight.Black,
        color = color,
        maxLines = 1,
    )
}

/** Značka druhu kapsy: hvězda, kolečko, trojúhelník, čtverec. */
@Composable
fun Marker(kind: PocketKind, color: Color, size: Dp = 13.dp, outline: Color = Color.Black) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        when (kind) {
            PocketKind.CASH -> {
                val path = Path()
                val cx = w / 2f
                val cy = h / 2f
                val outer = w / 2f
                val inner = outer * 0.45f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) outer else inner
                    val angle = -PI / 2 + i * PI / 5
                    val x = cx + (r * cos(angle)).toFloat()
                    val y = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
                drawPath(path, outline, style = Stroke(width = 0.3.dp.toPx()))
            }
            PocketKind.ACCOUNT -> {
                drawCircle(color, radius = w / 2f * 0.9f)
                drawCircle(outline, radius = w / 2f * 0.9f, style = Stroke(width = 0.3.dp.toPx()))
            }
            PocketKind.DEBTOR -> {
                val path = Path().apply {
                    moveTo(w / 2f, 0f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path, color)
                drawPath(path, outline, style = Stroke(width = 0.3.dp.toPx()))
            }
            PocketKind.GOAL -> {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.06f, h * 0.06f),
                    size = Size(w * 0.88f, h * 0.88f),
                    cornerRadius = CornerRadius(w * 0.12f),
                )
                drawRoundRect(
                    color = outline,
                    topLeft = Offset(w * 0.06f, h * 0.06f),
                    size = Size(w * 0.88f, h * 0.88f),
                    cornerRadius = CornerRadius(w * 0.12f),
                    style = Stroke(width = 0.3.dp.toPx()),
                )
            }
        }
    }
}

/** Přepínač kategorie ve tvaru značky; vypnutý je vybledlý. */
@Composable
fun CategoryToggle(kind: PocketKind, color: Color, active: Boolean, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size + 8.dp).clip(RoundedCornerShape(10.dp)).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Marker(kind, if (active) color else color.copy(alpha = 0.22f), size)
    }
}

/** Obrázková ikona ze staré appky; tint = null znamená původní barvy. */
@Composable
fun IconRes(res: Int, tint: Color?, size: Dp) {
    Image(
        painter = painterResource(res),
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = tint?.let { ColorFilter.tint(it) },
    )
}

/** PNG ikona obrazovky ze staré appky. */
fun screenIconRes(screen: Screen, dark: Boolean): Int = when (screen) {
    Screen.Home -> if (dark) R.drawable.homedark else R.drawable.home_finish2
    Screen.Hotovost -> R.drawable.love
    Screen.Stats -> R.drawable.statistika_transparent
    Screen.Ucty -> R.drawable.ucty_finish_transparent
    Screen.Dluhy -> R.drawable.dluhy_transparent
    Screen.Cile -> R.drawable.cile_transparent
    Screen.Poznamky -> R.drawable.poznamky_transparent
    Screen.Nastaveni -> R.drawable.nastaveni_transparent
}

/** Ikona obrazovky: v hlavičce PNG ze staré appky, v nabídce značka pro peněžní sekce. */
@Composable
fun ScreenGlyph(screen: Screen, color: Color, size: Dp, dark: Boolean, white: Boolean = false, tint: Boolean = true) {
    val kind = screen.pocketKind()
    if (kind != null && !white) {
        Marker(kind, if (white) color else screen.color(dark), size)
        return
    }
    IconRes(screenIconRes(screen, dark), if (tint) color else null, size)
}

/** Ikona skupiny ve spodním menu, když v ní není otevřená stránka. */
@Composable
fun GroupGlyph(group: Group, color: Color, size: Dp) {
    val res = when (group) {
        Group.Home -> R.drawable.home_finish
        Group.Right -> R.drawable.nastaveni_transparent
        Group.Left, Group.Mid -> R.drawable.menu_transparent
    }
    IconRes(res, color, size)
}

/** Slunce (světlý motiv) nebo měsíc (tmavý motiv). */
@Composable
fun ThemeGlyph(dark: Boolean, color: Color, buttonBg: Color, size: Dp = 28.dp) {
    IconRes(if (dark) R.drawable.moon_last else R.drawable.slunicko, null, size)
}

/** Jednořádkové pole s popiskem nahoře. */
@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    pal: Palette,
    accent: Color,
    placeholder: String = "",
    numeric: Boolean = false,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = pal.sub, letterSpacing = 0.5.sp)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(pal.card)
                .border(1.5.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                decorationBox = { inner ->
                    if (value.isEmpty()) Text(placeholder, color = pal.sub.copy(alpha = 0.7f), fontSize = 16.sp)
                    inner()
                },
            )
        }
    }
}

/** Vyplněné nebo obrysové tlačítko. */
@Composable
fun AppButton(
    text: String,
    color: Color,
    pal: Palette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) color.copy(alpha = if (enabled) 1f else 0.4f) else pal.card)
            .border(1.5.dp, color.copy(alpha = if (enabled) 0.6f else 0.25f), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = if (filled) Color.White else color,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

/** Karta s rámem v barvě stránky. */
@Composable
fun AppCard(accent: Color, pal: Palette, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(pal.card)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        content()
    }
}
