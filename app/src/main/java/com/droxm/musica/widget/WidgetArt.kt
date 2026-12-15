package com.droxm.musica.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader

/*
 * El "vidrio líquido" de los widgets. Un widget no puede desenfocar lo que tiene detrás, así que
 * el efecto se dibuja acá: la carátula desenfocada, un velo oscuro, un reflejo y un borde claro.
 */

/** Ancho más grande de las imágenes; más que esto pesa demasiado para mandarlo al widget. */
private const val MAX_WIDTH = 640

/** Tamaño del widget en dp; si el lanzador no lo informa, el de [width] x [height]. */
fun widgetSize(manager: AppWidgetManager, id: Int, width: Int, height: Int): Pair<Int, Int> {
    val options = manager.getAppWidgetOptions(id)
    val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: width
    val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: height
    return w to h
}

/** Píxeles por dp al dibujar una imagen de [widthDp] de ancho. */
fun drawScale(context: Context, widthDp: Int): Float =
    minOf(context.resources.displayMetrics.density, MAX_WIDTH / widthDp.toFloat())

/** La parte central de [source] con las proporciones de [width] x [height]. */
private fun centerCrop(source: Bitmap, width: Int, height: Int): Rect {
    val scale = maxOf(width / source.width.toFloat(), height / source.height.toFloat())
    val w = (width / scale).toInt().coerceIn(1, source.width)
    val h = (height / scale).toInt().coerceIn(1, source.height)
    val x = (source.width - w) / 2
    val y = (source.height - h) / 2
    return Rect(x, y, x + w, y + h)
}

fun cropTo(source: Bitmap, width: Int, height: Int): Bitmap {
    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(
        source, centerCrop(source, width, height), Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG),
    )
    return result
}

/** Muy desenfocada: se achica, se promedia cada punto con sus vecinos y se vuelve a agrandar. */
private fun blurred(source: Bitmap, width: Int, height: Int): Bitmap {
    val w = 64
    val h = (64 * height / width).coerceAtLeast(8)
    val small = cropTo(source, w, h)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    val other = IntArray(w * h)
    repeat(3) {
        boxBlur(pixels, other, w, h, horizontal = true)
        boxBlur(other, pixels, w, h, horizontal = false)
    }
    small.setPixels(pixels, 0, w, 0, 0, w, h)
    return small
}

private fun boxBlur(from: IntArray, to: IntArray, width: Int, height: Int, horizontal: Boolean) {
    val radius = 4
    for (y in 0 until height) for (x in 0 until width) {
        var r = 0
        var g = 0
        var b = 0
        for (d in -radius..radius) {
            val sx = if (horizontal) (x + d).coerceIn(0, width - 1) else x
            val sy = if (horizontal) y else (y + d).coerceIn(0, height - 1)
            val c = from[sy * width + sx]
            r += c shr 16 and 0xFF
            g += c shr 8 and 0xFF
            b += c and 0xFF
        }
        val n = radius * 2 + 1
        to[y * width + x] = (0xFF shl 24) or (r / n shl 16) or (g / n shl 8) or (b / n)
    }
}

/** Recorta [content] con esquinas redondeadas y le pone el borde de vidrio. */
private fun rounded(content: Bitmap, radius: Float, border: Float, alpha: Int = 255): Bitmap {
    val width = content.width
    val height = content.height
    val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(content, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        this.alpha = alpha
    }
    canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, fill)
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = border
        // Más brillante arriba a la izquierda y abajo a la derecha, como un reflejo en el canto.
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0x99FFFFFF.toInt(), 0x1FFFFFFF, 0x55FFFFFF), null, Shader.TileMode.CLAMP,
        )
    }
    val inset = border / 2
    canvas.drawRoundRect(RectF(inset, inset, width - inset, height - inset), radius - inset, radius - inset, line)
    return result
}

/** Un panel de vidrio teñido con los colores de [art]. */
fun glassPanel(art: Bitmap?, width: Int, height: Int, radius: Float, border: Float, shade: Int = 0x66): Bitmap {
    val content = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(content)
    val all = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    if (art == null) {
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            0xFF3A2D55.toInt(), 0xFF15151B.toInt(), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(all, paint)
    } else {
        paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1.5f) })
        canvas.drawBitmap(blurred(art, width, height), null, all, paint)
    }
    canvas.drawRect(all, Paint().apply { color = shade shl 24 })
    canvas.drawRect(
        all,
        Paint().apply {
            shader = LinearGradient(
                0f, 0f, width * 0.25f, height.toFloat(),
                intArrayOf(0x3DFFFFFF, 0x0AFFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
        },
    )
    // Apenas transparente, para que se insinúe el fondo del teléfono.
    return rounded(content, radius, border, alpha = 0xEE)
}

/** La carátula cuadrada, redondeada. */
fun roundedCover(art: Bitmap, size: Int, radius: Float, border: Float): Bitmap =
    rounded(cropTo(art, size, size), radius, border)

/** La carátula entera de fondo, nítida. */
fun roundedArt(art: Bitmap, width: Int, height: Int, radius: Float, border: Float): Bitmap =
    rounded(cropTo(art, width, height), radius, border)
