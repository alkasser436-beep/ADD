package com.example.data.ai

import android.graphics.Bitmap
import com.example.data.util.ArabicTextNormalizer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Clearly labeled placeholder OCR repository used while Firebase AI Logic is disabled.
 * Demonstrates parsing the Arabic handwritten quantity symbol `عـــ` (عدد المادة) into
 * clean structured table rows bound directly to the workshop the user opened.
 */
class PlaceholderAiRepository : AiRepository {
    override val isPlaceholderMode: Boolean = true

    private val cycleIndex = AtomicInteger(0)

    override suspend fun extractLedgerPage(
        bitmap: Bitmap,
        knownWorkshops: List<String>,
        preferredWorkshopName: String?
    ): ExtractedLedgerResult {
        delay(550)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val workshopName = preferredWorkshopName?.takeIf { it.isNotBlank() }
            ?: knownWorkshops.firstOrNull()
            ?: "ورشة جديدة"
        val scenario = cycleIndex.getAndIncrement() % 2
        val notice = "وضع المعاينة التجريبي: لقراءة صورك الحقيقية بخط اليد تلقائياً (بما في ذلك رمز عـــ)، يلزم تفعيل Firebase AI Logic."

        // Raw sample lines demonstrating how `عـــ` notation is parsed into quantity
        val rawRows = if (scenario == 0) {
            listOf(
                Triple("سيخ حديد 12 ملم عـــ 10", 18.0, false),
                Triple("أكياس إسمنت أبيض عـــ ٥", 26.0, false),
                Triple("مفصلات باب ثقيل عـــ 4 [مراجعة]", 35.0, true),
                Triple("بوية أساس رمادي عـــ ٢", 95.0, false)
            )
        } else {
            listOf(
                Triple("قطع كوع PVC بوصة عـــ 8", 12.0, false),
                Triple("مفتاح قاطع كهرباء عـــ ٣", 45.0, false),
                Triple("سلك نحاس 4 ملم عـــ 2 [مراجعة]", 140.0, true)
            )
        }

        val items = rawRows.map { (rawLine, unitPrice, flagged) ->
            val parsed = ArabicTextNormalizer.parseAinQuantityNotation(rawLine)
            val description = parsed?.first ?: rawLine
            val qtyStr = parsed?.second ?: "1"
            val qtyNum = qtyStr.toDoubleOrNull() ?: 1.0
            val total = qtyNum * unitPrice
            ExtractedLineItem(
                itemDescription = description,
                itemConfidence = if (flagged) 63 else 94,
                quantity = qtyStr,
                quantityConfidence = if (flagged) 66 else 92,
                unitPrice = unitPrice,
                totalAmount = total,
                amountConfidence = if (flagged) 60 else 93,
                entryDate = today,
                dateConfidence = 95,
                needsReview = flagged,
                reviewNote = if (flagged) "تم رصد رمز (عـــ $qtyStr) بخط خفيف — يرجى التأكد من العدد والسعر مقابل الصورة." else ""
            )
        }

        return ExtractedLedgerResult(
            workshopName = workshopName,
            workshopConfidence = if (preferredWorkshopName != null) 100 else 86,
            pageDate = today,
            dateConfidence = 94,
            items = items,
            overallNotes = "[نموذج تجريبي] تم تحويل رمز عـــ إلى خانة العدد تلقائياً (${bitmap.width}×${bitmap.height})",
            isPlaceholder = true,
            noticeMessage = notice
        )
    }
}
