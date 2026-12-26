package io.github.bellsync.app.data.backup

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.floor
import kotlin.math.roundToInt

data class XlsxSheet(
    val name: String,
    val rows: List<List<String>>
)

data class XlsxWorkbook(
    val sheets: List<XlsxSheet>
)

/**
 * Lightweight, zero-dependency, security-hardened offline reader/writer for Excel `.xlsx` files.
 *
 * Security protections:
 * - Bounded raw input size, entry count, per-entry uncompressed size, and total uncompressed size (zip bomb defense).
 * - XXE-disabled XML parsing (DTDs, external entities, and external schema loading disabled).
 * - Row/column count limits.
 * - Neutralizes Excel formula injection on export by writing all cells as `inlineStr` with leading-character escaping.
 */
object XlsxWorkbookReader {

    const val MAX_RAW_BYTES = 2 * 1024 * 1024 // 2 MB
    private const val MAX_ENTRIES = 64
    private const val MAX_ENTRY_BYTES = 4 * 1024 * 1024 // 4 MB
    private const val MAX_TOTAL_BYTES = 10 * 1024 * 1024 // 10 MB
    private const val MAX_ROWS = 505
    private const val MAX_COLS = 32

    fun isXlsxHeader(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())

    fun readBoundedBytes(stream: InputStream, maxBytes: Int = MAX_RAW_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                error("File exceeds maximum allowed size (${maxBytes / (1024 * 1024)} MB)")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    fun read(bytes: ByteArray): XlsxWorkbook {
        if (bytes.size > MAX_RAW_BYTES) {
            error("Excel file exceeds maximum allowed size (${MAX_RAW_BYTES / (1024 * 1024)} MB)")
        }
        if (!isXlsxHeader(bytes)) {
            error("Not a valid .xlsx Excel workbook")
        }

        val entries = LinkedHashMap<String, ByteArray>()
        var entryCount = 0
        var totalUncompressed = 0L

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) {
                    error("Excel file contains too many internal entries")
                }
                val normalized = entry.name.trimStart('/').replace('\\', '/')
                if (!entry.isDirectory && !normalized.contains("..") && isRelevantPart(normalized)) {
                    val data = readZipEntryBounded(zis, MAX_ENTRY_BYTES)
                    totalUncompressed += data.size
                    if (totalUncompressed > MAX_TOTAL_BYTES) {
                        error("Excel file expands beyond safe memory limits")
                    }
                    entries[normalized] = data
                }
                zis.closeEntry()
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val relsMap = entries["xl/_rels/workbook.xml.rels"]?.let(::parseRelationships).orEmpty()
        val sheetSpecs = entries["xl/workbook.xml"]?.let { parseWorkbookSheets(it, relsMap) }.orEmpty()

        val sheets = mutableListOf<XlsxSheet>()
        if (sheetSpecs.isNotEmpty()) {
            for ((name, targetPath) in sheetSpecs) {
                val xmlBytes = entries[targetPath] ?: continue
                sheets += XlsxSheet(name = name, rows = parseSheetRows(xmlBytes, sharedStrings))
            }
        } else {
            // Fallback: read worksheets sorted by filename if workbook.xml is absent/minimal
            entries.keys
                .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path ->
                    val xmlBytes = entries[path] ?: return@forEachIndexed
                    sheets += XlsxSheet(name = "Sheet${idx + 1}", rows = parseSheetRows(xmlBytes, sharedStrings))
                }
        }

        if (sheets.isEmpty()) {
            error("Excel workbook contains no readable worksheets")
        }
        return XlsxWorkbook(sheets = sheets)
    }

    /**
     * Converts Excel numeric fractional day time (e.g., `0.375` -> `"09:00"`) if applicable.
     * Leaves human-readable strings (like `"9:00 AM"` or `"14:30"`) untouched.
     */
    fun excelSerialToTime(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.contains(':')) return trimmed
        val value = trimmed.toDoubleOrNull() ?: return null
        if (value < 0.0) return null
        val fraction = value - floor(value)
        val totalMinutes = (fraction * 24.0 * 60.0).roundToInt()
        if (totalMinutes !in 0..(24 * 60)) return null
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        return "%02d:%02d".format(clamped / 60, clamped % 60)
    }

    /**
     * Converts Excel 1900-system serial date (e.g., `45658` -> `"2025-01-01"`) if applicable.
     * Leaves ISO or text dates untouched.
     */
    fun excelSerialToDate(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.contains('-') || trimmed.contains('/')) return trimmed
        val serial = trimmed.toDoubleOrNull()?.toLong() ?: return null
        if (serial !in 20000L..80000L) return null // ~1954 to ~2119
        return runCatching {
            LocalDate.of(1899, 12, 30).plusDays(serial).toString()
        }.getOrNull()
    }

    private fun isRelevantPart(path: String): Boolean =
        path == "xl/sharedStrings.xml" ||
            path == "xl/workbook.xml" ||
            path == "xl/_rels/workbook.xml.rels" ||
            (path.startsWith("xl/worksheets/") && path.endsWith(".xml"))

    private fun readZipEntryBounded(zis: ZipInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zis.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                error("Excel worksheet exceeds safe size limits")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseXmlSecurely(bytes: ByteArray): Document {
        // Explicit DTD/entity guard works consistently across both JVM Xerces and Android Harmony DOM.
        val raw = bytes.toString(Charsets.UTF_8)
        if (raw.contains("<!DOCTYPE", ignoreCase = true) || raw.contains("<!ENTITY", ignoreCase = true)) {
            error("Unsafe XML DTD/entity declaration blocked in Excel file")
        }
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            // Android's Harmony DOM throws UnsupportedOperationException on some setter calls; wrap safely.
            runCatching { isExpandEntityReferences = false }
            runCatching { isXIncludeAware = false }
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = parseXmlSecurely(bytes)
        val siNodes = doc.getElementsByTagName("si")
        val result = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val tNodes = si.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            result += sb.toString()
        }
        return result
    }

    private fun parseRelationships(bytes: ByteArray): Map<String, String> {
        val doc = parseXmlSecurely(bytes)
        val relNodes = doc.getElementsByTagName("Relationship")
        val map = mutableMapOf<String, String>()
        for (i in 0 until relNodes.length) {
            val el = relNodes.item(i) as? Element ?: continue
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target").trimStart('/').replace('\\', '/')
            if (id.isNotBlank() && target.isNotBlank() && !target.contains("..")) {
                val normalized = if (target.startsWith("xl/")) target else "xl/$target"
                map[id] = normalized
            }
        }
        return map
    }

    private fun parseWorkbookSheets(bytes: ByteArray, rels: Map<String, String>): List<Pair<String, String>> {
        val doc = parseXmlSecurely(bytes)
        val sheetNodes = doc.getElementsByTagName("sheet")
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until sheetNodes.length) {
            val el = sheetNodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name").ifBlank { "Sheet${i + 1}" }
            val rId = el.getAttribute("r:id").ifBlank {
                el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
            }
            val target = rels[rId] ?: "xl/worksheets/sheet${i + 1}.xml"
            out += name to target
        }
        return out
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = parseXmlSecurely(bytes)
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()
        val limit = minOf(rowNodes.length, MAX_ROWS)

        for (i in 0 until limit) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cells = mutableMapOf<Int, String>()
            var maxColIdx = -1
            var fallbackColIdx = 0

            val children = rowEl.childNodes
            for (j in 0 until children.length) {
                val node = children.item(j)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val cellEl = node as Element
                if (localName(cellEl.tagName) != "c") continue

                val ref = cellEl.getAttribute("r")
                val colIdx = if (ref.isNotBlank()) columnIndexFromRef(ref) else fallbackColIdx
                fallbackColIdx = colIdx + 1
                if (colIdx !in 0 until MAX_COLS) continue

                val cellType = cellEl.getAttribute("t")
                val text = extractCellValue(cellEl, cellType, sharedStrings)
                if (text.isNotEmpty()) {
                    cells[colIdx] = text
                    if (colIdx > maxColIdx) maxColIdx = colIdx
                }
            }

            if (maxColIdx >= 0) {
                rows += List(maxColIdx + 1) { col -> cells[col].orEmpty() }
            }
        }
        return rows
    }

    private fun extractCellValue(cellEl: Element, cellType: String, sharedStrings: List<String>): String {
        return when (cellType) {
            "s" -> {
                val idx = firstChildText(cellEl, "v")?.trim()?.toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }
            "inlineStr" -> {
                val isEl = firstChildElement(cellEl, "is") ?: return ""
                val tNodes = isEl.getElementsByTagName("t")
                buildString {
                    for (k in 0 until tNodes.length) {
                        append(tNodes.item(k).textContent.orEmpty())
                    }
                }
            }
            "b" -> if (firstChildText(cellEl, "v")?.trim() == "1") "TRUE" else "FALSE"
            else -> firstChildText(cellEl, "v").orEmpty()
        }
    }

    private fun firstChildElement(parent: Element, name: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localName((n as Element).tagName) == name) {
                return n
            }
        }
        return null
    }

    private fun firstChildText(parent: Element, name: String): String? =
        firstChildElement(parent, name)?.textContent

    private fun localName(tag: String): String {
        val idx = tag.indexOf(':')
        return if (idx >= 0) tag.substring(idx + 1) else tag
    }

    internal fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return col - 1
    }
}

object XlsxWorkbookWriter {

    fun write(sheets: List<XlsxSheet>): ByteArray {
        require(sheets.isNotEmpty()) { "At least one sheet is required" }
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            putEntry(zos, "[Content_Types].xml", buildContentTypes(sheets.size))
            putEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            putEntry(zos, "xl/workbook.xml", buildWorkbookXml(sheets))
            putEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            sheets.forEachIndexed { idx, sheet ->
                putEntry(zos, "xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(sheet))
            }
        }
        return baos.toByteArray()
    }

    private fun putEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildContentTypes(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("""</Types>""")
    }

    private fun buildWorkbookXml(sheets: List<XlsxSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("""<sheets>""")
        sheets.forEachIndexed { idx, sheet ->
            val safeName = sanitizeSheetName(sheet.name, idx + 1)
            append("""<sheet name="${escapeXml(safeName)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("""</sheets></workbook>""")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""</Relationships>""")
    }

    private fun buildSheetXml(sheet: XlsxSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        sheet.rows.forEachIndexed { rowIdx, row ->
            val excelRow = rowIdx + 1
            append("""<row r="$excelRow">""")
            row.forEachIndexed { colIdx, rawVal ->
                val ref = "${columnLetter(colIdx)}$excelRow"
                val safeVal = neutralizeFormula(rawVal)
                append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">${escapeXml(safeVal)}</t></is></c>""")
            }
            append("""</row>""")
        }
        append("""</sheetData></worksheet>""")
    }

    private fun sanitizeSheetName(raw: String, index: Int): String {
        val cleaned = raw.replace(Regex("[\\\\/?*\\[\\]:]"), " ").trim().take(31)
        return cleaned.ifBlank { "Sheet$index" }
    }

    private fun neutralizeFormula(value: String): String =
        if (value.isNotEmpty() &&
            (value[0] == '=' || value[0] == '+' || value[0] == '-' || value[0] == '@' || value[0] == '\t' || value[0] == '\r')
        ) {
            "'$value"
        } else {
            value
        }

    private fun columnLetter(colIdx: Int): String {
        var n = colIdx
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\t', '\n', '\r' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private const val ROOT_RELS_XML =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""
}
