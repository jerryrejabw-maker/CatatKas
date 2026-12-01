package com.example

import android.content.Context
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BillRecurrence
import com.example.data.model.BillReminder
import com.example.data.model.CategorizationMode
import com.example.data.model.CategoryBreakdown
import com.example.data.model.CategoryRule
import com.example.data.model.ExportReportData
import com.example.data.model.SavingsGoal
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionRecord
import com.example.data.model.TransactionType
import com.example.data.repository.BackupSnapshotBundle
import com.example.data.repository.UserPreferencesRepository
import com.example.service.ReportExportManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.ByteArrayInputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

@Implements(PdfDocument::class)
class TestShadowPdfDocument {
    private var pages = 0
    private var closed = false

    @Implementation
    fun __constructor__() {
        pages = 0
        closed = false
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        check(!closed) { "document is closed!" }
        pages++
        val ctor = PdfDocument.Page::class.java.getDeclaredConstructor(
            Canvas::class.java,
            PdfDocument.PageInfo::class.java
        )
        ctor.isAccessible = true
        return ctor.newInstance(Canvas(), pageInfo)
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        check(!closed) { "document is closed!" }
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        check(!closed) { "document is closed!" }
        out.write("%PDF-1.4\n%pages=$pages\n".toByteArray(StandardCharsets.US_ASCII))
    }

    @Implementation
    fun close() {
        closed = true
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestShadowPdfDocument::class])
class ReportExportRobolectricTest {

    private fun sampleReport(txCount: Int = 2): ExportReportData {
        val now = 1_760_000_000_000L
        val txs = (1..txCount).map { idx ->
            TransactionRecord(
                id = "tx_$idx",
                userId = "uid_1",
                type = if (idx % 3 == 0) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                amount = idx * 25_000L,
                category = if (idx % 3 == 0) "Gaji" else "Makan & Minum",
                note = if (idx == 1) "Kopi \"Susu\", Roti & <Tag>\u0007\u0000" else "Transaksi #$idx",
                paymentMethod = "QRIS",
                categorizationMode = CategorizationMode.AUTO.name,
                occurredAtMillis = now - idx * 86_400_000L
            )
        }
        return ExportReportData(
            periodLabel = "November 2026",
            fileSlug = "November_2026",
            totalIncome = txs.filter { it.parsedType == TransactionType.INCOME }.sumOf { it.amount },
            totalExpense = txs.filter { it.parsedType == TransactionType.EXPENSE }.sumOf { it.amount },
            netCashflow = 100_000L,
            savingsRatePercent = 25f,
            isMonthlyComparisonAvailable = true,
            prevMonthExpense = 500_000L,
            totalSavedVsPrevMonth = 120_000L,
            categoryBreakdowns = listOf(
                CategoryBreakdown("Makan & Minum", 380_000L, 100f, txCount)
            ),
            savingsStatuses = emptyList(),
            transactions = txs
        )
    }

    @Test
    fun `generateCsvBytes includes UTF-8 BOM and escapes commas and quotes per RFC 4180`() = runTest {
        val bytes = ReportExportManager.generateCsvBytes(sampleReport(2))
        val text = String(bytes, StandardCharsets.UTF_8)

        assertTrue("CSV must start with UTF-8 BOM for Excel", text.startsWith("\uFEFF"))
        assertTrue(text.contains("\"November 2026\""))
        assertTrue(text.contains("\"Kopi \"\"Susu\"\", Roti & <Tag>"))
        assertTrue(text.contains("Tanggal,Tipe,Kategori,Catatan,Metode Pembayaran,Mode Kategori,Nominal (IDR)"))
    }

    @Test
    fun `generateXlsxBytes produces valid OOXML zip archive with sanitized XML sheets`() = runTest {
        val bytes = ReportExportManager.generateXlsxBytes(sampleReport(3))
        val entries = mutableMapOf<String, String>()

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(StandardCharsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val expectedEntries = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml",
            "xl/worksheets/sheet2.xml"
        )
        expectedEntries.forEach { name ->
            assertTrue("Missing OOXML entry: $name", entries.containsKey(name))
            // Parse each XML file with strict XML parser to guarantee zero corruption
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(ByteArrayInputStream(entries.getValue(name).toByteArray(StandardCharsets.UTF_8)))
            assertTrue(doc.documentElement.tagName.isNotBlank())
        }

        val sheet2 = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(sheet2.contains("&amp;"))
        assertTrue(sheet2.contains("&lt;Tag&gt;"))
        assertFalse("Illegal XML control char NUL must be stripped", sheet2.contains('\u0000'))
        assertFalse("Illegal XML control char BEL must be stripped", sheet2.contains('\u0007'))
    }

    @Test
    fun `generatePdfBytes generates valid PDF for empty and multi-page transaction lists`() = runTest {
        val emptyReport = sampleReport(0).copy(categoryBreakdowns = emptyList(), transactions = emptyList())
        val emptyPdf = ReportExportManager.generatePdfBytes(emptyReport)
        val emptyText = String(emptyPdf, StandardCharsets.US_ASCII)
        assertTrue(emptyText.startsWith("%PDF-"))
        assertTrue(emptyText.contains("%pages=1"))

        // 80 transactions spans multiple A4 pages to exercise pagination finishPage/startPage loop
        val multiPagePdf = ReportExportManager.generatePdfBytes(sampleReport(80))
        val multiText = String(multiPagePdf, StandardCharsets.US_ASCII)
        assertTrue(multiText.startsWith("%PDF-"))
        val pageCount = multiText.substringAfter("%pages=").trim().toInt()
        assertTrue("Expected multi-page PDF (>= 2 pages), got $pageCount", pageCount >= 2)
    }

    @Test
    fun `serializeBackupJson serializes all user entities cleanly`() {
        val bundle = BackupSnapshotBundle(
            userId = "user_abc",
            transactions = sampleReport(2).transactions,
            bills = listOf(
                BillReminder(
                    id = "b1", title = "Listrik PLN", amount = 250_000L,
                    category = "Tagihan & Utilitas", nextDueMillis = 1_760_000_000_000L,
                    recurrence = BillRecurrence.MONTHLY.name, paid = false
                )
            ),
            rules = listOf(
                CategoryRule(id = "r1", keyword = "kopi", type = TransactionType.EXPENSE.name, category = "Makan & Minum")
            ),
            savingsGoals = listOf(
                SavingsGoal(id = "g1", category = "Makan & Minum", targetReductionPercent = 15L, customMonthlyCap = 900_000L)
            )
        )
        val json = JSONObject(ReportExportManager.serializeBackupJson(bundle))
        assertEquals("CatatKas", json.getString("app"))
        assertEquals("user_abc", json.getString("userId"))
        assertEquals(2, json.getJSONArray("transactions").length())
        assertEquals(1, json.getJSONArray("bills").length())
        assertEquals(1, json.getJSONArray("categoryRules").length())
        assertEquals(1, json.getJSONArray("savingsGoals").length())
    }

    @Test
    fun `UserPreferencesRepository persists and reads user settings via DataStore`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = UserPreferencesRepository(context)

        repo.setThemeMode(ThemeMode.DARK)
        repo.setBiometricEnabled(true)
        repo.setDefaultCategorizationMode(CategorizationMode.AUTO)
        repo.setDailyBackupEnabled(false)
        repo.recordBackupResult(123456789L, "/tmp/latest.json", "Berhasil")
        repo.saveMasterSpreadsheet(
            ownerUid = "uid_123",
            spreadsheetId = "sheet_abc",
            spreadsheetUrl = "https://docs.google.com/spreadsheets/d/sheet_abc",
            updatedAtMillis = 987654321L
        )

        val prefs = repo.preferencesFlow.first()
        assertEquals(ThemeMode.DARK, prefs.themeMode)
        assertTrue(prefs.biometricEnabled)
        assertEquals(CategorizationMode.AUTO, prefs.defaultCategorizationMode)
        assertFalse(prefs.dailyBackupEnabled)
        assertEquals(123456789L, prefs.lastBackupAtMillis)
        assertEquals("/tmp/latest.json", prefs.lastBackupPath)
        assertEquals("Berhasil", prefs.lastBackupStatus)
        assertEquals("uid_123", prefs.masterSheetOwnerUid)
        assertEquals("sheet_abc", prefs.masterSheetId)
        assertEquals("https://docs.google.com/spreadsheets/d/sheet_abc", prefs.masterSheetUrl)
        assertEquals(987654321L, prefs.masterSheetUpdatedAtMillis)
    }
}
