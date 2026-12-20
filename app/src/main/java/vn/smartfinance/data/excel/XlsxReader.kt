package vn.smartfinance.data.excel

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Một dòng của sheet: số dòng Excel (1-based) và giá trị ô theo chỉ số cột (A = 0); ô trống = null. */
data class SheetRow(val number: Int, val cells: List<String?>)

/**
 * Bộ đọc `.xlsx` tối giản, không phụ thuộc thư viện ngoài (ZipInputStream + SAX có sẵn trên Android/JVM).
 * Hỗ trợ ô inline string, shared string, số, boolean, công thức đã tính (`str`).
 * Ném [IOException] khi tệp hỏng — tầng gọi bọc thành AppResult.
 */
object XlsxReader {
    private const val MAX_PART_BYTES = 64L * 1024 * 1024 // chặn "zip bomb"
    private const val DEFAULT_SHEET = "xl/worksheets/sheet1.xml"

    fun readFirstSheet(input: InputStream): List<SheetRow> = readSheets(input).values.first()

    /** Mọi sheet theo thứ tự trong workbook (tên → dòng); sheet đầu tiên luôn có, thiếu thì ném [IOException]. */
    fun readSheets(input: InputStream): Map<String, List<SheetRow>> {
        val parts = readParts(input)
        val shared = parts["xl/sharedStrings.xml"]?.let(::parseSharedStrings).orEmpty()
        val result = LinkedHashMap<String, List<SheetRow>>()
        resolveSheets(parts).forEach { (name, path) ->
            parts[path]?.let { bytes -> result[name] = SheetHandler(shared).also { parse(bytes, it) }.rows }
        }
        if (result.isEmpty()) throw IOException("Không tìm thấy sheet trong tệp")
        return result
    }

    private fun readParts(input: InputStream): Map<String, ByteArray> {
        val parts = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                val name = entry.name.trimStart('/')
                val wanted = name.startsWith("xl/") && (name.endsWith(".xml") || name.endsWith(".rels"))
                if (!entry.isDirectory && wanted) {
                    parts[name] = readLimited(zip)
                }
            }
        }
        if (parts.isEmpty()) throw IOException("Tệp không phải định dạng .xlsx")
        return parts
    }

    private fun readLimited(input: InputStream): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_PART_BYTES) throw IOException("Tệp quá lớn")
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    /** workbook.xml → (tên, r:id) từng sheet → workbook.xml.rels → đường dẫn; thiếu workbook thì dùng sheet1. */
    private fun resolveSheets(parts: Map<String, ByteArray>): List<Pair<String, String>> {
        val workbook = parts["xl/workbook.xml"] ?: return listOf("" to DEFAULT_SHEET)
        val sheets = ArrayList<Pair<String, String?>>()
        parse(workbook, elementHandler { name, attrs ->
            if (name == "sheet") sheets.add(attrs.valueOf("name").orEmpty() to attrs.valueOf("id"))
        })
        val targets = HashMap<String, String>()
        parts["xl/_rels/workbook.xml.rels"]?.let { rels ->
            parse(rels, elementHandler { name, attrs ->
                if (name == "Relationship") attrs.valueOf("Target")?.let { target -> targets[attrs.valueOf("Id").orEmpty()] = target }
            })
        }
        if (sheets.isEmpty()) return listOf("" to DEFAULT_SHEET)
        return sheets.mapIndexed { index, (name, relId) ->
            val path = targets[relId] ?: if (index == 0) DEFAULT_SHEET else "worksheets/sheet${index + 1}.xml"
            name to if (path.startsWith("/")) path.trimStart('/') else if (path.startsWith("xl/")) path else "xl/$path"
        }
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val strings = ArrayList<String>()
        val handler = object : DefaultHandler() {
            private val text = StringBuilder()
            private var inText = false
            private var phoneticDepth = 0

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                when (name(localName, qName)) {
                    "si" -> text.setLength(0)
                    "rPh" -> phoneticDepth++
                    "t" -> inText = phoneticDepth == 0
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                when (name(localName, qName)) {
                    "si" -> strings.add(text.toString())
                    "rPh" -> phoneticDepth--
                    "t" -> inText = false
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText) text.appendRange(ch, start, start + length)
            }
        }
        parse(bytes, handler)
        return strings
    }

    internal fun parse(bytes: ByteArray, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        // Chặn XXE; một số bản Android không hỗ trợ feature nào đó → bỏ qua an toàn.
        listOf(
            "http://xml.org/sax/features/external-general-entities",
            "http://xml.org/sax/features/external-parameter-entities",
        ).forEach { feature -> runCatching { factory.setFeature(feature, false) } }
        factory.newSAXParser().parse(ByteArrayInputStream(bytes), handler)
    }

    private fun elementHandler(onStart: (String, Attributes) -> Unit) = object : DefaultHandler() {
        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) =
            onStart(name(localName, qName), attributes)
    }

    internal fun name(localName: String?, qName: String?): String =
        localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')

    /** Lấy thuộc tính theo tên cục bộ, bỏ qua tiền tố namespace (vd `r:id`). */
    internal fun Attributes.valueOf(localName: String): String? = (0 until length)
        .firstOrNull { name(getLocalName(it), getQName(it)) == localName }
        ?.let { getValue(it) }
}
