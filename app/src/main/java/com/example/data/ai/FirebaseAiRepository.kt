package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.util.ArabicTextNormalizer
import com.example.data.util.ImageProcessor
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_OCR_IMAGE_SIDE = 1600

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Live Gemini Vision OCR repository powered by Firebase AI Logic.
 * Uses `gemini-4-hydrogen` (ThinkingLevel.LOW) with automatic failover to
 * `gemini-3.5-flash-lite` (ThinkingLevel.MINIMAL) and strict structured JSON output.
 *
 * Explicitly trained via system instruction to understand messy Arabic/English
 * handwriting and the workshop ledger abbreviation `عـــ` + number = quantity.
 */
class FirebaseAiRepository : AiRepository {
    override val isPlaceholderMode: Boolean = false

    private val ledgerItemSchema = Schema.obj(
        properties = mapOf(
            "itemDescription" to Schema.string(
                description = "وصف المادة أو العمل كما هو مكتوب في السطر (عربي أو إنجليزي). أضف [مراجعة] فقط إذا كانت هناك كلمة غير واضحة تماماً."
            ),
            "itemConfidence" to Schema.integer(description = "نسبة الثقة في قراءة وصف المادة من 0 إلى 100"),
            "quantity" to Schema.string(
                description = "العدد أو الكمية. إذا وُجد رمز عـــ أو عـ أو ع/ أو عدد وعليه أو بجانبه رقم في نفس السطر فاستخرج الرقم هنا بالأرقام الإنجليزية (0-9)."
            ),
            "quantityConfidence" to Schema.integer(description = "نسبة الثقة في قراءة العدد/الكمية من 0 إلى 100"),
            "unitPrice" to Schema.double(description = "سعر الوحدة إن وجد، وإلا 0"),
            "totalAmount" to Schema.double(description = "المبلغ الإجمالي لهذا السطر، وإلا 0"),
            "amountConfidence" to Schema.integer(description = "نسبة الثقة في قراءة المبلغ من 0 إلى 100"),
            "currency" to Schema.string(description = "العملة مثل ر.س أو ج.م أو د.أ أو USD. الافتراضي ر.س"),
            "entryDate" to Schema.string(description = "تاريخ السطر بصيغة YYYY-MM-DD إن وجد"),
            "dateConfidence" to Schema.integer(description = "نسبة الثقة في قراءة التاريخ من 0 إلى 100"),
            "needsReview" to Schema.boolean(description = "true إذا كان الخط غير واضح أو أي رقم/كلمة مشكوك بها"),
            "reviewNote" to Schema.string(description = "سبب المراجعة بالعربية باختصار إن كانت needsReview=true، وإلا نص فارغ")
        )
    )

    private val ledgerSchema = Schema.obj(
        properties = mapOf(
            "workshopName" to Schema.string(description = "اسم الورشة أو صاحب الورشة الظاهر أعلى الصفحة"),
            "workshopConfidence" to Schema.integer(description = "نسبة الثقة في قراءة اسم الورشة من 0 إلى 100"),
            "pageDate" to Schema.string(description = "التاريخ العام للصفحة بصيغة YYYY-MM-DD"),
            "dateConfidence" to Schema.integer(description = "نسبة الثقة في قراءة تاريخ الصفحة من 0 إلى 100"),
            "overallNotes" to Schema.string(description = "ملاحظات عامة قصيرة حول وضوح الصفحة أو خط اليد"),
            "items" to Schema.array(
                items = ledgerItemSchema,
                description = "قائمة بجميع الأسطر/البنود المستخرجة من صفحة الدفتر بالترتيب"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(AiRepository.LEDGER_OCR_SYSTEM_PROMPT.trimIndent())
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = ledgerSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    override suspend fun extractLedgerPage(
        bitmap: Bitmap,
        knownWorkshops: List<String>,
        preferredWorkshopName: String?
    ): ExtractedLedgerResult {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val safeBitmap = ImageProcessor.scaleDownIfNeeded(bitmap, MAX_OCR_IMAGE_SIDE)

        val promptText = buildString {
            appendLine("اقرأ صفحة دفتر الورشات المرفقة بدقة عالية رغم أي ميلان أو بهتان أو خط يد غير واضح.")
            if (!preferredWorkshopName.isNullOrBlank()) {
                appendLine("اسم الورشة المختارة مسبقاً من المستخدم: \"$preferredWorkshopName\". استخدم هذا الاسم ما لم يظهر خلافه بوضوح.")
            } else if (knownWorkshops.isNotEmpty()) {
                appendLine("الورشات المسجّلة مسبقاً لتوحيد التهجئة إن تطابقت: ${knownWorkshops.joinToString("، ")}.")
            }
            appendLine("تاريخ اليوم المرجعي إن لم يظهر تاريخ في الصفحة: $today")
            appendLine("تذكير حاسم: رمز \"عـــ\" أو \"عـ\" أو \"ع/\" أو \"عدد\" وعليه أو بجانبه رقم في نفس السطر يعني عدد/كمية المادة في ذلك السطر، فضعه في حقل quantity بالأرقام الإنجليزية (0-9).")
            appendLine("اقرأ كل بند كصف منفصل في items. إذا لم يُكتب سعر فضع unitPrice=0 و totalAmount=0 ولا تختلق أرقاماً.")
            appendLine("أي كلمة أو رقم مشكوك فيه ضع عليه needsReview=true وخفّض نسبة الثقة وأضف ملاحظة واضحة في reviewNote.")
        }

        val inputContent = content {
            image(safeBitmap)
            text(promptText)
        }

        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("لم يُرجع نموذج الذكاء الاصطناعي بيانات من الصورة. جرّب التقاط صورة أوضح.")
        }

        val json = JSONObject(rawJson)
        val workshopName = json.optString("workshopName")
            .ifBlank { preferredWorkshopName.orEmpty() }
            .ifBlank { "ورشة غير مسماة" }
        val workshopConfidence = json.optInt("workshopConfidence", 70).coerceIn(0, 100)
        val pageDate = ArabicTextNormalizer.normalizeDigits(
            json.optString("pageDate").ifBlank { today }
        )
        val dateConfidence = json.optInt("dateConfidence", 75).coerceIn(0, 100)
        val overallNotes = json.optString("overallNotes", "")

        val itemsArray = json.optJSONArray("items")
        val extractedItems = mutableListOf<ExtractedLineItem>()
        if (itemsArray != null) {
            for (i in 0 until itemsArray.length()) {
                val obj = itemsArray.optJSONObject(i) ?: continue
                var desc = obj.optString("itemDescription").trim()
                if (desc.isEmpty()) continue

                var qtyRaw = ArabicTextNormalizer.normalizeDigits(obj.optString("quantity").trim())
                // Extra deterministic safety pass for Arabic handwritten `عـــ` count notation
                val parsedAin = ArabicTextNormalizer.parseAinQuantityNotation(desc)
                if (parsedAin != null) {
                    desc = parsedAin.first
                    if (qtyRaw.isBlank() || qtyRaw == "1") {
                        qtyRaw = parsedAin.second
                    }
                }
                if (qtyRaw.isBlank()) qtyRaw = "1"

                val itemConf = obj.optInt("itemConfidence", 70).coerceIn(0, 100)
                val qtyConf = obj.optInt("quantityConfidence", 70).coerceIn(0, 100)
                val unitPrice = obj.optDouble("unitPrice", 0.0).takeIf { !it.isNaN() } ?: 0.0
                val totalAmountRaw = obj.optDouble("totalAmount", 0.0).takeIf { !it.isNaN() } ?: 0.0
                val qtyNumeric = qtyRaw.toDoubleOrNull()
                val totalAmount = if (totalAmountRaw == 0.0 && unitPrice > 0.0 && qtyNumeric != null) {
                    unitPrice * qtyNumeric
                } else {
                    totalAmountRaw
                }
                val amountConf = obj.optInt("amountConfidence", 70).coerceIn(0, 100)
                val currency = obj.optString("currency").ifBlank { "ر.س" }
                val entryDate = ArabicTextNormalizer.normalizeDigits(
                    obj.optString("entryDate").ifBlank { pageDate }
                )
                val entryDateConf = obj.optInt("dateConfidence", dateConfidence).coerceIn(0, 100)
                val needsReview = obj.optBoolean("needsReview", false) ||
                    itemConf < 75 || qtyConf < 75 || (totalAmount > 0.0 && amountConf < 75)
                val reviewNote = obj.optString("reviewNote").trim()

                extractedItems.add(
                    ExtractedLineItem(
                        itemDescription = if (needsReview && !desc.contains("[مراجعة]")) "$desc [مراجعة]" else desc,
                        itemConfidence = itemConf,
                        quantity = qtyRaw,
                        quantityConfidence = qtyConf,
                        unitPrice = unitPrice,
                        totalAmount = totalAmount,
                        amountConfidence = amountConf,
                        currency = currency,
                        entryDate = entryDate,
                        dateConfidence = entryDateConf,
                        needsReview = needsReview,
                        reviewNote = reviewNote
                    )
                )
            }
        }

        return ExtractedLedgerResult(
            workshopName = preferredWorkshopName?.takeIf { it.isNotBlank() } ?: workshopName,
            workshopConfidence = if (!preferredWorkshopName.isNullOrBlank()) maxOf(workshopConfidence, 95) else workshopConfidence,
            pageDate = pageDate,
            dateConfidence = dateConfidence,
            items = extractedItems,
            overallNotes = overallNotes,
            isPlaceholder = false,
            noticeMessage = ""
        )
    }
}
