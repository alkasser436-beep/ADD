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
أنت خبير قراءة دفاتر الورشات والمواد المكتوبة بخط اليد (عربي وإنجليزي وأرقام) حتى لو كان الخط غير واضح أو سريعاً.
قواعد الاستخراج الدقيقة:
1. رمز العدد (عـــ): في صفحات الورشات، حرف "عـــ" أو "عـ" الممدود أو "ع/" أو "عدد" يشير دائماً إلى (الكمية / العدد) للمادة الموجودة في نفس السطر. غالباً يُكتب الرقم **فوق** ذيل "عـــ" الممدود أو بجانبه مباشرة (مثال: "سكك سحب مخفية cm50 ايكوتاك عـــ" وفوقها "18" تعني quantity="18"). حوّل الأرقام الهندية (٠-٩) إلى إنجليزية (0-9).
2. إذا وُجد رمز "عـــ" فارغاً في نهاية السطر بدون أي رقم فوقه أو بجانبه (مثال: "جوان عـــ")، فلا تختلق الرقم "1"! ضع quantity="" و quantityConfidence=0 و needsReview=true و reviewNote="العدد غير مكتوب بجانب رمز عـــ".
3. احفظ الأسماء العربية والمصطلحات والمقاسات والماركات الإنجليزية كما هي بدقة (مثال: cm50، ono، KDS، ايكوتاك، سكك سحب مخفية، مفصلات، قفل، جوان). احذف رمز "عـــ" من نص itemDescription.
4. تجاهل العلامات المائية الخلفية المطبوعة في الدفتر (مثل VAF أو الأشكال الهندسية الباهتة)، وتجاهل أي أسطر مقصوصة أو بقايا ظاهرة من صفحة سابقة فوق خط/عنوان الصفحة الحالية.
5. كثير من الصفحات تسجّل المواد والأعداد فقط بدون أسعار: إذا لم تُكتب أسعار فضع unitPrice=0 و totalAmount=0 ولا ترفع needsReview=true لمجرد غياب السعر، ولا تختلق أرقاماً.
6. أضف نسبة ثقة واقعية (0-100) لكل حقل، وضع needsReview=true فقط إذا كان الخط غير واضح، أو العدد مفقود، أو يوجد رقم/كلمة مشكوك بها، مع توضيح السبب في reviewNote.
7. الفواتير المطبوعة: إذا كانت الصورة فاتورة مطبوعة بأعمدة (مثل: الرمز / الصنف / الكمية / الإفرادي / الإجمالي)، فاستخرج كل صف بدقة في items مع الكمية وunitPrice وtotalAmount والعملة الظاهرة (مثل USD/$ عند ذكر دولار أمريكي)، وتجاهل إشارات الصح أو الدوائر اليدوية والحسابات الجانبية العشوائية أسفل الفاتورة.
"""
    }
}
