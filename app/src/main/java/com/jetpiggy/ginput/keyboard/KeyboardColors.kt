package com.jetpiggy.ginput.keyboard

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.jetpiggy.ginput.settings.CustomThemeSettings
import com.jetpiggy.ginput.settings.KeyboardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class KeyboardColors(
    /** 鍵盤和候選列的底色。 */
    val background: Color,
    /** 字母鍵、數字鍵、空白鍵和「，」「。」。 */
    val key: Color,
    /** Shift、Delete、Emoji、123、Enter；也用作首選字的底色。 */
    val functionKey: Color,
    /** 按下時的底色：所有按鍵、候選字和工具列。 */
    val pressedKey: Color,
    /** 主標示、按鍵圖示和候選字。 */
    val label: Color,
    /** 角落小字、工具列和候選列最右的按鈕。 */
    val secondaryLabel: Color,
    /** 記憶字的文字顏色（配合各鍵盤主題的配色方案）。 */
    val remembered: Color,
    /** 記憶字的底色（配合各鍵盤主題的淺色／深色配色），候選列和候選字格都用。 */
    val rememberedChip: Color,
    /** 「空白鍵選中文」模式下，首選字剛好是記憶字時的底色；和首選字的灰底一樣比一般的底色突出一級。 */
    val rememberedChipMarked: Color,
    /** 按鍵底部 1dp 的實色陰影。 */
    val keyShadow: Color,
    /** 候選列的分隔線。 */
    val divider: Color,
    /** 大寫鎖定時 Shift 鍵的底色和圖示。 */
    val accent: Color,
    val onAccent: Color,
    /** 單次大寫時 Shift 鍵的底色和圖示。 */
    val accentSoft: Color,
    val onAccentSoft: Color,
    /** 按鍵放大預覽的底色；深色時比按鍵亮一級。 */
    val preview: Color,
    /** 漸變主題的底色，鋪滿整個鍵盤；這時 background 是漸變最上面的顏色。純色主題是 null。 */
    val gradient: KeyboardGradient? = null,
    /** 磨砂玻璃主題的材質光澤和邊框；非玻璃主題是 null。 */
    val glass: KeyboardGlass? = null,
    /** 自訂主題的相片背景與遮罩；沒有相片時是 null。 */
    val photo: KeyboardPhotoBackground? = null,
) {
    /**
     * 鍵盤底部導航列的圖示（收起鍵盤、切換輸入法等）用深色：鍵盤最底的底色夠淺，深色圖示比白色的對比高。
     * 漸變主題看最後一個色位，因為漸變由上到下或由左上到右下；相片背景則按遮罩深淺決定。
     */
    val darkNavigationIcons: Boolean
        get() = when {
            photo != null -> !photo.darkScrim
            else -> (gradient?.colors?.last() ?: background).luminance() > DARK_ICON_LUMINANCE
        }
}

/** 自訂主題的相片背景：已解碼的圖片加上一層半透明遮罩，確保文字清晰易讀。 */
@Immutable
data class KeyboardPhotoBackground(
    val image: ImageBitmap,
    val scrimAlpha: Float,
    val darkScrim: Boolean,
)

/** WCAG 的相對亮度高過這個值，黑色比白色的對比高。 */
private const val DARK_ICON_LUMINANCE = 0.179f

/**
 * 漸變的底色：色位平均分佈，角度跟 CSS 的 linear-gradient（180 是由上到下，135 是由左上到右下）。
 * 半透明的按鍵疊在上面，讓漸變透出來。
 */
@Immutable
data class KeyboardGradient(val angle: Float, val colors: List<Color>) {

    /** 鋪滿 size 時漸變線的起點和終點：和 CSS 一樣穿過中心，兩端剛好碰到最遠的兩個角。 */
    fun line(size: Size): Pair<Offset, Offset> {
        val radians = Math.toRadians(angle.toDouble())
        val direction = Offset(sin(radians).toFloat(), -cos(radians).toFloat())
        val half = (abs(size.width * direction.x) + abs(size.height * direction.y)) / 2
        return size.center - direction * half to size.center + direction * half
    }
}

/**
 * 磨砂玻璃的材質光澤：按鍵頂部的高光、細緻邊框（由左上到右下），以及背景的柔和光暈。
 */
@Immutable
data class KeyboardGlass(
    /** 按鍵上半部的柔和高光（由上往下漸淡至透明）。 */
    val sheen: Color,
    /** 按鍵邊框左上角的亮面高光。 */
    val borderTop: Color,
    /** 按鍵邊框右下角的柔和收邊。 */
    val borderBottom: Color,
    /** 鍵盤頂部邊緣的一線玻璃反光。 */
    val topRim: Color,
    /** 鍵盤背景左上方的柔和霧面光暈。 */
    val glowPrimary: Color,
    /** 鍵盤背景右下方的柔和霧面光暈。 */
    val glowSecondary: Color,
)

/** 一套主題的淺色和深色兩組顏色。 */
private class ThemePalette(val light: KeyboardColors, val dark: KeyboardColors)

// 各主題的顏色按 Claude Design 的「GInput 鍵盤設計稿」（GInput Keyboard Themes 頁，2026-10-11）。
// 「預設」是原來的冷灰配鈷藍；各主題的記憶字底色與文字顏色皆貼合該主題的淺色／深色主色調，
// 文字對底色（rememberedChip、rememberedChipMarked）至少 4.5:1（「高對比」至少 7:1），和候選列底色有明顯分別。
// 2026-11 加的 20 套按設計稿「GInput 新主題 20 套」的 themes.json；記憶字同樣貼合各主題配色並保證對比。
// 漸變主題的 background 是漸變最上面的顏色；半透明的顏色疊在底色上，對比按每個色位計算。
// 改了顏色要跑 KeyboardColorsTest，確認對比仍然合格。

private val DefaultPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE6E8EC),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFFC8CDD4),
        pressedKey = Color(0xFFB4BAC3),
        label = Color(0xFF1B1B1F),
        secondaryLabel = Color(0xFF5E636B),
        remembered = Color(0xFF1E40AF),
        rememberedChip = Color(0xFFDBEAFE),
        rememberedChipMarked = Color(0xFFBFDBFE),
        keyShadow = Color(0xFFABB1BA),
        divider = Color(0xFFBCC1C9),
        accent = Color(0xFF2F62D1),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFD4E0FA),
        onAccentSoft = Color(0xFF1D4CB3),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF17181B),
        key = Color(0xFF3A3B40),
        functionKey = Color(0xFF2A2B30),
        pressedKey = Color(0xFF55575D),
        label = Color(0xFFE6E6EA),
        secondaryLabel = Color(0xFFA8ACB3),
        remembered = Color(0xFF93C5FD),
        rememberedChip = Color(0xFF1A3154),
        rememberedChipMarked = Color(0xFF244370),
        keyShadow = Color(0xFF0C0D0F),
        divider = Color(0xFF3F4147),
        accent = Color(0xFF8FB2FF),
        onAccent = Color(0xFF0D1B3D),
        accentSoft = Color(0xFF2B3A5C),
        onAccentSoft = Color(0xFFB5CBFF),
        preview = Color(0xFF4A4B51),
    ),
)

private val MilkTeaPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE8DED1),
        key = Color(0xFFFCF8F2),
        functionKey = Color(0xFFD3C2AE),
        pressedKey = Color(0xFFB9A48D),
        label = Color(0xFF2A1F17),
        secondaryLabel = Color(0xFF6B5A4B),
        remembered = Color(0xFF6E3614),
        rememberedChip = Color(0xFFF3DEC8),
        rememberedChipMarked = Color(0xFFE7C6A5),
        keyShadow = Color(0xFFC2B19C),
        divider = Color(0xFFCDBDA9),
        accent = Color(0xFF7A4626),
        onAccent = Color(0xFFFFF6EA),
        accentSoft = Color(0xFFF2C2A2),
        onAccentSoft = Color(0xFF6B3414),
        preview = Color(0xFFFCF8F2),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1B1511),
        key = Color(0xFF3D3229),
        functionKey = Color(0xFF29211B),
        pressedKey = Color(0xFF5A4A3E),
        label = Color(0xFFF1E7DB),
        secondaryLabel = Color(0xFFB9A999),
        remembered = Color(0xFFF2C99D),
        rememberedChip = Color(0xFF3D2818),
        rememberedChipMarked = Color(0xFF523620),
        keyShadow = Color(0xFF0B0806),
        divider = Color(0xFF45392F),
        accent = Color(0xFFEBD5B5),
        onAccent = Color(0xFF3A2414),
        accentSoft = Color(0xFF5A3A2A),
        onAccentSoft = Color(0xFFF2C4A2),
        preview = Color(0xFF4D4035),
    ),
)

private val TramPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE6E2CF),
        key = Color(0xFFFCFAF1),
        functionKey = Color(0xFFCCC6AC),
        pressedKey = Color(0xFFB1AA8D),
        label = Color(0xFF16221B),
        secondaryLabel = Color(0xFF5A6157),
        remembered = Color(0xFF144A2E),
        rememberedChip = Color(0xFFCFE5D2),
        rememberedChipMarked = Color(0xFFB4D4B8),
        keyShadow = Color(0xFFBAB49A),
        divider = Color(0xFFC6C0A6),
        accent = Color(0xFF1D5A3B),
        onAccent = Color(0xFFFBF6E3),
        accentSoft = Color(0xFFC8E3CE),
        onAccentSoft = Color(0xFF16492D),
        preview = Color(0xFFFCFAF1),
    ),
    dark = KeyboardColors(
        background = Color(0xFF0F1713),
        key = Color(0xFF27342D),
        functionKey = Color(0xFF18211C),
        pressedKey = Color(0xFF405048),
        label = Color(0xFFEEEAD9),
        secondaryLabel = Color(0xFFAAB4A9),
        remembered = Color(0xFF98E0B2),
        rememberedChip = Color(0xFF163524),
        rememberedChipMarked = Color(0xFF1F4A33),
        keyShadow = Color(0xFF050806),
        divider = Color(0xFF2F3C35),
        accent = Color(0xFF86CFA2),
        onAccent = Color(0xFF0E2A1B),
        accentSoft = Color(0xFF1F4231),
        onAccentSoft = Color(0xFFA9DFBB),
        preview = Color(0xFF35443C),
    ),
)

private val HarbourPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFD5E2F0),
        key = Color(0xFFF6FAFF),
        functionKey = Color(0xFFAFC4DB),
        pressedKey = Color(0xFF93A9C2),
        label = Color(0xFF0F1B2A),
        secondaryLabel = Color(0xFF4A5A6C),
        remembered = Color(0xFF6B4200),
        rememberedChip = Color(0xFFF7E4BA),
        rememberedChipMarked = Color(0xFFEDD093),
        keyShadow = Color(0xFFA0B4CA),
        divider = Color(0xFFAABED4),
        accent = Color(0xFFA2690E),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF5DDB0),
        onAccentSoft = Color(0xFF6A4100),
        preview = Color(0xFFF6FAFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF0B1220),
        key = Color(0xFF22304A),
        functionKey = Color(0xFF131D30),
        pressedKey = Color(0xFF36476A),
        label = Color(0xFFE3EAF5),
        secondaryLabel = Color(0xFFA2B0C6),
        remembered = Color(0xFFF6CD7C),
        rememberedChip = Color(0xFF382B12),
        rememberedChipMarked = Color(0xFF4D3B19),
        keyShadow = Color(0xFF03060C),
        divider = Color(0xFF26334A),
        accent = Color(0xFFF2B85B),
        onAccent = Color(0xFF231600),
        accentSoft = Color(0xFF41371F),
        onAccentSoft = Color(0xFFF3CF8A),
        preview = Color(0xFF2E3D5A),
    ),
)

private val SakuraPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFEFE2E4),
        key = Color(0xFFFFF9FA),
        functionKey = Color(0xFFD5C6C8),
        pressedKey = Color(0xFFBDABAE),
        label = Color(0xFF2B1A1F),
        secondaryLabel = Color(0xFF6E5960),
        remembered = Color(0xFF802345),
        rememberedChip = Color(0xFFFAD4E1),
        rememberedChipMarked = Color(0xFFF4B9CE),
        keyShadow = Color(0xFFCDB8BC),
        divider = Color(0xFFD7C3C7),
        accent = Color(0xFFB0456A),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF9C2D4),
        onAccentSoft = Color(0xFF7A2445),
        preview = Color(0xFFFFF9FA),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1B1416),
        key = Color(0xFF3C2F34),
        functionKey = Color(0xFF2A2125),
        pressedKey = Color(0xFF59474E),
        label = Color(0xFFF4E7EB),
        secondaryLabel = Color(0xFFC0AAB1),
        remembered = Color(0xFFF7BDD0),
        rememberedChip = Color(0xFF44212E),
        rememberedChipMarked = Color(0xFF5B2C3E),
        keyShadow = Color(0xFF0B0607),
        divider = Color(0xFF45363C),
        accent = Color(0xFFF2A9C0),
        onAccent = Color(0xFF3A0F1F),
        accentSoft = Color(0xFF58303F),
        onAccentSoft = Color(0xFFF6C6D5),
        preview = Color(0xFF4C3C42),
    ),
)

private val NeonPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE3DCEB),
        key = Color(0xFFFCFAFF),
        functionKey = Color(0xFFCBC0DC),
        pressedKey = Color(0xFFAC9EC3),
        label = Color(0xFF17121F),
        secondaryLabel = Color(0xFF594F69),
        remembered = Color(0xFF00545E),
        rememberedChip = Color(0xFFC4F0F4),
        rememberedChipMarked = Color(0xFF9CE2E8),
        keyShadow = Color(0xFFB5A9C7),
        divider = Color(0xFFC0B4D2),
        accent = Color(0xFFC0157A),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFC3ECEF),
        onAccentSoft = Color(0xFF005A63),
        preview = Color(0xFFFCFAFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF000000),
        key = Color(0xFF26222F),
        functionKey = Color(0xFF110F15),
        pressedKey = Color(0xFF3F394B),
        label = Color(0xFFF2EEF8),
        secondaryLabel = Color(0xFFACA6B9),
        remembered = Color(0xFF6CF0F8),
        rememberedChip = Color(0xFF073238),
        rememberedChipMarked = Color(0xFF0D4750),
        keyShadow = Color(0xFF0D0B11),
        divider = Color(0xFF2A2632),
        accent = Color(0xFFFF4FB0),
        onAccent = Color(0xFF2A0019),
        accentSoft = Color(0xFF003B41),
        onAccentSoft = Color(0xFF5CE6EE),
        preview = Color(0xFF322D3D),
    ),
)

private val SunsetPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFFFCB94),
        key = Color(0xB8FFFFFF),
        functionKey = Color(0x5CFFFFFF),
        pressedKey = Color(0xFFE8AEBB),
        label = Color(0xFF2A1630),
        secondaryLabel = Color(0xFF5B3150),
        remembered = Color(0xFF731E4F),
        rememberedChip = Color(0xFFFBD6E4),
        rememberedChipMarked = Color(0xFFF5BBD1),
        keyShadow = Color(0x476B2C4F),
        divider = Color(0x386B2C4F),
        accent = Color(0xFF8A2D6B),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFFBD6DF),
        onAccentSoft = Color(0xFF7A2352),
        preview = Color(0xFFFFF7F2),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFFFFCB94), Color(0xFFF6A7A6), Color(0xFFCDA6DB))),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1F1336),
        key = Color(0x21FFFFFF),
        functionKey = Color(0x38000000),
        pressedKey = Color(0x42FFFFFF),
        label = Color(0xFFFCEEE6),
        secondaryLabel = Color(0xFFD9B9BA),
        remembered = Color(0xFFFFC099),
        rememberedChip = Color(0xFF4A2130),
        rememberedChipMarked = Color(0xFF612C3F),
        keyShadow = Color(0x73000000),
        divider = Color(0x24FFFFFF),
        accent = Color(0xFFFFA06C),
        onAccent = Color(0xFF2C0F10),
        accentSoft = Color(0xFF55263F),
        onAccentSoft = Color(0xFFFFC5A3),
        preview = Color(0xFF5E3A58),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFF1F1336), Color(0xFF3B1838), Color(0xFF5C2421))),
    ),
)

private val AuroraPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFCBF1E2),
        key = Color(0xB2FFFFFF),
        functionKey = Color(0x57FFFFFF),
        pressedKey = Color(0xFFB9C4E6),
        label = Color(0xFF141F36),
        secondaryLabel = Color(0xFF454F6B),
        remembered = Color(0xFF0A4F4B),
        rememberedChip = Color(0xFFC0F0E4),
        rememberedChipMarked = Color(0xFF9CE4D2),
        keyShadow = Color(0x3D2A3566),
        divider = Color(0x332A3566),
        accent = Color(0xFF0E6B66),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFC5EDE3),
        onAccentSoft = Color(0xFF0A4E4A),
        preview = Color(0xFFF8FBFF),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFFCBF1E2), Color(0xFFD3DAF6), Color(0xFFE4D0F2))),
    ),
    dark = KeyboardColors(
        background = Color(0xFF0C3A3B),
        key = Color(0x1CFFFFFF),
        functionKey = Color(0x38000000),
        pressedKey = Color(0x3DFFFFFF),
        label = Color(0xFFE8F4F6),
        secondaryLabel = Color(0xFFA9BCD0),
        remembered = Color(0xFF84F0D6),
        rememberedChip = Color(0xFF0D393A),
        rememberedChipMarked = Color(0xFF144F50),
        keyShadow = Color(0x73000000),
        divider = Color(0x21FFFFFF),
        accent = Color(0xFF6BE3C6),
        onAccent = Color(0xFF03251F),
        accentSoft = Color(0xFF183F55),
        onAccentSoft = Color(0xFF94EEDA),
        preview = Color(0xFF2B3F63),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFF0C3A3B), Color(0xFF0F2347), Color(0xFF25164B))),
    ),
)

private val SeaSaltPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFCBE6FA),
        key = Color(0xBDFFFFFF),
        functionKey = Color(0x61FFFFFF),
        pressedKey = Color(0xFFABD3E6),
        label = Color(0xFF0E2433),
        secondaryLabel = Color(0xFF3F5868),
        remembered = Color(0xFF0E4A7D),
        rememberedChip = Color(0xFFC2E1FA),
        rememberedChipMarked = Color(0xFFA1CFF5),
        keyShadow = Color(0x3D1D4D66),
        divider = Color(0x331D4D66),
        accent = Color(0xFF1468A8),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFC6E4FA),
        onAccentSoft = Color(0xFF0F4E80),
        preview = Color(0xFFFBFEFF),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFFCBE6FA), Color(0xFFD2F5E6))),
    ),
    dark = KeyboardColors(
        background = Color(0xFF0A1E3B),
        key = Color(0x1FFFFFFF),
        functionKey = Color(0x38000000),
        pressedKey = Color(0x40FFFFFF),
        label = Color(0xFFE6F4F8),
        secondaryLabel = Color(0xFFA3C4CF),
        remembered = Color(0xFF8CCBFF),
        rememberedChip = Color(0xFF10324F),
        rememberedChipMarked = Color(0xFF18466D),
        keyShadow = Color(0x73000000),
        divider = Color(0x21FFFFFF),
        accent = Color(0xFF72BCFF),
        onAccent = Color(0xFF04203D),
        accentSoft = Color(0xFF163E5E),
        onAccentSoft = Color(0xFFA9D6FF),
        preview = Color(0xFF25485C),
        gradient = KeyboardGradient(angle = 180f, colors = listOf(Color(0xFF0A1E3B), Color(0xFF0A3A40))),
    ),
)

private val HoloPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFF9D1E5),
        key = Color(0xADFFFFFF),
        functionKey = Color(0x57FFFFFF),
        pressedKey = Color(0xFFD2C3EA),
        label = Color(0xFF221D38),
        secondaryLabel = Color(0xFF524A6A),
        remembered = Color(0xFF3F2D9E),
        rememberedChip = Color(0xFFE2DAFC),
        rememberedChipMarked = Color(0xFFCCC0FA),
        keyShadow = Color(0x3D4A3D7A),
        divider = Color(0x334A3D7A),
        accent = Color(0xFF5A47C8),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE0D8FB),
        onAccentSoft = Color(0xFF3F2E9E),
        preview = Color(0xFFFFFCFF),
        gradient = KeyboardGradient(angle = 135f, colors = listOf(Color(0xFFF9D1E5), Color(0xFFD4DDFB), Color(0xFFCDF3E5))),
    ),
    dark = KeyboardColors(
        background = Color(0xFF3B2242),
        key = Color(0x1FFFFFFF),
        functionKey = Color(0x38000000),
        pressedKey = Color(0x40FFFFFF),
        label = Color(0xFFF4EEFA),
        secondaryLabel = Color(0xFFC9C1D9),
        remembered = Color(0xFFD8C7FF),
        rememberedChip = Color(0xFF312452),
        rememberedChipMarked = Color(0xFF43326E),
        keyShadow = Color(0x73000000),
        divider = Color(0x21FFFFFF),
        accent = Color(0xFFC8B4FF),
        onAccent = Color(0xFF231545),
        accentSoft = Color(0xFF3F2F5E),
        onAccentSoft = Color(0xFFE2D6FF),
        preview = Color(0xFF3E3A62),
        gradient = KeyboardGradient(angle = 135f, colors = listOf(Color(0xFF3B2242), Color(0xFF1F2A4B), Color(0xFF173C38))),
    ),
)

private val RedWhiteBluePalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFDCE2EC),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFF7499D8),
        pressedKey = Color(0xFF6489CD),
        label = Color(0xFF0A1022),
        secondaryLabel = Color(0xFF3F4A60),
        remembered = Color(0xFF9B161F),
        rememberedChip = Color(0xFFFAD6D8),
        rememberedChipMarked = Color(0xFFF5B8BC),
        keyShadow = Color(0xFFA9B6CB),
        divider = Color(0xFFB9C4D6),
        accent = Color(0xFFD3242E),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFC8D7F2),
        onAccentSoft = Color(0xFF1B3E86),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF111317),
        key = Color(0xFF2E323B),
        functionKey = Color(0xFF1F3F8F),
        pressedKey = Color(0xFF4A4F5B),
        label = Color(0xFFF3F5FA),
        secondaryLabel = Color(0xFFAEB5C4),
        remembered = Color(0xFFFFA6AA),
        rememberedChip = Color(0xFF451B1F),
        rememberedChipMarked = Color(0xFF5C242A),
        keyShadow = Color(0xFF050608),
        divider = Color(0xFF2E323A),
        accent = Color(0xFFFF5A61),
        onAccent = Color(0xFF2A0004),
        accentSoft = Color(0xFF4A2328),
        onAccentSoft = Color(0xFFFFC9CC),
        preview = Color(0xFF424754),
    ),
)

private val ChaChaanTengPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFBFE3D2),
        key = Color(0xFFFBF6EA),
        functionKey = Color(0xFFF2C3CB),
        pressedKey = Color(0xFFDDA5B1),
        label = Color(0xFF1E2A25),
        secondaryLabel = Color(0xFF4A5751),
        remembered = Color(0xFF0B524A),
        rememberedChip = Color(0xFFDCF5EC),
        rememberedChipMarked = Color(0xFFBEEAD9),
        keyShadow = Color(0xFF9CC7B4),
        divider = Color(0xFFA3CDBA),
        accent = Color(0xFF0F6A61),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFFFD9DE),
        onAccentSoft = Color(0xFF8C2441),
        preview = Color(0xFFFBF6EA),
    ),
    dark = KeyboardColors(
        background = Color(0xFF0E2A26),
        key = Color(0xFF27413C),
        functionKey = Color(0xFF4A2A35),
        pressedKey = Color(0xFF3E5A54),
        label = Color(0xFFF3EEE4),
        secondaryLabel = Color(0xFFB2C6BF),
        remembered = Color(0xFF8CE8CD),
        rememberedChip = Color(0xFF103D35),
        rememberedChipMarked = Color(0xFF185449),
        keyShadow = Color(0xFF061512),
        divider = Color(0xFF244039),
        accent = Color(0xFF7FD8BF),
        onAccent = Color(0xFF06291F),
        accentSoft = Color(0xFF5C3141),
        onAccentSoft = Color(0xFFF7B9C6),
        preview = Color(0xFF36524C),
    ),
)

private val TempleStreetPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFF2E6D0),
        key = Color(0xFFFCF7EC),
        functionKey = Color(0xFFF0C2B0),
        pressedKey = Color(0xFFDDA48E),
        label = Color(0xFF2A1410),
        secondaryLabel = Color(0xFF664238),
        remembered = Color(0xFF6E4100),
        rememberedChip = Color(0xFFFBE6A8),
        rememberedChipMarked = Color(0xFFF5D57D),
        keyShadow = Color(0xFFD1BC9E),
        divider = Color(0xFFDCC8AA),
        accent = Color(0xFFC9361C),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF7DA8E),
        onAccentSoft = Color(0xFF6A4300),
        preview = Color(0xFFFCF7EC),
    ),
    dark = KeyboardColors(
        background = Color(0xFF120C0B),
        key = Color(0xFF2D1B18),
        functionKey = Color(0xFF5C1515),
        pressedKey = Color(0xFF4A302B),
        label = Color(0xFFF8ECDC),
        secondaryLabel = Color(0xFFC7AE99),
        remembered = Color(0xFFFFE082),
        rememberedChip = Color(0xFF45310C),
        rememberedChipMarked = Color(0xFF5C4212),
        keyShadow = Color(0xFF000000),
        divider = Color(0xFF3A2420),
        accent = Color(0xFFEDBE2F),
        onAccent = Color(0xFF2A1C00),
        accentSoft = Color(0xFF4A3410),
        onAccentSoft = Color(0xFFFFD9A0),
        preview = Color(0xFF3D2722),
    ),
)

private val TaiOPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFBDC9CF),
        key = Color(0xFFF4F1EC),
        functionKey = Color(0xFFE3B497),
        pressedKey = Color(0xFFC99878),
        label = Color(0xFF1B2328),
        secondaryLabel = Color(0xFF454F55),
        remembered = Color(0xFF7D2F0E),
        rememberedChip = Color(0xFFF7D8C4),
        rememberedChipMarked = Color(0xFFF0BFA0),
        keyShadow = Color(0xFF97A6AE),
        divider = Color(0xFF9FAEB6),
        accent = Color(0xFFA7451B),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF4CDB4),
        onAccentSoft = Color(0xFF7A3110),
        preview = Color(0xFFF4F1EC),
    ),
    dark = KeyboardColors(
        background = Color(0xFF131B20),
        key = Color(0xFF2C3A41),
        functionKey = Color(0xFF4B2D20),
        pressedKey = Color(0xFF45545C),
        label = Color(0xFFECEFF0),
        secondaryLabel = Color(0xFFA9B6BC),
        remembered = Color(0xFFF7B48B),
        rememberedChip = Color(0xFF422518),
        rememberedChipMarked = Color(0xFF593322),
        keyShadow = Color(0xFF05090B),
        divider = Color(0xFF2A363C),
        accent = Color(0xFFEC8A55),
        onAccent = Color(0xFF2A1003),
        accentSoft = Color(0xFF3D5562),
        onAccentSoft = Color(0xFFF7B791),
        preview = Color(0xFF3B4A52),
    ),
)

private val TaroPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFEFE8EE),
        key = Color(0xFFFFFDFA),
        functionKey = Color(0xFFD3BEEA),
        pressedKey = Color(0xFFBBA0DA),
        label = Color(0xFF24182F),
        secondaryLabel = Color(0xFF5C4C6B),
        remembered = Color(0xFF4C2A8A),
        rememberedChip = Color(0xFFE7D9FA),
        rememberedChipMarked = Color(0xFFD4BEF5),
        keyShadow = Color(0xFFD4C8D8),
        divider = Color(0xFFD6CCDC),
        accent = Color(0xFF6D47AE),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE6D7F8),
        onAccentSoft = Color(0xFF4C2B8A),
        preview = Color(0xFFFFFDFA),
    ),
    dark = KeyboardColors(
        background = Color(0xFF211A2C),
        key = Color(0xFF3F3459),
        functionKey = Color(0xFF2C2339),
        pressedKey = Color(0xFF594C75),
        label = Color(0xFFF3ECFA),
        secondaryLabel = Color(0xFFBDB0CF),
        remembered = Color(0xFFDBC2FF),
        rememberedChip = Color(0xFF382957),
        rememberedChipMarked = Color(0xFF4B3873),
        keyShadow = Color(0xFF0D0913),
        divider = Color(0xFF3A3049),
        accent = Color(0xFFC8A7F7),
        onAccent = Color(0xFF25124A),
        accentSoft = Color(0xFF47366A),
        onAccentSoft = Color(0xFFDCC8FF),
        preview = Color(0xFF4E4269),
    ),
)

private val MatchaPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE1E8C3),
        key = Color(0xFFFFFDF4),
        functionKey = Color(0xFFC5D398),
        pressedKey = Color(0xFFADBE7C),
        label = Color(0xFF1E2410),
        secondaryLabel = Color(0xFF4F583A),
        remembered = Color(0xFF3B5408),
        rememberedChip = Color(0xFFDCEAA8),
        rememberedChipMarked = Color(0xFFC8DC84),
        keyShadow = Color(0xFFB7C394),
        divider = Color(0xFFC1CDA0),
        accent = Color(0xFF58761A),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE3EEC0),
        onAccentSoft = Color(0xFF3E5609),
        preview = Color(0xFFFFFDF4),
    ),
    dark = KeyboardColors(
        background = Color(0xFF16190F),
        key = Color(0xFF343B21),
        functionKey = Color(0xFF23281A),
        pressedKey = Color(0xFF4B5432),
        label = Color(0xFFF1F2E2),
        secondaryLabel = Color(0xFFB6BC9C),
        remembered = Color(0xFFD2E889),
        rememberedChip = Color(0xFF2D3816),
        rememberedChipMarked = Color(0xFF3E4D1F),
        keyShadow = Color(0xFF070805),
        divider = Color(0xFF30362A),
        accent = Color(0xFFBFD76E),
        onAccent = Color(0xFF1C2606),
        accentSoft = Color(0xFF3B4520),
        onAccentSoft = Color(0xFFD5E89A),
        preview = Color(0xFF434B2C),
    ),
)

private val MangoSagoPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFFCE7BE),
        key = Color(0xFFFFFDF7),
        functionKey = Color(0xFFF7CE74),
        pressedKey = Color(0xFFE8B451),
        label = Color(0xFF2E1D06),
        secondaryLabel = Color(0xFF6A4A1E),
        remembered = Color(0xFF8C1D35),
        rememberedChip = Color(0xFFFCD6DE),
        rememberedChipMarked = Color(0xFFF7B9C6),
        keyShadow = Color(0xFFE6C886),
        divider = Color(0xFFEDCF8E),
        accent = Color(0xFFC9405C),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFFBD3D9),
        onAccentSoft = Color(0xFF8C2038),
        preview = Color(0xFFFFFDF7),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1E160A),
        key = Color(0xFF3E2F17),
        functionKey = Color(0xFF2B200F),
        pressedKey = Color(0xFF58442A),
        label = Color(0xFFFBF0DE),
        secondaryLabel = Color(0xFFC9B38E),
        remembered = Color(0xFFFFC46B),
        rememberedChip = Color(0xFF472E0E),
        rememberedChipMarked = Color(0xFF5E3E14),
        keyShadow = Color(0xFF0A0703),
        divider = Color(0xFF3A2D18),
        accent = Color(0xFFFFA733),
        onAccent = Color(0xFF2E1A00),
        accentSoft = Color(0xFF55283A),
        onAccentSoft = Color(0xFFF8B6C2),
        preview = Color(0xFF4E3C20),
    ),
)

private val BlackSesamePalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFCFCAC5),
        key = Color(0xFFEEEAE6),
        functionKey = Color(0xFFB4ADA7),
        pressedKey = Color(0xFF9C948E),
        label = Color(0xFF1C1917),
        secondaryLabel = Color(0xFF4A4440),
        remembered = Color(0xFF362E29),
        rememberedChip = Color(0xFFE3DCD5),
        rememberedChipMarked = Color(0xFFD2C8BE),
        keyShadow = Color(0xFFAEA7A1),
        divider = Color(0xFFB5AEA8),
        accent = Color(0xFF37312D),
        onAccent = Color(0xFFF3EEE9),
        accentSoft = Color(0xFFE0D9D2),
        onAccentSoft = Color(0xFF3D3631),
        preview = Color(0xFFF6F3F0),
    ),
    dark = KeyboardColors(
        background = Color(0xFF151312),
        key = Color(0xFF302C2A),
        functionKey = Color(0xFF221F1E),
        pressedKey = Color(0xFF4A4542),
        label = Color(0xFFEDE8E3),
        secondaryLabel = Color(0xFFABA39C),
        remembered = Color(0xFFE8DFD5),
        rememberedChip = Color(0xFF36302C),
        rememberedChipMarked = Color(0xFF4A423D),
        keyShadow = Color(0xFF050404),
        divider = Color(0xFF2C2826),
        accent = Color(0xFFD8CFC6),
        onAccent = Color(0xFF1E1A17),
        accentSoft = Color(0xFF3E3834),
        onAccentSoft = Color(0xFFE3DAD1),
        preview = Color(0xFF3E3936),
    ),
)

private val DeepSeaPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFC4DEDF),
        key = Color(0xFFEFF8F7),
        functionKey = Color(0xFF93BEC1),
        pressedKey = Color(0xFF7FAAAE),
        label = Color(0xFF0A2226),
        secondaryLabel = Color(0xFF3B5458),
        remembered = Color(0xFF084352),
        rememberedChip = Color(0xFFC6E9F2),
        rememberedChipMarked = Color(0xFFA6DCEB),
        keyShadow = Color(0xFF9DBFC1),
        divider = Color(0xFFA3C4C6),
        accent = Color(0xFF0D4E5B),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFC2E6EE),
        onAccentSoft = Color(0xFF0B4250),
        preview = Color(0xFFEFF8F7),
    ),
    dark = KeyboardColors(
        background = Color(0xFF031A1F),
        key = Color(0xFF0F3238),
        functionKey = Color(0xFF08252A),
        pressedKey = Color(0xFF1E4A53),
        label = Color(0xFFE2F2F3),
        secondaryLabel = Color(0xFF97B9BE),
        remembered = Color(0xFF8CE0FA),
        rememberedChip = Color(0xFF0B3642),
        rememberedChipMarked = Color(0xFF124B5C),
        keyShadow = Color(0xFF000608),
        divider = Color(0xFF123137),
        accent = Color(0xFF5FC6E9),
        onAccent = Color(0xFF02202C),
        accentSoft = Color(0xFF0E3E4D),
        onAccentSoft = Color(0xFF9EDFF5),
        preview = Color(0xFF1A434A),
    ),
)

private val MaplePalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFEACDAE),
        key = Color(0xFFFFF7EC),
        functionKey = Color(0xFFD59D6E),
        pressedKey = Color(0xFFC0855A),
        label = Color(0xFF2B160C),
        secondaryLabel = Color(0xFF64402C),
        remembered = Color(0xFF7D181D),
        rememberedChip = Color(0xFFF7CFC8),
        rememberedChipMarked = Color(0xFFF0B4AA),
        keyShadow = Color(0xFFCFAA84),
        divider = Color(0xFFD7B590),
        accent = Color(0xFF9C2228),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF5C8BC),
        onAccentSoft = Color(0xFF7E1C1C),
        preview = Color(0xFFFFF7EC),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1C110C),
        key = Color(0xFF3C251A),
        functionKey = Color(0xFF2A1911),
        pressedKey = Color(0xFF573829),
        label = Color(0xFFF7E8DC),
        secondaryLabel = Color(0xFFC4A693),
        remembered = Color(0xFFFFAB94),
        rememberedChip = Color(0xFF4A2018),
        rememberedChipMarked = Color(0xFF632C21),
        keyShadow = Color(0xFF080402),
        divider = Color(0xFF3A251B),
        accent = Color(0xFFEE5D40),
        onAccent = Color(0xFF2A0600),
        accentSoft = Color(0xFF4E2617),
        onAccentSoft = Color(0xFFF7AC85),
        preview = Color(0xFF4E3225),
    ),
)

private val FirstSnowPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFF1F5F9),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFFD8E3EE),
        pressedKey = Color(0xFFC0CFDE),
        label = Color(0xFF13202D),
        secondaryLabel = Color(0xFF4E5D6C),
        remembered = Color(0xFF1E4E70),
        rememberedChip = Color(0xFFD5EAF7),
        rememberedChipMarked = Color(0xFFB8DAF0),
        keyShadow = Color(0xFFC9D6E2),
        divider = Color(0xFFD3DDE7),
        accent = Color(0xFF3F7598),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFD9EAF6),
        onAccentSoft = Color(0xFF24597C),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1E242C),
        key = Color(0xFF3B4552),
        functionKey = Color(0xFF2A313B),
        pressedKey = Color(0xFF56626F),
        label = Color(0xFFEEF3F8),
        secondaryLabel = Color(0xFFAEBBC8),
        remembered = Color(0xFFC4E2FA),
        rememberedChip = Color(0xFF223547),
        rememberedChipMarked = Color(0xFF2F4961),
        keyShadow = Color(0xFF0E1217),
        divider = Color(0xFF353E49),
        accent = Color(0xFFCFE4F6),
        onAccent = Color(0xFF1A2836),
        accentSoft = Color(0xFF38485A),
        onAccentSoft = Color(0xFFD5E8F8),
        preview = Color(0xFF4A5563),
    ),
)

private val BeachPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFECDCBA),
        key = Color(0xFFFFFBF2),
        functionKey = Color(0xFFD9C597),
        pressedKey = Color(0xFFC6AE7C),
        label = Color(0xFF2A2212),
        secondaryLabel = Color(0xFF5F5134),
        remembered = Color(0xFF065257),
        rememberedChip = Color(0xFFC4ECEB),
        rememberedChipMarked = Color(0xFFA1E0DE),
        keyShadow = Color(0xFFD2BF97),
        divider = Color(0xFFD8C59D),
        accent = Color(0xFF08757B),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF5E1A8),
        onAccentSoft = Color(0xFF6A4A00),
        preview = Color(0xFFFFFBF2),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1A1712),
        key = Color(0xFF3A3426),
        functionKey = Color(0xFF272218),
        pressedKey = Color(0xFF524934),
        label = Color(0xFFF7F0E1),
        secondaryLabel = Color(0xFFC1B59B),
        remembered = Color(0xFF7AE8E2),
        rememberedChip = Color(0xFF0D393B),
        rememberedChipMarked = Color(0xFF144F52),
        keyShadow = Color(0xFF090805),
        divider = Color(0xFF373022),
        accent = Color(0xFFE6C27A),
        onAccent = Color(0xFF2A1E00),
        accentSoft = Color(0xFF0E3F42),
        onAccentSoft = Color(0xFF6FE0DA),
        preview = Color(0xFF4A4231),
    ),
)

private val HighContrastPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE0E0E0),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFFBDBDBD),
        pressedKey = Color(0xFFA3A3A3),
        label = Color(0xFF000000),
        secondaryLabel = Color(0xFF1F1F1F),
        remembered = Color(0xFF000000),
        rememberedChip = Color(0xFFFFF0A6),
        rememberedChipMarked = Color(0xFFFFD400),
        keyShadow = Color(0xFF000000),
        divider = Color(0xFF000000),
        accent = Color(0xFF000000),
        onAccent = Color(0xFFFFD400),
        accentSoft = Color(0xFFFFD400),
        onAccentSoft = Color(0xFF000000),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF000000),
        key = Color(0xFF242424),
        functionKey = Color(0xFF383838),
        pressedKey = Color(0xFF525252),
        label = Color(0xFFFFFFFF),
        secondaryLabel = Color(0xFFE6E6E6),
        remembered = Color(0xFFFFE44D),
        rememberedChip = Color(0xFF2E2600),
        rememberedChipMarked = Color(0xFF423600),
        keyShadow = Color(0xFF8A8A8A),
        divider = Color(0xFF8A8A8A),
        accent = Color(0xFFFFD400),
        onAccent = Color(0xFF000000),
        accentSoft = Color(0xFF3A3300),
        onAccentSoft = Color(0xFFFFD400),
        preview = Color(0xFF2E2E2E),
    ),
)

private val InkPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFECE5D5),
        key = Color(0xFFFAF6EC),
        functionKey = Color(0xFFD5CFC2),
        pressedKey = Color(0xFFBFB7A8),
        label = Color(0xFF141312),
        secondaryLabel = Color(0xFF4A4641),
        remembered = Color(0xFF821812),
        rememberedChip = Color(0xFFF5D5CE),
        rememberedChipMarked = Color(0xFFECBDB3),
        keyShadow = Color(0xFFC4BCAD),
        divider = Color(0xFFCFC8BA),
        accent = Color(0xFFAD231B),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFF2D3CC),
        onAccentSoft = Color(0xFF7E1912),
        preview = Color(0xFFFAF6EC),
    ),
    dark = KeyboardColors(
        background = Color(0xFF141414),
        key = Color(0xFF2A2927),
        functionKey = Color(0xFF1C1B1A),
        pressedKey = Color(0xFF45433F),
        label = Color(0xFFF3EFE7),
        secondaryLabel = Color(0xFFADA89F),
        remembered = Color(0xFFF7A597),
        rememberedChip = Color(0xFF421E18),
        rememberedChipMarked = Color(0xFF592921),
        keyShadow = Color(0xFF030303),
        divider = Color(0xFF2D2C2A),
        accent = Color(0xFFE8604F),
        onAccent = Color(0xFF1E0402),
        accentSoft = Color(0xFF432019),
        onAccentSoft = Color(0xFFF6A799),
        preview = Color(0xFF383634),
    ),
)

private val RetroPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFDAD0B8),
        key = Color(0xFFEFE8D7),
        functionKey = Color(0xFFA29C90),
        pressedKey = Color(0xFF8E8778),
        label = Color(0xFF1C1B17),
        secondaryLabel = Color(0xFF4E4A40),
        remembered = Color(0xFF5C3D00),
        rememberedChip = Color(0xFFF0E0B8),
        rememberedChipMarked = Color(0xFFE3CC96),
        keyShadow = Color(0xFFB3A88F),
        divider = Color(0xFFBDB39B),
        accent = Color(0xFF35332F),
        onAccent = Color(0xFFF2EAD4),
        accentSoft = Color(0xFFC9C2AF),
        onAccentSoft = Color(0xFF2D2B27),
        preview = Color(0xFFF5F0E2),
    ),
    dark = KeyboardColors(
        background = Color(0xFF080D08),
        key = Color(0xFF102014),
        functionKey = Color(0xFF0A160D),
        pressedKey = Color(0xFF1E3C24),
        label = Color(0xFF7CFF8A),
        secondaryLabel = Color(0xFF45C860),
        remembered = Color(0xFF9CFFA7),
        rememberedChip = Color(0xFF11381B),
        rememberedChipMarked = Color(0xFF1B4F28),
        keyShadow = Color(0xFF000000),
        divider = Color(0xFF173320),
        accent = Color(0xFF7CFF8A),
        onAccent = Color(0xFF031A08),
        accentSoft = Color(0xFF10361A),
        onAccentSoft = Color(0xFF9CFFA7),
        preview = Color(0xFF173322),
    ),
)

private val MorandiPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFDAD5CF),
        key = Color(0xFFF3F0EB),
        functionKey = Color(0xFFBAC4BE),
        pressedKey = Color(0xFFA3AEA7),
        label = Color(0xFF232523),
        secondaryLabel = Color(0xFF545854),
        remembered = Color(0xFF663B3E),
        rememberedChip = Color(0xFFEBD6D6),
        rememberedChipMarked = Color(0xFFDFC0C0),
        keyShadow = Color(0xFFBAB4AD),
        divider = Color(0xFFC3BDB6),
        accent = Color(0xFF56707F),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFE8CFCF),
        onAccentSoft = Color(0xFF704649),
        preview = Color(0xFFF3F0EB),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1E1F1E),
        key = Color(0xFF3A3D3B),
        functionKey = Color(0xFF2B2E2C),
        pressedKey = Color(0xFF525654),
        label = Color(0xFFECEBE8),
        secondaryLabel = Color(0xFFAFB2AE),
        remembered = Color(0xFFECC9C9),
        rememberedChip = Color(0xFF423133),
        rememberedChipMarked = Color(0xFF574143),
        keyShadow = Color(0xFF0B0C0B),
        divider = Color(0xFF343634),
        accent = Color(0xFFA9BCC9),
        onAccent = Color(0xFF1A2630),
        accentSoft = Color(0xFF4B3B3D),
        onAccentSoft = Color(0xFFE8C6C6),
        preview = Color(0xFF474A48),
    ),
)

/** 動態調色在 Android 12 以下（或非 UI 環境）的回退色板，仿 Material You 柔和藍灰。 */
private val MonetFallbackPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFEBEFF7),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFFD6E2F5),
        pressedKey = Color(0xFFC0D2EE),
        label = Color(0xFF191C22),
        secondaryLabel = Color(0xFF444B57),
        remembered = Color(0xFF1C458F),
        rememberedChip = Color(0xFFD8E5FC),
        rememberedChipMarked = Color(0xFFBED5FA),
        keyShadow = Color(0xFFC2C9D6),
        divider = Color(0xFFC5CCD9),
        accent = Color(0xFF345DA8),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFD8E2FF),
        onAccentSoft = Color(0xFF001A41),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF111318),
        key = Color(0xFF282B33),
        functionKey = Color(0xFF1E222B),
        pressedKey = Color(0xFF3A4152),
        label = Color(0xFFE2E5EE),
        secondaryLabel = Color(0xFFC2C7D4),
        remembered = Color(0xFFB5CEFF),
        rememberedChip = Color(0xFF1A3159),
        rememberedChipMarked = Color(0xFF244378),
        keyShadow = Color(0xFF07080B),
        divider = Color(0xFF3E424D),
        accent = Color(0xFFAEC6FF),
        onAccent = Color(0xFF002E6A),
        accentSoft = Color(0xFF1A438A),
        onAccentSoft = Color(0xFFD8E2FF),
        preview = Color(0xFF343842),
    ),
)

private val FrostedGlassPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFD9E7F6),
        key = Color(0xA8FFFFFF),
        functionKey = Color(0x5EE4EFFC),
        pressedKey = Color(0xE6FFFFFF),
        label = Color(0xFF0F1D30),
        secondaryLabel = Color(0xFF3D5068),
        remembered = Color(0xFF143E91),
        rememberedChip = Color(0xD9CEE3FF),
        rememberedChipMarked = Color(0xE6B3D1FF),
        keyShadow = Color(0x332A4A73),
        divider = Color(0x3838567A),
        accent = Color(0xFF1A65D6),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xBDD6E7FF),
        onAccentSoft = Color(0xFF0E3F91),
        preview = Color(0xF2F7FBFF),
        gradient = KeyboardGradient(
            angle = 135f,
            colors = listOf(Color(0xFFD9E7F6), Color(0xFFE9F0FA), Color(0xFFE3E4F8), Color(0xFFD2ECF2)),
        ),
        glass = KeyboardGlass(
            sheen = Color(0x88FFFFFF),
            borderTop = Color(0xE0FFFFFF),
            borderBottom = Color(0x476B92C4),
            topRim = Color(0xCCFFFFFF),
            glowPrimary = Color(0x4DFFFFFF),
            glowSecondary = Color(0x3386D4F4),
        ),
    ),
    dark = KeyboardColors(
        background = Color(0xFF111214),
        key = Color(0x26FFFFFF),
        functionKey = Color(0x14FFFFFF),
        pressedKey = Color(0x42FFFFFF),
        label = Color(0xFFF3F4F6),
        secondaryLabel = Color(0xFFBCBEC4),
        remembered = Color(0xFFD6E4FF),
        rememberedChip = Color(0xCC243247),
        rememberedChipMarked = Color(0xE6314461),
        keyShadow = Color(0x80000000),
        divider = Color(0x26FFFFFF),
        accent = Color(0xFFD6D8DE),
        onAccent = Color(0xFF121316),
        accentSoft = Color(0x664A4D55),
        onAccentSoft = Color(0xFFF3F4F6),
        preview = Color(0xEB2C2E33),
        gradient = KeyboardGradient(
            angle = 135f,
            colors = listOf(Color(0xFF111214), Color(0xFF1B1C1F), Color(0xFF222428), Color(0xFF141518)),
        ),
        glass = KeyboardGlass(
            sheen = Color(0x24FFFFFF),
            borderTop = Color(0x59FFFFFF),
            borderBottom = Color(0x1AFFFFFF),
            topRim = Color(0x47FFFFFF),
            glowPrimary = Color(0x1CFFFFFF),
            glowSecondary = Color(0x14B8BCC4),
        ),
    ),
)

/** 將 Android Monet（Material 3）動態色板對應到鍵盤顏色。 */
internal fun monetKeyboardColors(scheme: ColorScheme, dark: Boolean): KeyboardColors = if (dark) {
    KeyboardColors(
        background = scheme.surfaceContainerLowest,
        key = scheme.surfaceContainerHigh,
        functionKey = scheme.surfaceContainer,
        pressedKey = lerp(scheme.surfaceContainerHighest, scheme.primary, 0.18f),
        label = scheme.onSurface,
        secondaryLabel = scheme.onSurfaceVariant,
        remembered = scheme.onTertiaryContainer,
        rememberedChip = scheme.tertiaryContainer,
        rememberedChipMarked = lerp(scheme.tertiaryContainer, Color.White, 0.08f),
        keyShadow = lerp(scheme.surfaceContainerLowest, Color.Black, 0.65f),
        divider = scheme.outlineVariant,
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
        accentSoft = scheme.primaryContainer,
        onAccentSoft = scheme.onPrimaryContainer,
        preview = scheme.surfaceContainerHighest,
    )
} else {
    KeyboardColors(
        background = scheme.surfaceContainer,
        key = scheme.surfaceContainerLowest,
        functionKey = scheme.secondaryContainer,
        pressedKey = lerp(scheme.secondaryContainer, scheme.primary, 0.16f),
        label = scheme.onSurface,
        secondaryLabel = scheme.onSurfaceVariant,
        remembered = scheme.onTertiaryContainer,
        rememberedChip = scheme.tertiaryContainer,
        rememberedChipMarked = lerp(scheme.tertiaryContainer, Color.Black, 0.08f),
        keyShadow = scheme.outlineVariant,
        divider = scheme.outlineVariant,
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
        accentSoft = scheme.primaryContainer,
        onAccentSoft = scheme.onPrimaryContainer,
        preview = scheme.surfaceContainerLowest,
    )
}

/** 自訂主題的預設靜態色板（未套用使用者自訂數值時或純單元測試用）。 */
private val CustomFallbackPalette = ThemePalette(
    light = KeyboardColors(
        background = Color(0xFFE4E9F2),
        key = Color(0xFFFFFFFF),
        functionKey = Color(0xFFCCD5E4),
        pressedKey = Color(0xFFB5C2D6),
        label = Color(0xFF171D26),
        secondaryLabel = Color(0xFF4A5568),
        remembered = Color(0xFF1E40AF),
        rememberedChip = Color(0xFFDBEAFE),
        rememberedChipMarked = Color(0xFFBFDBFE),
        keyShadow = Color(0xFFB4BFCE),
        divider = Color(0xFFC1CBD9),
        accent = Color(0xFF2B60C9),
        onAccent = Color(0xFFFFFFFF),
        accentSoft = Color(0xFFD5E3FA),
        onAccentSoft = Color(0xFF184499),
        preview = Color(0xFFFFFFFF),
    ),
    dark = KeyboardColors(
        background = Color(0xFF1F2430),
        key = Color(0xFF343B4D),
        functionKey = Color(0xFF282E3D),
        pressedKey = Color(0xFF4B556E),
        label = Color(0xFFF0F3F9),
        secondaryLabel = Color(0xFFB2BCCF),
        remembered = Color(0xFF93C5FD),
        rememberedChip = Color(0xFF1A3154),
        rememberedChipMarked = Color(0xFF244370),
        keyShadow = Color(0xFF0D1017),
        divider = Color(0xFF3B4357),
        accent = Color(0xFF6B9EFF),
        onAccent = Color(0xFF0A1D42),
        accentSoft = Color(0xFF273A61),
        onAccentSoft = Color(0xFFC4DAFF),
        preview = Color(0xFF424B61),
    ),
)

/** 由使用者自訂的配色與相片背景組合 KeyboardColors，並自動計算可讀文字顏色與衍生色。 */
internal fun customKeyboardColors(
    custom: CustomThemeSettings,
    photo: KeyboardPhotoBackground? = null,
): KeyboardColors {
    val bg = Color(custom.backgroundArgb)
    val rawKey = Color(custom.keyArgb)
    val rawFn = Color(custom.functionKeyArgb)
    val accent = Color(custom.accentArgb)
    val keyAlpha = (custom.keyAlphaPercent.coerceIn(CustomThemeSettings.MIN_KEY_ALPHA, CustomThemeSettings.MAX_KEY_ALPHA)) / 100f
    val fnAlpha = (keyAlpha * 0.88f).coerceIn(0.15f, 1f)
    val key = rawKey.copy(alpha = keyAlpha)
    val functionKey = rawFn.copy(alpha = fnAlpha)
    // 判斷畫面整體偏深或偏淺，自動挑選高對比文字顏色。
    val darkSurface = if (photo != null) photo.darkScrim else bg.luminance() <= DARK_ICON_LUMINANCE
    val label = if (darkSurface) Color(0xFFF3F4F6) else Color(0xFF191C22)
    val secondaryLabel = if (darkSurface) Color(0xFFC4C9D4) else Color(0xFF4A505C)
    val pressedKey = if (darkSurface) {
        lerp(rawKey, Color.White, 0.24f).copy(alpha = (keyAlpha + 0.16f).coerceAtMost(1f))
    } else {
        lerp(rawKey, Color.Black, 0.18f).copy(alpha = (keyAlpha + 0.16f).coerceAtMost(1f))
    }
    val onAccent = if (accent.luminance() > DARK_ICON_LUMINANCE) Color(0xFF141820) else Color(0xFFFFFFFF)
    val accentSoft = if (darkSurface) lerp(bg, accent, 0.32f) else lerp(Color.White, accent, 0.22f)
    val onAccentSoft = if (accentSoft.luminance() > DARK_ICON_LUMINANCE) {
        lerp(accent, Color.Black, 0.35f)
    } else {
        lerp(accent, Color.White, 0.65f)
    }
    val glass = if (custom.frostedGlass) {
        if (darkSurface) {
            KeyboardGlass(
                sheen = Color(0x28FFFFFF),
                borderTop = Color(0x66FFFFFF),
                borderBottom = Color(0x1FFFFFFF),
                topRim = Color(0x4DFFFFFF),
                glowPrimary = Color(0x18FFFFFF),
                glowSecondary = accent.copy(alpha = 0.12f),
            )
        } else {
            KeyboardGlass(
                sheen = Color(0x7AFFFFFF),
                borderTop = Color(0xD9FFFFFF),
                borderBottom = Color(0x3D1E293B),
                topRim = Color(0xB8FFFFFF),
                glowPrimary = Color(0x3DFFFFFF),
                glowSecondary = accent.copy(alpha = 0.14f),
            )
        }
    } else {
        null
    }
    val rawRememberedChip = Color(custom.rememberedChipArgb)
    val rememberedChipAlpha = if (custom.frostedGlass || photo != null) 0.88f else 1f
    val rememberedChipMarkedAlpha = if (custom.frostedGlass || photo != null) 0.94f else 1f
    val rawRememberedChipMarked = if (rawRememberedChip.luminance() > DARK_ICON_LUMINANCE) {
        lerp(rawRememberedChip, Color.Black, 0.10f)
    } else {
        lerp(rawRememberedChip, Color.White, 0.12f)
    }
    return KeyboardColors(
        background = bg,
        key = key,
        functionKey = functionKey,
        pressedKey = pressedKey,
        label = label,
        secondaryLabel = secondaryLabel,
        remembered = Color(custom.rememberedTextArgb),
        rememberedChip = rawRememberedChip.copy(alpha = rememberedChipAlpha),
        rememberedChipMarked = rawRememberedChipMarked.copy(alpha = rememberedChipMarkedAlpha),
        keyShadow = if (darkSurface) Color(0x73000000) else Color(0x38000000),
        divider = if (darkSurface) Color(0x33FFFFFF) else Color(0x33000000),
        accent = accent,
        onAccent = onAccent,
        accentSoft = accentSoft,
        onAccentSoft = onAccentSoft,
        preview = if (darkSurface) lerp(rawKey, Color.White, 0.12f).copy(alpha = 0.96f) else rawKey.copy(alpha = 0.96f),
        glass = glass,
        photo = photo,
    )
}

/** theme 的淺色或深色那組顏色；在 Android 12 或以上的 UI 內，動態調色與自訂主題請用 rememberColors。 */
internal fun KeyboardTheme.colors(dark: Boolean): KeyboardColors {
    val palette = when (this) {
        KeyboardTheme.Default -> DefaultPalette
        KeyboardTheme.Monet -> MonetFallbackPalette
        KeyboardTheme.MilkTea -> MilkTeaPalette
        KeyboardTheme.Tram -> TramPalette
        KeyboardTheme.Harbour -> HarbourPalette
        KeyboardTheme.Sakura -> SakuraPalette
        KeyboardTheme.Neon -> NeonPalette
        KeyboardTheme.Sunset -> SunsetPalette
        KeyboardTheme.Aurora -> AuroraPalette
        KeyboardTheme.SeaSalt -> SeaSaltPalette
        KeyboardTheme.Holo -> HoloPalette
        KeyboardTheme.RedWhiteBlue -> RedWhiteBluePalette
        KeyboardTheme.ChaChaanTeng -> ChaChaanTengPalette
        KeyboardTheme.TempleStreet -> TempleStreetPalette
        KeyboardTheme.TaiO -> TaiOPalette
        KeyboardTheme.Taro -> TaroPalette
        KeyboardTheme.Matcha -> MatchaPalette
        KeyboardTheme.MangoSago -> MangoSagoPalette
        KeyboardTheme.BlackSesame -> BlackSesamePalette
        KeyboardTheme.DeepSea -> DeepSeaPalette
        KeyboardTheme.Maple -> MaplePalette
        KeyboardTheme.FirstSnow -> FirstSnowPalette
        KeyboardTheme.Beach -> BeachPalette
        KeyboardTheme.HighContrast -> HighContrastPalette
        KeyboardTheme.Ink -> InkPalette
        KeyboardTheme.Retro -> RetroPalette
        KeyboardTheme.Morandi -> MorandiPalette
        KeyboardTheme.FrostedGlass -> FrostedGlassPalette
        KeyboardTheme.Custom -> CustomFallbackPalette
    }
    return if (dark) palette.dark else palette.light
}

/** 在 Compose UI 裏取得主題顏色：動態調色讀取系統 Monet 色板，自訂主題套用自選配色與相片背景。 */
@Composable
internal fun KeyboardTheme.rememberColors(
    dark: Boolean,
    customTheme: CustomThemeSettings = CustomThemeSettings(),
): KeyboardColors {
    if (this == KeyboardTheme.Custom) {
        val context = LocalContext.current
        val bitmap by produceState<ImageBitmap?>(initialValue = null, customTheme.photoVersion) {
            value = if (customTheme.hasPhoto) {
                withContext(Dispatchers.IO) { ThemePhotoFile.loadBitmap(context) }
            } else {
                null
            }
        }
        val photo = bitmap?.let {
            KeyboardPhotoBackground(
                image = it,
                scrimAlpha = customTheme.photoScrimPercent / 100f,
                darkScrim = customTheme.photoDarkScrim,
            )
        }
        return remember(customTheme, photo) { customKeyboardColors(customTheme, photo) }
    }
    if (this == KeyboardTheme.Monet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val context = LocalContext.current
        val configuration = LocalConfiguration.current
        return remember(context, configuration, dark) {
            val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            monetKeyboardColors(scheme, dark)
        }
    }
    return colors(dark)
}
