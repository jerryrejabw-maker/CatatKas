package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.toColorInt
import com.example.data.model.ExportReportData
import com.example.data.model.GoogleSheetsExportMode
import com.example.data.model.GoogleSheetsExportResult
import com.example.data.model.TransactionType
import com.example.data.repository.BackupSnapshotBundle
import com.example.domain.formatDateShort
import com.example.domain.formatDateTime
import com.example.domain.formatRupiah
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

object ReportExportManager {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun generatePdfBytes(report: ExportReportData): ByteArray = withContext(Dispatchers.Default) {
        val doc = PdfDocument()
        try {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val headerPaint = Paint().apply { color = "#059669".toColorInt() }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = "#D1FAE5".toColorInt()
            textSize = 11f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = "#065F46".toColorInt()
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = "#111827".toColorInt()
            textSize = 10.5f
            isAntiAlias = true
        }
        val boldBodyPaint = Paint().apply {
            color = "#111827".toColorInt()
            textSize = 10.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val mutedPaint = Paint().apply {
            color = "#6B7280".toColorInt()
            textSize = 9.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = "#D1FAE5".toColorInt()
            strokeWidth = 1f
        }

        val periodLabel = report.periodLabel
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 86f, headerPaint)
        canvas.drawText("CatatKas — Laporan Keuangan", margin, 38f, titlePaint)
        canvas.drawText(
            "Periode: $periodLabel  •  Dicetak: ${formatDateTime(System.currentTimeMillis())}",
            margin,
            62f,
            subtitlePaint
        )

        var y = 115f
        canvas.drawText("Ringkasan Arus Kas", margin, y, sectionPaint)
        y += 18f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        val summaryLines = buildList {
            add("Total Pemasukan" to formatRupiah(report.totalIncome))
            add("Total Pengeluaran" to formatRupiah(report.totalExpense))
            add("Saldo Bersih" to formatRupiah(report.netCashflow, showPlusSign = true))
            add("Rasio Tabungan" to "${report.savingsRatePercent.roundToInt()}%")
            add("Jumlah Transaksi" to "${report.transactions.size} transaksi")
            if (report.isMonthlyComparisonAvailable) {
                add("Pengeluaran Bulan Sebelumnya" to formatRupiah(report.prevMonthExpense))
                add(
                    "Selisih Hemat vs Bulan Lalu" to if (report.prevMonthExpense > 0L) {
                        if (report.totalSavedVsPrevMonth >= 0L) "Hemat ${formatRupiah(report.totalSavedVsPrevMonth)}"
                        else "Naik ${formatRupiah(-report.totalSavedVsPrevMonth)}"
                    } else "Belum ada pembanding"
                )
            }
        }

        summaryLines.forEach { (label, value) ->
            canvas.drawText(label, margin, y, bodyPaint)
            canvas.drawText(value, 320f, y, boldBodyPaint)
            y += 18f
        }

        y += 12f
        canvas.drawText("Rincian Kategori Pengeluaran", margin, y, sectionPaint)
        y += 16f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        if (report.categoryBreakdowns.isEmpty()) {
            canvas.drawText("Belum ada pengeluaran pada periode ini.", margin, y, mutedPaint)
            y += 18f
        } else {
            report.categoryBreakdowns.forEach { item ->
                if (y > pageHeight - 60f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 50f
                }
                canvas.drawText("${item.category} (${item.transactionCount}x)", margin, y, bodyPaint)
                canvas.drawText(
                    "${formatRupiah(item.amount)} (${item.percentage.roundToInt()}%)",
                    320f,
                    y,
                    boldBodyPaint
                )
                y += 17f
            }
        }

        y += 14f
        if (y > pageHeight - 90f) {
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            y = 50f
        }

        canvas.drawText("Daftar Transaksi ($periodLabel)", margin, y, sectionPaint)
        y += 16f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 18f

        canvas.drawText("Tanggal", margin, y, boldBodyPaint)
        canvas.drawText("Kategori & Catatan", 125f, y, boldBodyPaint)
        canvas.drawText("Nominal", 430f, y, boldBodyPaint)
        y += 14f
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        if (report.transactions.isEmpty()) {
            canvas.drawText("Tidak ada transaksi tercatat pada periode ini.", margin, y, mutedPaint)
        } else {
            report.transactions.forEach { tx ->
                if (y > pageHeight - 50f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 50f
                }
                val dateText = formatDateShort(tx.occurredAtMillis)
                val desc = buildString {
                    append(tx.category)
                    if (tx.note.isNotBlank()) {
                        append(" - ")
                        append(tx.note.take(28))
                    }
                }
                val amountText = formatRupiah(
                    tx.amount,
                    showPlusSign = tx.parsedType == TransactionType.INCOME
                ).let { if (tx.parsedType == TransactionType.EXPENSE) "-$it" else it }

                canvas.drawText(dateText, margin, y, mutedPaint)
                canvas.drawText(desc, 125f, y, bodyPaint)
                canvas.drawText(amountText, 430f, y, boldBodyPaint)
                y += 17f
            }
        }

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        out.toByteArray()
        } finally {
            doc.close()
        }
    }

    suspend fun generateCsvBytes(report: ExportReportData): ByteArray = withContext(Dispatchers.Default) {
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM untuk Excel
        sb.appendLine("Laporan Keuangan CatatKas,${csvCell(report.periodLabel)}")
        sb.appendLine("Total Pemasukan,${report.totalIncome}")
        sb.appendLine("Total Pengeluaran,${report.totalExpense}")
        sb.appendLine("Arus Kas Bersih,${report.netCashflow}")
        sb.appendLine("Rasio Tabungan (%),${report.savingsRatePercent.roundToInt()}")
        sb.appendLine()
        sb.appendLine("Tanggal,Tipe,Kategori,Catatan,Metode Pembayaran,Mode Kategori,Nominal (IDR)")
        report.transactions.forEach { tx ->
            sb.appendLine(
                listOf(
                    csvCell(formatDateShort(tx.occurredAtMillis)),
                    csvCell(tx.parsedType.labelId),
                    csvCell(tx.category),
                    csvCell(tx.note),
                    csvCell(tx.paymentMethod),
                    csvCell(tx.parsedMode.labelId),
                    tx.amount.toString()
                ).joinToString(",")
            )
        }
        sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    suspend fun generateXlsxBytes(report: ExportReportData): ByteArray = withContext(Dispatchers.Default) {
        val summaryRows = mutableListOf<List<Any>>(
            listOf("CatatKas — Laporan Keuangan", report.periodLabel),
            listOf("Ringkasan", "Nilai"),
            listOf("Total Pemasukan (IDR)", report.totalIncome),
            listOf("Total Pengeluaran (IDR)", report.totalExpense),
            listOf("Arus Kas Bersih (IDR)", report.netCashflow),
            listOf("Rasio Tabungan (%)", report.savingsRatePercent.roundToInt().toLong()),
            listOf("Jumlah Transaksi", report.transactions.size.toLong())
        )
        if (report.isMonthlyComparisonAvailable) {
            summaryRows.add(listOf("Pengeluaran Bulan Lalu (IDR)", report.prevMonthExpense))
            summaryRows.add(listOf("Selisih Hemat vs Bulan Lalu (IDR)", report.totalSavedVsPrevMonth))
            summaryRows.add(listOf("", ""))
            summaryRows.add(listOf("Kategori", "Pengeluaran Bulan Ini", "Bulan Lalu", "Target Hemat (%)", "Status"))
            report.savingsStatuses.forEach { st ->
                summaryRows.add(
                    listOf(
                        st.category,
                        st.currentMonthExpense,
                        st.prevMonthExpense,
                        st.targetReductionPercent.toLong(),
                        st.status.labelId
                    )
                )
            }
        } else {
            summaryRows.add(listOf("", ""))
            summaryRows.add(listOf("Kategori Pengeluaran", "Total (IDR)", "Porsi (%)", "Jumlah Transaksi"))
            report.categoryBreakdowns.forEach { cb ->
                summaryRows.add(
                    listOf(
                        cb.category,
                        cb.amount,
                        cb.percentage.roundToInt().toLong(),
                        cb.transactionCount.toLong()
                    )
                )
            }
        }

        val txRows = mutableListOf<List<Any>>(
            listOf("Tanggal", "Jenis", "Kategori", "Catatan", "Metode Pembayaran", "Mode", "Nominal (IDR)")
        )
        report.transactions.forEach { tx ->
            txRows.add(
                listOf(
                    formatDateShort(tx.occurredAtMillis),
                    tx.parsedType.labelId,
                    tx.category,
                    tx.note,
                    tx.paymentMethod,
                    tx.parsedMode.labelId,
                    tx.amount
                )
            )
        }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zip, "xl/workbook.xml", WORKBOOK_XML)
            writeZipEntry(zip, "xl/_rels/workbook.xml.rels", WORKBOOK_RELS_XML)
            writeZipEntry(zip, "xl/styles.xml", STYLES_XML)
            writeZipEntry(zip, "xl/worksheets/sheet1.xml", buildSheetXml(summaryRows))
            writeZipEntry(zip, "xl/worksheets/sheet2.xml", buildSheetXml(txRows))
        }
        out.toByteArray()
    }

    suspend fun exportToGoogleSheets(
        accessToken: String,
        report: ExportReportData,
        mode: GoogleSheetsExportMode = GoogleSheetsExportMode.CREATE_NEW,
        existingSpreadsheetId: String? = null
    ): Result<GoogleSheetsExportResult> = withContext(Dispatchers.IO) {
        try {
            val periodLabel = report.periodLabel
            val jsonMediaType = "application/json".toMediaType()

            fun createNewSpreadsheet(title: String): Result<Pair<String, String>> {
                val createBody = JSONObject().apply {
                    put("properties", JSONObject().apply {
                        put("title", title)
                    })
                    put("sheets", JSONArray().apply {
                        put(JSONObject().apply {
                            put("properties", JSONObject().apply { put("title", "Ringkasan") })
                        })
                        put(JSONObject().apply {
                            put("properties", JSONObject().apply { put("title", "Transaksi") })
                        })
                    })
                }

                val createRequest = Request.Builder()
                    .url("https://sheets.googleapis.com/v4/spreadsheets")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .post(createBody.toString().toRequestBody(jsonMediaType))
                    .build()

                return httpClient.newCall(createRequest).execute().use { createResp ->
                    val createRespBody = createResp.body?.string().orEmpty()
                    if (!createResp.isSuccessful) {
                        Result.failure(
                            Exception("Google Sheets menolak permintaan (${createResp.code}): $createRespBody")
                        )
                    } else {
                        val createdJson = JSONObject(createRespBody)
                        val id = createdJson.getString("spreadsheetId")
                        val url = createdJson.optString(
                            "spreadsheetUrl",
                            "https://docs.google.com/spreadsheets/d/$id"
                        )
                        Result.success(id to url)
                    }
                }
            }

            var spreadsheetId = ""
            var spreadsheetUrl = ""
            var wasUpdatedExisting = false

            if (mode == GoogleSheetsExportMode.UPDATE_MASTER && !existingSpreadsheetId.isNullOrBlank()) {
                val clearBody = JSONObject().apply {
                    put("ranges", JSONArray(listOf("Ringkasan!A:Z", "Transaksi!A:Z")))
                }
                val clearRequest = Request.Builder()
                    .url("https://sheets.googleapis.com/v4/spreadsheets/$existingSpreadsheetId/values:batchClear")
                    .addHeader("Authorization", "Bearer $accessToken")
                    .post(clearBody.toString().toRequestBody(jsonMediaType))
                    .build()

                val clearResultCode = httpClient.newCall(clearRequest).execute().use { clearResp ->
                    if (clearResp.isSuccessful) {
                        200
                    } else if (clearResp.code == 404 || clearResp.code == 400) {
                        // File utama sudah dihapus di Drive atau sheet berubah — buat ulang otomatis
                        404
                    } else {
                        val errBody = clearResp.body?.string().orEmpty()
                        return@withContext Result.failure(
                            Exception("Gagal memperbarui spreadsheet utama (${clearResp.code}): $errBody")
                        )
                    }
                }

                if (clearResultCode == 200) {
                    spreadsheetId = existingSpreadsheetId
                    spreadsheetUrl = "https://docs.google.com/spreadsheets/d/$existingSpreadsheetId"
                    wasUpdatedExisting = true
                }
            }

            if (spreadsheetId.isBlank()) {
                val title = if (mode == GoogleSheetsExportMode.UPDATE_MASTER) {
                    "CatatKas - Buku Keuangan Utama"
                } else {
                    "CatatKas - Laporan $periodLabel"
                }
                val created = createNewSpreadsheet(title).getOrElse { return@withContext Result.failure(it) }
                spreadsheetId = created.first
                spreadsheetUrl = created.second
                wasUpdatedExisting = false
            }

            val summaryValues = JSONArray().apply {
                put(JSONArray(listOf("CatatKas — Laporan Keuangan", periodLabel)))
                put(JSONArray(listOf("Terakhir Diperbarui", formatDateTime(System.currentTimeMillis()))))
                put(JSONArray(listOf("Total Pemasukan", report.totalIncome)))
                put(JSONArray(listOf("Total Pengeluaran", report.totalExpense)))
                put(JSONArray(listOf("Arus Kas Bersih", report.netCashflow)))
                put(JSONArray(listOf("Rasio Tabungan (%)", report.savingsRatePercent.roundToInt())))
                put(JSONArray(listOf("Jumlah Transaksi", report.transactions.size)))
                if (report.isMonthlyComparisonAvailable) {
                    put(JSONArray(listOf("Pengeluaran Bulan Lalu", report.prevMonthExpense)))
                    put(JSONArray(listOf("Selisih Hemat vs Bulan Lalu", report.totalSavedVsPrevMonth)))
                    put(JSONArray(listOf("", "")))
                    put(JSONArray(listOf("Kategori", "Bulan Ini", "Bulan Lalu", "Target Hemat (%)", "Status")))
                    report.savingsStatuses.forEach { st ->
                        put(
                            JSONArray(
                                listOf(
                                    st.category,
                                    st.currentMonthExpense,
                                    st.prevMonthExpense,
                                    st.targetReductionPercent,
                                    st.status.labelId
                                )
                            )
                        )
                    }
                } else {
                    put(JSONArray(listOf("", "")))
                    put(JSONArray(listOf("Kategori Pengeluaran", "Total (IDR)", "Porsi (%)", "Jumlah Transaksi")))
                    report.categoryBreakdowns.forEach { cb ->
                        put(
                            JSONArray(
                                listOf(
                                    cb.category,
                                    cb.amount,
                                    cb.percentage.roundToInt(),
                                    cb.transactionCount
                                )
                            )
                        )
                    }
                }
            }

            val txValues = JSONArray().apply {
                put(JSONArray(listOf("Tanggal", "Jenis", "Kategori", "Catatan", "Metode", "Mode", "Nominal (IDR)")))
                report.transactions.forEach { tx ->
                    put(
                        JSONArray(
                            listOf(
                                formatDateShort(tx.occurredAtMillis),
                                tx.parsedType.labelId,
                                tx.category,
                                tx.note,
                                tx.paymentMethod,
                                tx.parsedMode.labelId,
                                tx.amount
                            )
                        )
                    )
                }
            }

            val batchUpdateBody = JSONObject().apply {
                put("valueInputOption", "USER_ENTERED")
                put("data", JSONArray().apply {
                    put(JSONObject().apply {
                        put("range", "Ringkasan!A1")
                        put("values", summaryValues)
                    })
                    put(JSONObject().apply {
                        put("range", "Transaksi!A1")
                        put("values", txValues)
                    })
                })
            }

            val updateRequest = Request.Builder()
                .url("https://sheets.googleapis.com/v4/spreadsheets/$spreadsheetId/values:batchUpdate")
                .addHeader("Authorization", "Bearer $accessToken")
                .post(batchUpdateBody.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(updateRequest).execute().use { updateResp ->
                if (!updateResp.isSuccessful) {
                    val errBody = updateResp.body?.string().orEmpty()
                    return@withContext Result.failure(
                        Exception("Spreadsheet tersedia, tetapi gagal mengisi baris (${updateResp.code}): $errBody")
                    )
                }
            }

            Result.success(
                GoogleSheetsExportResult(
                    spreadsheetId = spreadsheetId,
                    spreadsheetUrl = spreadsheetUrl,
                    wasUpdatedExisting = wasUpdatedExisting
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Gagal mengekspor ke Google Sheets."))
        }
    }

    suspend fun saveToCacheAndGetUri(
        context: Context,
        fileName: String,
        bytes: ByteArray
    ): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun serializeBackupJson(bundle: BackupSnapshotBundle): String {
        val root = JSONObject()
        root.put("app", "CatatKas")
        root.put("exportedAtMillis", System.currentTimeMillis())
        root.put("userId", bundle.userId)

        val txArray = JSONArray()
        bundle.transactions.forEach { tx ->
            txArray.put(
                JSONObject().apply {
                    put("id", tx.id)
                    put("type", tx.type)
                    put("amount", tx.amount)
                    put("category", tx.category)
                    put("note", tx.note)
                    put("paymentMethod", tx.paymentMethod)
                    put("categorizationMode", tx.categorizationMode)
                    put("occurredAtMillis", tx.occurredAtMillis)
                }
            )
        }
        root.put("transactions", txArray)

        val billArray = JSONArray()
        bundle.bills.forEach { b ->
            billArray.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("title", b.title)
                    put("amount", b.amount)
                    put("category", b.category)
                    put("nextDueMillis", b.nextDueMillis)
                    put("recurrence", b.recurrence)
                    put("paid", b.paid)
                }
            )
        }
        root.put("bills", billArray)

        val rulesArray = JSONArray()
        bundle.rules.forEach { r ->
            rulesArray.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("keyword", r.keyword)
                    put("type", r.type)
                    put("category", r.category)
                }
            )
        }
        root.put("categoryRules", rulesArray)

        val goalsArray = JSONArray()
        bundle.savingsGoals.forEach { g ->
            goalsArray.put(
                JSONObject().apply {
                    put("id", g.id)
                    put("category", g.category)
                    put("targetReductionPercent", g.targetReductionPercent)
                    if (g.customMonthlyCap != null) put("customMonthlyCap", g.customMonthlyCap)
                }
            )
        }
        root.put("savingsGoals", goalsArray)
        return root.toString(2)
    }

    private fun csvCell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    private fun writeZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun buildSheetXml(rows: List<List<Any>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            sb.append("""<row r="$rowNum">""")
            row.forEachIndexed { cIdx, cellVal ->
                val colRef = columnLetter(cIdx) + rowNum
                val styleAttr = if (rIdx == 0) """ s="1"""" else ""
                when (cellVal) {
                    is Number -> sb.append("""<c r="$colRef"$styleAttr><v>$cellVal</v></c>""")
                    else -> {
                        val escaped = xmlEscape(cellVal.toString())
                        sb.append("""<c r="$colRef" t="inlineStr"$styleAttr><is><t>$escaped</t></is></c>""")
                    }
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun columnLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.append(('A'.code + (i % 26)).toChar())
            i = (i / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEscape(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                ch == '\'' -> sb.append("&apos;")
                // Strip illegal XML 1.0 control characters so Excel never flags workbook corruption
                ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20 -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private const val WORKBOOK_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Ringkasan" sheetId="1" r:id="rId1"/>
    <sheet name="Transaksi" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private const val WORKBOOK_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF065F46"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/>
  </cellXfs>
</styleSheet>"""
}
