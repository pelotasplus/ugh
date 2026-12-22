package dev.pelotasplus.ugh.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.pelotasplus.ugh.render.Palette
import dev.pelotasplus.ugh.render.Framebuffer
import dev.pelotasplus.ugh.render.toArgb

/** Every pixel is opaque or 0. */
expect fun uploadPixels(argb: IntArray, width: Int, height: Int): ImageBitmap

/**
 * Draws [framebuffer] stretched to 4:3, letterboxed on black, nearest-neighbour.
 * Bump [frameVersion] when the framebuffer or palette changed in place.
 */
@Composable
fun GameCanvas(framebuffer: Framebuffer, palette: Palette, modifier: Modifier = Modifier, frameVersion: Long = 0L, rows: Int = framebuffer.height) {
    val image = remember(framebuffer, palette, frameVersion) { uploadPixels(framebuffer.toArgb(palette), framebuffer.width, framebuffer.height) }
    Canvas(modifier) {
        drawRect(Color.Black)
        val dst = CanvasMapping.destRect(size.width, size.height, rows)
        if (dst.isEmpty) return@Canvas
        drawImage(
            image,
            srcSize = IntSize(framebuffer.width, rows),
            dstOffset = IntOffset(dst.left.toInt(), dst.top.toInt()),
            dstSize = IntSize(dst.width.toInt(), dst.height.toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}
