package com.kekestudio.kimchi

import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 매크로·외부 링크 없이 휴대폰에서 편집 가능한 Office 문서를 만든다. */
internal object OfficeDocument {
    private const val office = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val pack = "http://schemas.openxmlformats.org/package/2006/relationships"
    private const val types = "http://schemas.openxmlformats.org/package/2006/content-types"
    private const val word = "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"
    private const val sheet = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    private fun xml(s: String) = s.filter { it >= ' ' || it == '\t' || it == '\n' }
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    private fun ZipOutputStream.entry(name: String, content: ByteArray) {
        putNextEntry(ZipEntry(name)); write(content); closeEntry()
    }
    private fun ZipOutputStream.part(name: String, text: String) = entry(name, text.toByteArray())
    private fun relationship(id: String, kind: String, target: String) =
        """<Relationship Id="$id" Type="$office/$kind" Target="$target"/>"""
    private fun relationships(vararg entries: String) =
        """<Relationships xmlns="$pack">${entries.joinToString("")}</Relationships>"""
    private fun override(path: String, type: String) = """<Override PartName="/$path" ContentType="$type"/>"""

    fun write(file: File, format: String, title: String, body: String, slideTemplate: () -> InputStream) {
        file.parentFile?.mkdirs()
        ZipOutputStream(file.outputStream().buffered()).use { out ->
            if (format == "pptx") {
                presentation(out, title, body, slideTemplate)
                return
            }
            val isSheet = format == "xlsx"
            require(isSheet || format == "docx")
            val main = if (isSheet) "xl/workbook.xml" else "word/document.xml"
            val parts = if (isSheet) override(main, "$sheet.sheet.main+xml") + override("xl/worksheets/sheet1.xml", "$sheet.worksheet+xml") else override(main, word)
            out.part("[Content_Types].xml", """<Types xmlns="$types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$parts</Types>""")
            out.part("_rels/.rels", relationships(relationship("rId1", "officeDocument", main)))
            if (isSheet) spreadsheet(out, body) else {
                val paras = (listOf(title) + body.lines()).joinToString("") {
                    """<w:p><w:r><w:t xml:space="preserve">${xml(it)}</w:t></w:r></w:p>"""
                }
                out.part(main, """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$paras<w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr></w:body></w:document>""")
            }
        }
    }

    private fun spreadsheet(out: ZipOutputStream, body: String) {
        val ns = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        out.part("xl/workbook.xml", """<workbook xmlns="$ns" xmlns:r="$office"><sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        out.part("xl/_rels/workbook.xml.rels", relationships(relationship("rId1", "worksheet", "worksheets/sheet1.xml")))
        val rows = body.lineSequence().filterNot { it.matches(Regex("""[ |:\-]+""")) }.mapIndexed { i, line ->
            val cells = when {
                '\t' in line -> line.split('\t')
                '|' in line -> line.trim().trim('|').split('|')
                else -> listOf(line)
            }
            val data = cells.joinToString("") { raw ->
                val value = raw.trim()
                if (value.matches(Regex("""-?(0|[1-9]\d{0,13})(\.\d+)?"""))) "<c><v>$value</v></c>"
                else """<c t="inlineStr"><is><t xml:space="preserve">${xml(value)}</t></is></c>"""
            }
            """<row r="${i+1}">$data</row>"""
        }.joinToString("")
        out.part("xl/worksheets/sheet1.xml", """<worksheet xmlns="$ns"><sheetFormatPr defaultColWidth="22" defaultRowHeight="16"/><sheetData>$rows</sheetData></worksheet>""")
    }

    private fun presentation(out: ZipOutputStream, title: String, body: String, template: () -> InputStream) {
        val slides = mutableListOf<Pair<String, String>>()
        var head = title
        val lines = mutableListOf<String>()
        fun flush() {
            if (lines.isEmpty()) return
            lines.chunked(6).forEach { slides += head to it.joinToString("\n") }
            lines.clear()
        }
        for (line in body.lines().filter { it.isNotBlank() }) {
            if (line.startsWith("#")) {
                flush()
                head = line.trimStart('#', ' ')
            } else lines.addAll(line.chunked(95))
        }
        flush()
        if (slides.isEmpty()) slides += head to ""
        template().use { source -> ZipInputStream(source).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                val name = entry.name
                when (name) {
                    "ppt/slides/slide1.xml", "ppt/slides/_rels/slide1.xml.rels" -> slides.forEachIndexed { i, (heading, text) ->
                        val path = name.replace("slide1.xml", "slide${i+1}.xml")
                        if (name.endsWith(".rels")) out.entry(path, bytes)
                        else {
                            val paragraphs = text.lines().joinToString("<a:br/>") {
                                """<a:r><a:rPr lang="ko-KR" sz="2000"/><a:t>${xml(it)}</a:t></a:r>"""
                            }
                            val slide = bytes.toString(Charsets.UTF_8)
                                .replace(Regex("""<a:r>(?:(?!</a:r>).)*?<a:t>BODY_TOKEN</a:t></a:r>""")) { paragraphs }
                                .replace("<a:t>TITLE_TOKEN</a:t>", "<a:t>${xml(heading)}</a:t>")
                            out.part(path, slide)
                        }
                    }
                    "ppt/presentation.xml", "ppt/_rels/presentation.xml.rels", "[Content_Types].xml" -> {
                        val (close, extra) = when (name) {
                            "ppt/presentation.xml" -> "</p:sldIdLst>" to (2..slides.size).joinToString("") { """<p:sldId id="${256+it}" r:id="slide$it"/>""" }
                            "[Content_Types].xml" -> "</Types>" to (2..slides.size).joinToString("") { override("ppt/slides/slide$it.xml", "application/vnd.openxmlformats-officedocument.presentationml.slide+xml") }
                            else -> "</Relationships>" to (2..slides.size).joinToString("") { relationship("slide$it", "slide", "slides/slide$it.xml") }
                        }
                        out.part(name, bytes.toString(Charsets.UTF_8).replace(close, extra + close))
                    }
                    else -> out.entry(name, bytes)
                }
            }
        } }
    }
}
