package com.jetpiggy.ginput.keyboard

import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.max
import kotlin.math.roundToInt

/** 整個鍵盤（連導航列讓出的位置）的版面位置和大小：鋪在鍵盤一部分上面的底色用它對齊漸變與相片。 */
internal class KeyboardArea {
    var coordinates: LayoutCoordinates? = null
        private set
    var size by mutableStateOf(Size.Zero)
        private set

    fun update(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        size = coordinates.size.toSize()
    }
}

internal val LocalKeyboardArea = staticCompositionLocalOf<KeyboardArea?> { null }

/** 記下整個鍵盤的範圍，放在鍵盤最外層、讓出導航列的位置之前。 */
internal fun Modifier.keyboardArea(area: KeyboardArea): Modifier = onGloballyPositioned { area.update(it) }

/**
 * 主題的底色：純色、按整個鍵盤範圍畫的漸變，或自訂相片背景配半透明遮罩，所以鋪在候選列或按鍵區上面的一層
 * （例如改字揀字時的整句）和下面的底色接得上。磨砂玻璃主題會在底層上疊加柔和的霧面光暈和頂部玻璃反光線。
 * 不在鍵盤裏（例如設定頁的小樣本）就按自己的大小畫。
 */
internal fun Modifier.keyboardBackground(colors: KeyboardColors): Modifier {
    val gradient = colors.gradient
    val glass = colors.glass
    val photo = colors.photo
    if (gradient == null && glass == null && photo == null) return background(colors.background)
    return composed {
        val area = LocalKeyboardArea.current
        // 這一塊在鍵盤裏的位置，用鍵盤自己的座標，不受設定頁預覽的縮放影響。
        var offset by remember { mutableStateOf(Offset.Zero) }
        onGloballyPositioned { coordinates ->
            val keyboard = area?.coordinates
            offset = if (keyboard != null && keyboard.isAttached) keyboard.localPositionOf(coordinates, Offset.Zero) else Offset.Zero
        }.drawBehind {
            val whole = area?.size?.takeUnless { it.isEmpty() } ?: size
            clipRect {
                when {
                    photo != null -> {
                        val imgW = photo.image.width.toFloat()
                        val imgH = photo.image.height.toFloat()
                        if (imgW > 0f && imgH > 0f && whole.width > 0f && whole.height > 0f) {
                            val scale = max(whole.width / imgW, whole.height / imgH)
                            val drawW = (imgW * scale).roundToInt()
                            val drawH = (imgH * scale).roundToInt()
                            val left = ((whole.width - drawW) / 2f - offset.x).roundToInt()
                            val top = ((whole.height - drawH) / 2f - offset.y).roundToInt()
                            drawImage(
                                image = photo.image,
                                dstOffset = IntOffset(left, top),
                                dstSize = IntSize(drawW, drawH),
                            )
                        } else {
                            drawRect(colors.background)
                        }
                        if (photo.scrimAlpha > 0f) {
                            val scrim = if (photo.darkScrim) Color.Black else Color.White
                            drawRect(scrim.copy(alpha = photo.scrimAlpha))
                        }
                    }
                    gradient != null -> {
                        val (start, end) = gradient.line(whole)
                        drawRect(Brush.linearGradient(gradient.colors, start - offset, end - offset))
                    }
                    else -> {
                        drawRect(colors.background)
                    }
                }
                if (glass != null) {
                    val primaryCenter = Offset(whole.width * 0.22f, whole.height * 0.14f) - offset
                    val secondaryCenter = Offset(whole.width * 0.82f, whole.height * 0.86f) - offset
                    val radius = maxOf(whole.width, whole.height) * 0.72f
                    if (radius > 0f) {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(glass.glowPrimary, glass.glowPrimary.copy(alpha = 0f)),
                                center = primaryCenter,
                                radius = radius,
                            ),
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(glass.glowSecondary, glass.glowSecondary.copy(alpha = 0f)),
                                center = secondaryCenter,
                                radius = radius * 0.9f,
                            ),
                        )
                    }
                    if (offset.y <= 0.5f) {
                        val rim = 1.dp.toPx()
                        drawRect(color = glass.topRim, size = Size(size.width, rim))
                    }
                }
            }
        }
    }
}
