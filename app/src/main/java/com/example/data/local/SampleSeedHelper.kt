package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.example.data.util.ArabicTextNormalizer
import com.example.data.util.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Generates realistic parchment-ruled sample ledger page images on disk and seeds
 * initial workshops/aliases/pages once on first launch so the user can immediately
 * inspect side-by-side image review, fuzzy matching, folder archiving, and Excel export.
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

        // Warm ruled ledger paper background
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
            color = Color.rgb(15, 81, 50)
        }
        val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(28, 42, 68) // blue-black fountain pen ink feel
            textSize = 34f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowInkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(34, 48, 78)
            textSize = 28f
            textAlign = Paint.Align.RIGHT
        }
        val faintInkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(145, 92, 24)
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

        // Ruled horizontal lines
        var y = 210f
        while (y < h - 80) {
            canvas.drawLine(40f, y, w - 40f, y, rulePaint)
            y += 72f
        }
        // Vertical table column lines
        canvas.drawLine(w - 60f, 160f, w - 60f, h - 100f, marginPaint)
        canvas.drawLine(360f, 210f, 360f, h - 180f, rulePaint)
        canvas.drawLine(200f, 210f, 200f, h - 180f, rulePaint)

        // Header band
        canvas.drawRect(40f, 55f, w - 40f, 155f, headerBandPaint)
        canvas.drawText("دفتر حسابات الورشات — نموذج توضيحي", w - 75f, 112f, headerTextPaint)
        headerTextPaint.textAlign = Paint.Align.LEFT
        headerTextPaint.textSize = 26f
        canvas.drawText(dateText, 70f, 112f, headerTextPaint)

        // Workshop title row (slightly rotated for realism)
        canvas.save()
        canvas.rotate(-0.6f, 500f, 200f)
        canvas.drawText("الورشة: $workshopTitle", w - 78f, 198f, inkPaint)
        canvas.restore()

        // Column labels
        rowInkPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("البيان / Item", w - 82f, 265f, rowInkPaint)
        canvas.drawText("الكمية", 335f, 265f, rowInkPaint)
        canvas.drawText("المبلغ", 175f, 265f, rowInkPaint)
        rowInkPaint.typeface = Typeface.DEFAULT

        // Rows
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

        // Bottom note
        canvas.drawText(noteText, w - 82f, rowY + 80f, faintInkPaint)

        // Subtle coffee-ring / pen-check stamp visual for authentic ledger look
        val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 15, 81, 50)
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        canvas.drawCircle(165f, h - 180f, 75f, stampPaint)
        val stampText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 15, 81, 50)
            textSize = 22f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("مؤرشف", 165f, h - 172f, stampText)

        bitmap
    }

    suspend fun seedInitialDataIfEmpty(context: Context, dao: LedgerDao) = withContext(Dispatchers.IO) {
        if (dao.countWorkshops() > 0) return@withContext

        val now = System.currentTimeMillis()

        // 1. Workshop A: ورشة أبو أحمد (with aliases demonstrating fuzzy matching)
        val w1Folder = ArabicTextNormalizer.sanitizeFolderName("ورشة أبو أحمد")
        val w1Id = dao.insertWorkshop(
            WorkshopEntity(
                canonicalName = "ورشة أبو أحمد",
                folderName = w1Folder,
                createdAt = now - 86_400_000L * 4,
                updatedAt = now - 3_600_000L,
                notes = "صيانة عامة وميكانيك سيارات"
            )
        )
        listOf("ورشه ابو احمد", "أبو أحمد للميكانيك", "Abu Ahmad Workshop").forEach { alias ->
            dao.insertAlias(
                WorkshopAliasEntity(
                    workshopId = w1Id,
                    aliasText = alias,
                    normalizedAlias = ArabicTextNormalizer.normalize(alias)
                )
            )
        }

        val w1Dir = ImageProcessor.getWorkshopImagesDir(context, w1Folder)
        val w1Bitmap = createSampleLedgerBitmap(
            workshopTitle = "ورشة أبو أحمد",
            dateText = "2026-12-22",
            rows = listOf(
                Triple("تغيير زيت محرك 5W-30 + فلتر", "1", "185.00"),
                Triple("خرط هوبات أمامية (Front Rotors)", "2", "160.00"),
                Triple("قماشات فرامل؟ غير واضح", "1 طقم", "210?"),
                Triple("وزن أذرعة وكفرات", "1", "120.00")
            ),
            noteText = "ملاحظة: الرقم (210) مكتوب بخط خفيف ويحتاج مراجعة"
        )
        val w1File = File(w1Dir, "2026-12-22_14-20_page01.jpg")
        ImageProcessor.saveJpeg(w1Bitmap, w1File, 88)
        val w1PageId = dao.insertPage(
            LedgerPageEntity(
                workshopId = w1Id,
                extractedWorkshopRaw = "ورشه ابو احمد",
                workshopConfidence = 89,
                pageDate = "2026-12-22",
                dateConfidence = 95,
                originalImagePath = w1File.absolutePath,
                enhancedImagePath = w1File.absolutePath,
                archivedFileName = w1File.name,
                needsReview = true,
                isPlaceholderAi = true,
                notes = "تم توحيد الاسم تلقائياً عبر القاموس: ورشه ابو احمد ← ورشة أبو أحمد",
                createdAt = now - 86_400_000L * 2
            )
        )
        dao.insertEntries(
            listOf(
                LedgerEntryEntity(
                    pageId = w1PageId, workshopId = w1Id, rowIndex = 1,
                    itemDescription = "تغيير زيت محرك 5W-30 + فلتر", itemConfidence = 96,
                    quantity = "1", quantityConfidence = 97, unitPrice = 185.0, totalAmount = 185.0,
                    amountConfidence = 95, entryDate = "2026-12-22", dateConfidence = 95, needsReview = false
                ),
                LedgerEntryEntity(
                    pageId = w1PageId, workshopId = w1Id, rowIndex = 2,
                    itemDescription = "خرط هوبات أمامية (Front Rotors)", itemConfidence = 92,
                    quantity = "2", quantityConfidence = 94, unitPrice = 80.0, totalAmount = 160.0,
                    amountConfidence = 91, entryDate = "2026-12-22", dateConfidence = 95, needsReview = false
                ),
                LedgerEntryEntity(
                    pageId = w1PageId, workshopId = w1Id, rowIndex = 3,
                    itemDescription = "قماشات فرامل أمامية [مراجعة]", itemConfidence = 62,
                    quantity = "1 طقم", quantityConfidence = 80, unitPrice = 210.0, totalAmount = 210.0,
                    amountConfidence = 56, entryDate = "2026-12-22", dateConfidence = 95,
                    needsReview = true, reviewNote = "الرقم 210 قد يقرأ 240 — طابقه مع الصورة."
                ),
                LedgerEntryEntity(
                    pageId = w1PageId, workshopId = w1Id, rowIndex = 4,
                    itemDescription = "وزن أذرعة وكفرات", itemConfidence = 95,
                    quantity = "1", quantityConfidence = 98, unitPrice = 120.0, totalAmount = 120.0,
                    amountConfidence = 96, entryDate = "2026-12-22", dateConfidence = 95, needsReview = false
                )
            )
        )

        // 2. Workshop B: كراج النور للحدادة والدهان
        val w2Folder = ArabicTextNormalizer.sanitizeFolderName("كراج النور للحدادة")
        val w2Id = dao.insertWorkshop(
            WorkshopEntity(
                canonicalName = "كراج النور للحدادة",
                folderName = w2Folder,
                createdAt = now - 86_400_000L * 3,
                updatedAt = now - 7_200_000L,
                notes = "سمكرة، لحام، ودهان فرن"
            )
        )
        listOf("ورشة النور", "Al-Noor Garage").forEach { alias ->
            dao.insertAlias(
                WorkshopAliasEntity(
                    workshopId = w2Id,
                    aliasText = alias,
                    normalizedAlias = ArabicTextNormalizer.normalize(alias)
                )
            )
        }
        val w2Dir = ImageProcessor.getWorkshopImagesDir(context, w2Folder)
        val w2Bitmap = createSampleLedgerBitmap(
            workshopTitle = "كراج النور للحدادة",
            dateText = "2026-12-24",
            rows = listOf(
                Triple("تعديل صدام خلفي + معجون", "1", "320.00"),
                Triple("رش بوية ميتاليك", "1 قطعة", "450.00"),
                Triple("لحام عادم (Exhaust)", "1", "110.00")
            ),
            noteText = "تم التدقيق والاعتماد الكامل من المالك"
        )
        val w2File = File(w2Dir, "2026-12-24_10-05_page01.jpg")
        ImageProcessor.saveJpeg(w2Bitmap, w2File, 88)
        val w2PageId = dao.insertPage(
            LedgerPageEntity(
                workshopId = w2Id,
                extractedWorkshopRaw = "كراج النور للحدادة",
                workshopConfidence = 95,
                pageDate = "2026-12-24",
                dateConfidence = 97,
                originalImagePath = w2File.absolutePath,
                enhancedImagePath = w2File.absolutePath,
                archivedFileName = w2File.name,
                needsReview = false,
                isPlaceholderAi = true,
                notes = "بيانات نموذجية معتمدة",
                createdAt = now - 86_400_000L
            )
        )
        dao.insertEntries(
            listOf(
                LedgerEntryEntity(
                    pageId = w2PageId, workshopId = w2Id, rowIndex = 1,
                    itemDescription = "تعديل صدام خلفي + معجون", itemConfidence = 94,
                    quantity = "1", quantityConfidence = 97, unitPrice = 320.0, totalAmount = 320.0,
                    amountConfidence = 93, entryDate = "2026-12-24", dateConfidence = 97,
                    needsReview = false, isManuallyVerified = true
                ),
                LedgerEntryEntity(
                    pageId = w2PageId, workshopId = w2Id, rowIndex = 2,
                    itemDescription = "رش بوية ميتاليك فرن", itemConfidence = 91,
                    quantity = "1 قطعة", quantityConfidence = 90, unitPrice = 450.0, totalAmount = 450.0,
                    amountConfidence = 95, entryDate = "2026-12-24", dateConfidence = 97,
                    needsReview = false, isManuallyVerified = true
                ),
                LedgerEntryEntity(
                    pageId = w2PageId, workshopId = w2Id, rowIndex = 3,
                    itemDescription = "لحام عادم (Exhaust)", itemConfidence = 96,
                    quantity = "1", quantityConfidence = 99, unitPrice = 110.0, totalAmount = 110.0,
                    amountConfidence = 96, entryDate = "2026-12-24", dateConfidence = 97,
                    needsReview = false, isManuallyVerified = true
                )
            )
        )

        // 3. Workshop C: مركز السعادة للتبريد
        val w3Folder = ArabicTextNormalizer.sanitizeFolderName("مركز السعادة للتبريد")
        val w3Id = dao.insertWorkshop(
            WorkshopEntity(
                canonicalName = "مركز السعادة للتبريد",
                folderName = w3Folder,
                createdAt = now - 86_400_000L * 2,
                updatedAt = now - 10_800_000L,
                notes = "مكيفات سيارات وتعبئة فريون"
            )
        )
        dao.insertAlias(
            WorkshopAliasEntity(
                workshopId = w3Id,
                aliasText = "معمل السعادة للتبريد",
                normalizedAlias = ArabicTextNormalizer.normalize("معمل السعادة للتبريد")
            )
        )
        val w3Dir = ImageProcessor.getWorkshopImagesDir(context, w3Folder)
        val w3Bitmap = createSampleLedgerBitmap(
            workshopTitle = "مركز السعادة للتبريد",
            dateText = "2026-12-25",
            rows = listOf(
                Triple("تعبئة فريون R134a أصلي", "1", "200.00"),
                Triple("تبديل حساس ضغط المكيف؟", "1", "95?"),
                Triple("تنظيف ثلاجة مكيف", "1", "150.00")
            ),
            noteText = "ملاحظة: كلمة حساس وبعض الأرقام تحتاج تحقق"
        )
        val w3File = File(w3Dir, "2026-12-25_09-15_page01.jpg")
        ImageProcessor.saveJpeg(w3Bitmap, w3File, 88)
        val w3PageId = dao.insertPage(
            LedgerPageEntity(
                workshopId = w3Id,
                extractedWorkshopRaw = "معمل السعادة للتبريد",
                workshopConfidence = 78,
                pageDate = "2026-12-25",
                dateConfidence = 91,
                originalImagePath = w3File.absolutePath,
                enhancedImagePath = w3File.absolutePath,
                archivedFileName = w3File.name,
                needsReview = true,
                isPlaceholderAi = true,
                notes = "بيانات نموذجية قابلة للتعديل",
                createdAt = now - 10_800_000L
            )
        )
        dao.insertEntries(
            listOf(
                LedgerEntryEntity(
                    pageId = w3PageId, workshopId = w3Id, rowIndex = 1,
                    itemDescription = "تعبئة فريون R134a أصلي", itemConfidence = 96,
                    quantity = "1", quantityConfidence = 95, unitPrice = 200.0, totalAmount = 200.0,
                    amountConfidence = 97, entryDate = "2026-12-25", dateConfidence = 91, needsReview = false
                ),
                LedgerEntryEntity(
                    pageId = w3PageId, workshopId = w3Id, rowIndex = 2,
                    itemDescription = "تبديل حساس ضغط المكيف [مراجعة]", itemConfidence = 60,
                    quantity = "1", quantityConfidence = 85, unitPrice = 95.0, totalAmount = 95.0,
                    amountConfidence = 58, entryDate = "2026-12-25", dateConfidence = 91,
                    needsReview = true, reviewNote = "عدم وضوح خانة السعر (95 أو 195)."
                ),
                LedgerEntryEntity(
                    pageId = w3PageId, workshopId = w3Id, rowIndex = 3,
                    itemDescription = "تنظيف ثلاجة مكيف", itemConfidence = 92,
                    quantity = "1", quantityConfidence = 94, unitPrice = 150.0, totalAmount = 150.0,
                    amountConfidence = 94, entryDate = "2026-12-25", dateConfidence = 91, needsReview = false
                )
            )
        )
    }
}
