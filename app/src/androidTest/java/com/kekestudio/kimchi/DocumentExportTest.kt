package com.kekestudio.kimchi

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kekestudio.kimchi.tools.ToolEnv
import com.kekestudio.kimchi.tools.report.MakeReportTool
import java.util.zip.ZipFile
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentExportTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun attachmentsAreReadableAndReopenFromTheArchive() {
        val env = ToolEnv(ctx, Store(ctx))
        for (format in ReportFiles.mime.keys) {
            val content = when (format) {
                "pptx" -> "## 첫 장\n비 오는 날 준비\n## 둘째 장\n우산 & 양말"
                "xlsx" -> "품목\t수량\n우산\t2\n=not_a_formula\t0012"
                else -> "한글 문서 시험\n우산 & 양말\n이동 시간 확인"
            }
            val args = JSONObject().put("title", "외출 준비").put("markdown", content).put("format", format)
            MakeReportTool().run(env, args)
            val card = env.cards.getJSONObject(env.cards.length() - 1)
            val id = card.getString("id")
            val file = ReportFiles.file(ctx, id, format)
            try {
                assertEquals(format, card.getString("format"))
                assertEquals(id, ReportStore.last(ctx)?.getString("id"))
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file, "외출 준비.$format")
                ctx.contentResolver.openFileDescriptor(uri, "r")!!.use { assertEquals(file.length(), it.statSize) }
                if (format == "pdf") {
                    PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertEquals(1, it.pageCount) }
                } else ZipFile(file).use { zip ->
                    assertNotNull(zip.getEntry("[Content_Types].xml"))
                    if (format == "pptx") assertNotNull(zip.getEntry("ppt/slides/slide2.xml"))
                }
            } finally {
                ReportStore.remove(ctx, id)
            }
            assertFalse(file.exists())
        }
    }

    @Test fun longPdfIncludesMoreThanOnePage() {
        val file = java.io.File.createTempFile("pages-", ".pdf", ctx.cacheDir)
        try {
            ReportFiles.writePdf(file, "한국어", (1..160).joinToString("\n") { "$it. 한글 내용이 여러 쪽에 이어집니다." })
            PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { assertTrue(it.pageCount >= 3) }
        } finally { file.delete() }
    }
}
