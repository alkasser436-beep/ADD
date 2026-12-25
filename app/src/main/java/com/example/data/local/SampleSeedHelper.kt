package com.example.data.local

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates an optional sample ledger page image ONLY when the user manually taps
 * the "تجربة صفحة" button inside a workshop. Never seeds any default workshops.
 */
object SampleSeedHelper {

    suspend fun createSampleLedgerBitmap(
        workshopTitle: String,
        dateText: String,
        rows: List<Triple<String, String, String>>,
        noteText: String
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = 1000
        val h = 1320
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        canvas.drawColor(Color.rgb(250, 246, 236))

        val rulePaint = Paint().apply {
            color = Color.rgb(198, 214, 206)
            strokeWidth = 2f
        }
        val marginPaint = Paint().apply {
            color = Color.rgb(214, 145, 130)
            strokeWidth = 3f
        }
        val headerBandPaint = Paint().apply {
            color = Color.rgb(11, 87, 208)
        }
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 34, 62)
            textSize = 34f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowInkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(28, 42, 74)
            textSize = 28f
            textAlign = Paint.Align.RIGHT
        }
        val faintInkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(160, 92, 18)
            textSize = 26f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
        }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var y = 210f
        while (y < h - 80) {
            canvas.drawLine(40f, y, w - 40f, y, rulePaint)
            y += 72f
        }
        canvas.drawLine(w - 60f, 160f, w - 60f, h - 100f, marginPaint)
        canvas.drawLine(360f, 210f, 360f, h - 180f, rulePaint)
        canvas.drawLine(200f, 210f, 200f, h - 180f, rulePaint)

        canvas.drawRect(40f, 55f, w - 40f, 155f, headerBandPaint)
        canvas.drawText("دفتر حسابات الورشات — نموذج توضيحي", w - 75f, 112f, headerTextPaint)
        headerTextPaint.textAlign = Paint.Align.LEFT
        headerTextPaint.textSize = 26f
        canvas.drawText(dateText, 70f, 112f, headerTextPaint)

        canvas.save()
        canvas.rotate(-0.6f, 500f, 200f)
        canvas.drawText("الورشة: $workshopTitle", w - 78f, 198f, inkPaint)
        canvas.restore()

        rowInkPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("البيان / Item", w - 82f, 265f, rowInkPaint)
        canvas.drawText("العدد", 335f, 265f, rowInkPaint)
        canvas.drawText("المبلغ", 175f, 265f, rowInkPaint)
        rowInkPaint.typeface = Typeface.DEFAULT

        var rowY = 340f
        rows.forEachIndexed { idx, (desc, qty, amt) ->
            canvas.save()
            val tilt = if (idx % 2 == 0) 0.5f else -0.4f
            canvas.rotate(tilt, 500f, rowY)
            canvas.drawText(desc, w - 82f, rowY, rowInkPaint)
            canvas.drawText(qty, 335f, rowY, rowInkPaint)
            canvas.drawText(amt, 175f, rowY, if (amt.contains("?")) faintInkPaint else rowInkPaint)
            canvas.restore()
            rowY += 72f
        }

        canvas.drawText(noteText, w - 82f, rowY + 80f, faintInkPaint)

        bitmap
    }
}
