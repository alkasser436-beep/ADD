package com.example.data.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.local.AppDatabase
import com.example.data.local.LedgerEntryEntity
import com.example.data.local.LedgerPageEntity
import com.example.data.local.WorkshopEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat { XLSX, CSV, SQLITE }

data class ExportResult(
    val file: File,
    val mimeType: String,
    val format: ExportFormat
)

/**
 * Generates real, standards-compliant:
 * 1. Excel (.xlsx) OpenXML workbook via ZipOutputStream with RTL Arabic sheets:
 *    - Sheet 1: ملخص الورشات (Summary)
 *    - Sheets 2..N: One sheet per workshop
 *    - Final Sheet: تحتاج مراجعة (Needs Review)
 * 2. CSV (.csv) with UTF-8 BOM so Microsoft Excel renders Arabic properly
 * 3. SQLite (.db) self-contained database backup
 */
object ExportManager {

    private data class StyledCell(
        val value: String,
        val isNumeric: Boolean = false,
        val styleIndex: Int = STYLE_DEFAULT
    )

    private data class ExcelSheetData(
        val name: String,
        val columnWidths: List<Double>,
        val rows: List<List<StyledCell>>
    )

    // Style indices defined in styles.xml below
    private const val STYLE_DEFAULT = 0
    private const val STYLE_HEADER = 1
    private const val STYLE_REVIEW = 2
    private const val STYLE_TOTAL = 3
    private const val STYLE_VERIFIED = 4
    private const val STYLE_ALT_ROW = 5

    private fun getExportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun timestampSlug(): String =
        SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())

    suspend fun exportExcelXlsx(
        context: Context,
        workshops: List<WorkshopEntity>,
        pages: List<LedgerPageEntity>,
        entries: List<LedgerEntryEntity>
    ): ExportResult = withContext(Dispatchers.IO) {
        val workshopMap = workshops.associateBy { it.id }
        val pageMap = pages.associateBy { it.id }
        val sheets = mutableListOf<ExcelSheetData>()
        val usedSheetNames = mutableSetOf<String>()

        fun uniqueSheetName(raw: String, fallbackIdx: Int): String {
            var candidate = ArabicTextNormalizer.sanitizeExcelSheetName(raw, fallbackIdx)
            var suffix = 2
            while (candidate in usedSheetNames) {
                val tail = "_$suffix"
                candidate = candidate.take(31 - tail.length) + tail
                suffix++
            }
            usedSheetNames.add(candidate)
            return candidate
        }

        // Sheet 1: Summary (ملخص الورشات)
        val summaryRows = mutableListOf<List<StyledCell>>()
        summaryRows.add(
            listOf(
                StyledCell("اسم الورشة", styleIndex = STYLE_HEADER),
                StyledCell("اسم المجلد", styleIndex = STYLE_HEADER),
                StyledCell("عدد الصور", styleIndex = STYLE_HEADER),
                StyledCell("عدد البنود", styleIndex = STYLE_HEADER),
                StyledCell("تحتاج مراجعة", styleIndex = STYLE_HEADER),
                StyledCell("آخر تاريخ", styleIndex = STYLE_HEADER),
                StyledCell("إجمالي القيمة", styleIndex = STYLE_HEADER),
                StyledCell("حالة المراجعة", styleIndex = STYLE_HEADER),
            )
        )
        var grandPages = 0
        var grandItems = 0
        var grandReview = 0
        var grandTotal = 0.0

        workshops.forEachIndexed { idx, w ->
            val wPages = pages.filter { it.workshopId == w.id }
            val wEntries = entries.filter { it.workshopId == w.id }
            val wReview = wEntries.count { it.needsReview && !it.isManuallyVerified }
            val wTotal = wEntries.sumOf { it.totalAmount }
            val lastDate = wPages.maxOfOrNull { it.pageDate } ?: "-"
            val statusText = if (wReview > 0) "تحتاج مراجعة ($wReview)" else "مكتملة"
            val rowStyle = if (wReview > 0) STYLE_REVIEW else if (idx % 2 == 1) STYLE_ALT_ROW else STYLE_DEFAULT

            grandPages += wPages.size
            grandItems += wEntries.size
            grandReview += wReview
            grandTotal += wTotal

            summaryRows.add(
                listOf(
                    StyledCell(w.canonicalName, styleIndex = rowStyle),
                    StyledCell("/Workshops/${w.folderName}/images/", styleIndex = rowStyle),
                    StyledCell(wPages.size.toString(), isNumeric = true, styleIndex = rowStyle),
                    StyledCell(wEntries.size.toString(), isNumeric = true, styleIndex = rowStyle),
                    StyledCell(wReview.toString(), isNumeric = true, styleIndex = rowStyle),
                    StyledCell(lastDate, styleIndex = rowStyle),
                    StyledCell(formatNumber(wTotal), isNumeric = true, styleIndex = rowStyle),
                    StyledCell(statusText, styleIndex = if (wReview > 0) STYLE_REVIEW else STYLE_VERIFIED),
                )
            )
        }
        summaryRows.add(
            listOf(
                StyledCell("الإجمالي الكلي", styleIndex = STYLE_TOTAL),
                StyledCell("${workshops.size} ورشة", styleIndex = STYLE_TOTAL),
                StyledCell(grandPages.toString(), isNumeric = true, styleIndex = STYLE_TOTAL),
                StyledCell(grandItems.toString(), isNumeric = true, styleIndex = STYLE_TOTAL),
                StyledCell(grandReview.toString(), isNumeric = true, styleIndex = STYLE_TOTAL),
                StyledCell("-", styleIndex = STYLE_TOTAL),
                StyledCell(formatNumber(grandTotal), isNumeric = true, styleIndex = STYLE_TOTAL),
                StyledCell(if (grandReview > 0) "تحتاج مراجعة" else "جميعها موثّقة", styleIndex = STYLE_TOTAL),
            )
        )
        sheets.add(
            ExcelSheetData(
                name = uniqueSheetName("ملخص الورشات", 1),
                columnWidths = listOf(26.0, 32.0, 12.0, 12.0, 14.0, 14.0, 16.0, 18.0),
                rows = summaryRows
            )
        )

        // Sheets 2..N: One sheet per workshop
        workshops.forEachIndexed { idx, w ->
            val wEntries = entries.filter { it.workshopId == w.id }
            val rows = mutableListOf<List<StyledCell>>()
            rows.add(
                listOf(
                    StyledCell("التاريخ", styleIndex = STYLE_HEADER),
                    StyledCell("ملف الصورة", styleIndex = STYLE_HEADER),
                    StyledCell("الوصف / البند", styleIndex = STYLE_HEADER),
                    StyledCell("الكمية", styleIndex = STYLE_HEADER),
                    StyledCell("سعر الوحدة", styleIndex = STYLE_HEADER),
                    StyledCell("الإجمالي", styleIndex = STYLE_HEADER),
                    StyledCell("ثقة القراءة", styleIndex = STYLE_HEADER),
                    StyledCell("الحالة", styleIndex = STYLE_HEADER),
                    StyledCell("ملاحظة المراجعة", styleIndex = STYLE_HEADER),
                )
            )
            wEntries.forEachIndexed { rIdx, e ->
                val isPending = e.needsReview && !e.isManuallyVerified
                val style = when {
                    isPending -> STYLE_REVIEW
                    e.isManuallyVerified -> STYLE_VERIFIED
                    rIdx % 2 == 1 -> STYLE_ALT_ROW
                    else -> STYLE_DEFAULT
                }
                val fileName = pageMap[e.pageId]?.archivedFileName ?: "-"
                val minConf = minOf(e.itemConfidence, e.amountConfidence, e.quantityConfidence)
                val status = when {
                    isPending -> "[مراجعة]"
                    e.isManuallyVerified -> "تم الاعتماد"
                    else -> "تلقائي"
                }
                rows.add(
                    listOf(
                        StyledCell(e.entryDate, styleIndex = style),
                        StyledCell(fileName, styleIndex = style),
                        StyledCell(e.itemDescription, styleIndex = style),
                        StyledCell(e.quantity, styleIndex = style),
                        StyledCell(formatNumber(e.unitPrice), isNumeric = true, styleIndex = style),
                        StyledCell(formatNumber(e.totalAmount), isNumeric = true, styleIndex = style),
                        StyledCell("$minConf%", styleIndex = style),
                        StyledCell(status, styleIndex = style),
                        StyledCell(e.reviewNote, styleIndex = style),
                    )
                )
            }
            val wSum = wEntries.sumOf { it.totalAmount }
            rows.add(
                listOf(
                    StyledCell("إجمالي الورشة", styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                    StyledCell("${wEntries.size} بند", styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                    StyledCell(formatNumber(wSum), isNumeric = true, styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                    StyledCell("", styleIndex = STYLE_TOTAL),
                )
            )
            sheets.add(
                ExcelSheetData(
                    name = uniqueSheetName(w.canonicalName, idx + 2),
                    columnWidths = listOf(14.0, 26.0, 34.0, 12.0, 13.0, 14.0, 13.0, 14.0, 30.0),
                    rows = rows
                )
            )
        }

        // Final Sheet: Needs Review (تحتاج مراجعة)
        val reviewRows = mutableListOf<List<StyledCell>>()
        reviewRows.add(
            listOf(
                StyledCell("الورشة", styleIndex = STYLE_HEADER),
                StyledCell("التاريخ", styleIndex = STYLE_HEADER),
                StyledCell("ملف الصورة", styleIndex = STYLE_HEADER),
                StyledCell("البند", styleIndex = STYLE_HEADER),
                StyledCell("الكمية", styleIndex = STYLE_HEADER),
                StyledCell("المبلغ", styleIndex = STYLE_HEADER),
                StyledCell("ثقة البند", styleIndex = STYLE_HEADER),
                StyledCell("ثقة المبلغ", styleIndex = STYLE_HEADER),
                StyledCell("سبب المراجعة", styleIndex = STYLE_HEADER),
            )
        )
        val pendingEntries = entries.filter { it.needsReview && !it.isManuallyVerified }
        if (pendingEntries.isEmpty()) {
            reviewRows.add(
                listOf(
                    StyledCell("لا توجد بنود تحتاج مراجعة حالياً — جميع البيانات موثّقة.", styleIndex = STYLE_VERIFIED)
                )
            )
        } else {
            pendingEntries.forEach { e ->
                val wName = workshopMap[e.workshopId]?.canonicalName ?: "-"
                val fileName = pageMap[e.pageId]?.archivedFileName ?: "-"
                reviewRows.add(
                    listOf(
                        StyledCell(wName, styleIndex = STYLE_REVIEW),
                        StyledCell(e.entryDate, styleIndex = STYLE_REVIEW),
                        StyledCell(fileName, styleIndex = STYLE_REVIEW),
                        StyledCell(e.itemDescription, styleIndex = STYLE_REVIEW),
                        StyledCell(e.quantity, styleIndex = STYLE_REVIEW),
                        StyledCell(formatNumber(e.totalAmount), isNumeric = true, styleIndex = STYLE_REVIEW),
                        StyledCell("${e.itemConfidence}%", styleIndex = STYLE_REVIEW),
                        StyledCell("${e.amountConfidence}%", styleIndex = STYLE_REVIEW),
                        StyledCell(e.reviewNote.ifBlank { "[مراجعة] تحقق من الصورة الأصلية" }, styleIndex = STYLE_REVIEW),
                    )
                )
            }
        }
        sheets.add(
            ExcelSheetData(
                name = uniqueSheetName("تحتاج مراجعة", sheets.size + 1),
                columnWidths = listOf(24.0, 14.0, 26.0, 32.0, 12.0, 14.0, 11.0, 11.0, 34.0),
                rows = reviewRows
            )
        )

        val outFile = File(getExportsDir(context), "workshops_ledger_${timestampSlug()}.xlsx")
        writeXlsxZip(outFile, sheets)
        ExportResult(
            file = outFile,
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            format = ExportFormat.XLSX
        )
    }

    suspend fun exportCsv(
        context: Context,
        workshops: List<WorkshopEntity>,
        pages: List<LedgerPageEntity>,
        entries: List<LedgerEntryEntity>
    ): ExportResult = withContext(Dispatchers.IO) {
        val workshopMap = workshops.associateBy { it.id }
        val pageMap = pages.associateBy { it.id }
        val outFile = File(getExportsDir(context), "workshops_ledger_${timestampSlug()}.csv")
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel detects Arabic correctly
        sb.append('\uFEFF')
        sb.appendLine("الورشة,المجلد,التاريخ,ملف الصورة,الوصف,الكمية,سعر الوحدة,الإجمالي,العملة,ثقة البند,ثقة المبلغ,الحالة,ملاحظة المراجعة")
        entries.forEach { e ->
            val w = workshopMap[e.workshopId]
            val p = pageMap[e.pageId]
            val status = when {
                e.needsReview && !e.isManuallyVerified -> "[مراجعة]"
                e.isManuallyVerified -> "معتمد"
                else -> "تلقائي"
            }
            sb.appendLine(
                listOf(
                    csvEsc(w?.canonicalName ?: "-"),
                    csvEsc("/Workshops/${w?.folderName ?: "-"}/images/"),
                    csvEsc(e.entryDate),
                    csvEsc(p?.archivedFileName ?: "-"),
                    csvEsc(e.itemDescription),
                    csvEsc(e.quantity),
                    formatNumber(e.unitPrice),
                    formatNumber(e.totalAmount),
                    csvEsc(e.currency),
                    "${e.itemConfidence}%",
                    "${e.amountConfidence}%",
                    csvEsc(status),
                    csvEsc(e.reviewNote)
                ).joinToString(",")
            )
        }
        outFile.writeText(sb.toString(), StandardCharsets.UTF_8)
        ExportResult(
            file = outFile,
            mimeType = "text/csv",
            format = ExportFormat.CSV
        )
    }

    suspend fun exportSqliteDatabase(context: Context, database: AppDatabase): ExportResult =
        withContext(Dispatchers.IO) {
            try {
                database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
            } catch (_: Exception) {
                // Safe with TRUNCATE journal mode
            }
            val dbFile = context.getDatabasePath(AppDatabase.DB_NAME)
            val outFile = File(getExportsDir(context), "workshop_ledger_backup_${timestampSlug()}.db")
            if (dbFile.exists()) {
                dbFile.copyTo(outFile, overwrite = true)
            }
            ExportResult(
                file = outFile,
                mimeType = "application/octet-stream",
                format = ExportFormat.SQLITE
            )
        }

    fun shareExportedFile(context: Context, result: ExportResult) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "تصدير دفتر الورشات - ${result.file.name}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "مشاركة / حفظ ملف التصدير")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun csvEsc(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun formatNumber(value: Double): String =
        if (value % 1.0 == 0.0) String.format(Locale.US, "%.0f", value)
        else String.format(Locale.US, "%.2f", value)

    private fun writeXlsxZip(outFile: File, sheets: List<ExcelSheetData>) {
        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun putXml(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }

            putXml("[Content_Types].xml", buildContentTypesXml(sheets.size))
            putXml("_rels/.rels", buildRootRelsXml())
            putXml("xl/workbook.xml", buildWorkbookXml(sheets))
            putXml("xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            putXml("xl/styles.xml", buildStylesXml())

            sheets.forEachIndexed { idx, sheet ->
                putXml("xl/worksheets/sheet${idx + 1}.xml", buildWorksheetXml(sheet))
            }
        }
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun buildWorkbookXml(sheets: List<ExcelSheetData>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<sheets>""")
        sheets.forEachIndexed { idx, s ->
            append("""<sheet name="${xmlEsc(s.name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("""</sheets></workbook>""")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""</Relationships>""")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="11"/><name val="Calibri"/><color rgb="FF18221D"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF78350F"/></font>
    <font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF064E3B"/></font>
  </fonts>
  <fills count="7">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F5132"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD5EADF"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF4F1EA"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFC5CEC8"/></left>
      <right style="thin"><color rgb="FFC5CEC8"/></right>
      <top style="thin"><color rgb="FFC5CEC8"/></top>
      <bottom style="thin"><color rgb="FFC5CEC8"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="6">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="right" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="right" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="right" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="5" borderId="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="right" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="6" borderId="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center" horizontal="right" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun buildWorksheetXml(sheet: ExcelSheetData): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        // Enable Right-To-Left view for Arabic Excel sheets
        append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
        append("""<cols>""")
        sheet.columnWidths.forEachIndexed { idx, width ->
            append("""<col min="${idx + 1}" max="${idx + 1}" width="$width" customWidth="1"/>""")
        }
        append("""</cols>""")
        append("""<sheetData>""")
        sheet.rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            val ht = if (rIdx == 0) 26 else 22
            append("""<row r="$rowNum" ht="$ht" customHeight="1">""")
            row.forEachIndexed { cIdx, cell ->
                val ref = "${columnLetter(cIdx)}$rowNum"
                val numVal = if (cell.isNumeric) cell.value.toDoubleOrNull() else null
                if (numVal != null) {
                    append("""<c r="$ref" s="${cell.styleIndex}"><v>${cell.value}</v></c>""")
                } else {
                    append("""<c r="$ref" t="inlineStr" s="${cell.styleIndex}"><is><t>${xmlEsc(cell.value)}</t></is></c>""")
                }
            }
            append("""</row>""")
        }
        append("""</sheetData></worksheet>""")
    }

    private fun columnLetter(zeroBasedIndex: Int): String {
        var idx = zeroBasedIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = idx / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEsc(raw: String): String = buildString(raw.length) {
        for (ch in raw) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') append(ch)
                }
            }
        }
    }
}
