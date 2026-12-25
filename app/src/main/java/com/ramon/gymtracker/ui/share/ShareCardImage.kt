package com.ramon.gymtracker.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ramon.gymtracker.domain.ShareCard
import com.ramon.gymtracker.domain.ShareDayState
import com.ramon.gymtracker.ui.theme.Amber
import com.ramon.gymtracker.ui.theme.Background
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.SurfaceHighest
import com.ramon.gymtracker.ui.theme.TextPrimary
import com.ramon.gymtracker.ui.theme.TextSecondary
import java.io.File

/** Dibuja una [ShareCard] como imagen de 1080×1350 (formato vertical de redes sociales). */
object ShareCardRenderer {
    const val WIDTH = 1080
    const val HEIGHT = 1350
    private const val PAD = 88f

    fun render(card: ShareCard): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Background.toArgb())
        val contentWidth = WIDTH - 2 * PAD
        var y = 128f

        // Marca y fecha
        val brand = paint(Green, 30f, bold = true).apply { letterSpacing = 0.18f }
        canvas.drawText("GYM TRACKER", PAD, y, brand)
        y += 64f
        canvas.drawText(fit(card.eyebrow, paint(TextSecondary, 30f, bold = true), contentWidth), PAD, y, paint(TextSecondary, 30f, bold = true).apply { letterSpacing = 0.06f })
        y += 40f

        // Título (hasta 2 renglones)
        val title = paint(TextPrimary, 80f, bold = true)
        val titleLayout = StaticLayout.Builder.obtain(card.title, 0, card.title.length, title, contentWidth.toInt())
            .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        canvas.save()
        canvas.translate(PAD, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 24f

        card.highlight?.let { text ->
            val big = paint(TextPrimary, 150f, bold = true).apply { letterSpacing = -0.02f }
            var size = 150f
            while (big.measureText(text) > contentWidth && size > 70f) { size -= 6f; big.textSize = size }
            y += size
            canvas.drawText(text, PAD, y, big)
            y += 40f
        }

        // Datos en fila
        if (card.stats.isNotEmpty()) {
            y += 40f
            // Cada columna mide lo que su texto; el espacio sobrante se reparte entre ellas.
            val value = paint(TextPrimary, 52f, bold = true)
            val label = paint(TextSecondary, 28f)
            val minGap = 32f
            fun widths() = card.stats.map { maxOf(value.measureText(it.value), label.measureText(it.label)) }
            while (widths().sum() + minGap * (card.stats.size - 1) > contentWidth && value.textSize > 30f) value.textSize -= 2f
            val w = widths()
            val gap = if (card.stats.size > 1) ((contentWidth - w.sum()) / (card.stats.size - 1)).coerceAtLeast(minGap) else 0f
            var x = PAD
            card.stats.forEachIndexed { i, stat ->
                canvas.drawText(fit(stat.value, value, w[i]), x, y + 52f, value)
                canvas.drawText(fit(stat.label, label, w[i]), x, y + 96f, label)
                x += w[i] + gap
            }
            y += 140f
        }

        // Semana L..D
        card.week?.let { week ->
            y += 30f
            val cell = contentWidth / 7
            val radius = 44f
            val letter = paint(TextSecondary, 30f, bold = true).apply { textAlign = Paint.Align.CENTER }
            val todayLetter = paint(TextPrimary, 30f, bold = true).apply { textAlign = Paint.Align.CENTER }
            week.forEachIndexed { i, day ->
                val cx = PAD + cell * i + cell / 2
                canvas.drawText(day.letter, cx, y + 30f, if (day.isToday) todayLetter else letter)
                val cy = y + 60f + radius + 10f
                when (day.state) {
                    ShareDayState.TRAINED -> {
                        canvas.drawCircle(cx, cy, radius, fill(Green))
                        val check = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Background.toArgb(); style = Paint.Style.STROKE; strokeWidth = 9f
                            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                        }
                        val path = android.graphics.Path().apply {
                            moveTo(cx - 18f, cy + 1f); lineTo(cx - 5f, cy + 14f); lineTo(cx + 19f, cy - 12f)
                        }
                        canvas.drawPath(path, check)
                    }
                    ShareDayState.SCHEDULED -> canvas.drawCircle(cx, cy, radius - 3f, stroke(if (day.isToday) Green else SurfaceHighest, 6f))
                    ShareDayState.REST -> canvas.drawCircle(cx, cy, 7f, fill(TextSecondary))
                }
            }
            y += 60f + 2 * radius + 50f
        }

        // Renglones
        if (card.rows.isNotEmpty()) {
            y += 20f
            val name = paint(TextPrimary, 38f, bold = true)
            val value = paint(TextSecondary, 36f).apply { textAlign = Paint.Align.RIGHT }
            val line = fill(SurfaceHighest)
            card.rows.forEach { (left, right) ->
                canvas.drawRect(PAD, y, WIDTH - PAD, y + 2f, line)
                val rightWidth = if (right.isBlank()) 0f else value.measureText(right).coerceAtMost(contentWidth * 0.45f)
                canvas.drawText(fit(left, name, contentWidth - rightWidth - 32f), PAD, y + 64f, name)
                if (right.isNotBlank()) canvas.drawText(fit(right, value, contentWidth * 0.45f), WIDTH - PAD, y + 64f, value)
                y += 96f
            }
            if (card.moreRows > 0) {
                canvas.drawText("y ${card.moreRows} más", PAD, y + 50f, paint(TextSecondary, 32f))
            }
        }

        // Pie: racha
        card.footer?.let {
            canvas.drawText(it, PAD, HEIGHT - 100f, paint(Amber, 44f, bold = true))
        }
        return bitmap
    }

    private fun paint(color: Color, size: Float, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        textSize = size
        typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun fill(color: Color) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() }

    private fun stroke(color: Color, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb(); style = Paint.Style.STROKE; strokeWidth = width
    }

    private fun fit(text: String, paint: TextPaint, width: Float): String =
        TextUtils.ellipsize(text, paint, width, TextUtils.TruncateAt.END).toString()
}

/** Guarda la imagen en cache y abre el menú de compartir de Android. */
fun shareCardImage(context: Context, bitmap: Bitmap) {
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // solo tarjetas anteriores (cache)
    val file = File(dir, "gymtracker-${System.currentTimeMillis()}.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Compartir"))
}

/** Vista previa de la tarjeta con el botón Compartir. */
@Composable
fun ShareCardDialog(card: ShareCard, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(card) { ShareCardRenderer.render(card) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compartir") },
        text = {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Vista previa de la tarjeta",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ShareCardRenderer.WIDTH.toFloat() / ShareCardRenderer.HEIGHT)
                    .clip(RoundedCornerShape(12.dp)),
            )
        },
        confirmButton = {
            Button(onClick = { shareCardImage(context, bitmap); onDismiss() }) { Text("Compartir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}
