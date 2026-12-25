package com.example.data.ai

import android.graphics.Bitmap

data class ExtractedLineItem(
    val itemDescription: String,
    val itemConfidence: Int,
    val quantity: String,
    val quantityConfidence: Int,
    val unitPrice: Double,
    val totalAmount: Double,
    val amountConfidence: Int,
    val currency: String = "ر.س",
    val entryDate: String,
    val dateConfidence: Int,
    val needsReview: Boolean,
    val reviewNote: String = ""
)

data class ExtractedLedgerResult(
    val workshopName: String,
    val workshopConfidence: Int,
    val pageDate: String,
    val dateConfidence: Int,
    val items: List<ExtractedLineItem>,
    val overallNotes: String,
    val isPlaceholder: Boolean,
    val noticeMessage: String
)

/**
 * Single AI boundary for multimodal handwritten ledger OCR.
 *
 * Domain instruction for Gemini Vision when Firebase AI Logic is enabled:
 * - Carefully decipher messy Arabic/English handwriting, faded ink, and skewed photos.
 * - CRITICAL RULE FOR `عـــ`: On Arabic workshop ledger pages, a stretched letter
 *   `عـــ` (or `عـ` / `عدد`) with a number written on or next to it ALWAYS represents
 *   the QUANTITY (عدد المادة) for the material/item on that same row. Extract that
 *   number strictly into the `quantity` field (converting Arabic-Indic digits ٠-٩ to 0-9).
 * - Assign a realistic confidence score (0-100) per field and flag unclear words or
 *   numbers with `needsReview = true` and `[مراجعة]` in the review note.
 */
interface AiRepository {
    val isPlaceholderMode: Boolean
    suspend fun extractLedgerPage(
        bitmap: Bitmap,
        knownWorkshops: List<String>,
        preferredWorkshopName: String? = null
    ): ExtractedLedgerResult

    companion object {
        const val LEDGER_OCR_SYSTEM_PROMPT = """
أنت خبير قراءة دفاتر الورشات المكتوبة بخط اليد (عربي وإنجليزي وأرقام).
قواعد الاستخراج الدقيقة:
1. إذا وُجد رمز "عـــ" أو "عـ" أو "ع/" أو "عدد" وعليه أو بجانبه رقم في نفس السطر، فهذا يعني (عدد/كمية المادة) في ذلك السطر، ويجب وضعه في حقل quantity بعد تحويل الأرقام الهندية إلى إنجليزية.
2. استخرج كل سطر كصف مستقل يتضمن: وصف المادة/العمل، العدد (quantity)، سعر الوحدة، المبلغ الإجمالي، والتاريخ.
3. أضف نسبة ثقة (0-100) لكل حقل، وأي كلمة أو رقم غير واضح ضع عليه needsReview=true مع ملاحظة توضح السبب.
"""
    }
}
