import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.w3c.dom.Element

/**
 * Texts, colours and icons are kept once, in Android's resource files. The iPhone cannot read those,
 * so this turns them into Kotlin: an `R` called `Res`, with the same names, and the tables behind it.
 */
@CacheableTask
abstract class TextsTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val res: DirectoryProperty

    @get:OutputDirectory
    abstract val out: DirectoryProperty

    private class Language(val name: String, val folder: String)

    /** In the order of the enum `Lang`. */
    private val languages = listOf(
        Language("UZBEK", "-uz"), Language("UZBEK_CYRILLIC", "-b+uz+Cyrl"), Language("RUSSIAN", "-ru"), Language("ENGLISH", ""),
    )

    @TaskAction
    fun generate() {
        val from = res.get().asFile
        val to = out.get().asFile.apply { deleteRecursively(); mkdirs() }
        fun write(name: String, body: String) = File(to, name).writeText("// Generated from app/src/main/res. Do not edit.\npackage uz.qadam.app.res\n\n$body")

        val texts = languages.associateWith { elements(File(from, "values${it.folder}/strings.xml")) }
        val base = texts.getValue(languages.last())
        fun names(tag: String) = base.filter { it.tagName == tag }.map { it.getAttribute("name") }
        val strings = names("string")
        val plurals = names("plurals")
        val arrays = names("string-array")
        val raws = File(from, "raw").listFiles()!!.map { it.name }.sorted()
        val icons = File(from, "drawable").listFiles()!!.filter { it.name.startsWith("ic_") || it.name.startsWith("nav_") }.sortedBy { it.name }
        val light = colors(File(from, "values/colors.xml"))
        val dark = light + colors(File(from, "values-night/colors.xml"))

        fun ids(kind: String, all: List<String>) =
            "    object $kind {\n" + all.withIndex().joinToString("") { (i, name) -> "        const val $name = $i\n" } + "    }\n"
        write(
            "Res.kt",
            "@Suppress(\"ClassName\", \"ConstPropertyName\")\nobject Res {\n" + ids("string", strings) + ids("plurals", plurals) + ids("array", arrays) +
                ids("raw", raws.map { it.substringBefore('.') }) + ids("drawable", icons.map { it.nameWithoutExtension }) + ids("color", light.keys.toList()) + "}\n",
        )
        write(
            "Colors.kt",
            "internal val LIGHT = intArrayOf(${light.values.joinToString()})\ninternal val DARK = intArrayOf(${light.keys.joinToString { dark.getValue(it) }})\n",
        )
        for (language in languages) {
            val mine = texts.getValue(language)
            fun find(tag: String, name: String) =
                (mine.firstOrNull { it.tagName == tag && it.getAttribute("name") == name }
                    ?: base.first { it.tagName == tag && it.getAttribute("name") == name }.also {
                        require(it.getAttribute("translatable") == "false") { "$name is missing in values${language.folder}" }
                    })
            write(
                "${language.name}.kt",
                buildString {
                    append("internal val ${language.name} by lazy {\n    Table(\n        arrayOf(\n")
                    for (name in strings) append("            ${quote(text(find("string", name)))},\n")
                    append("        ),\n        arrayOf(\n")
                    for (name in plurals) {
                        val items = children(find("plurals", name)).associate { it.getAttribute("quantity") to text(it) }
                        append("            arrayOf(${listOf("one", "few", "many", "other").joinToString { q -> items[q]?.let(::quote) ?: "null" }}),\n")
                    }
                    append("        ),\n        arrayOf(\n")
                    for (name in arrays) append("            listOf(${children(find("string-array", name)).joinToString { quote(text(it)) }}),\n")
                    append("        ),\n        arrayOf(\n")
                    for (name in raws) {
                        val file = File(from, "raw${language.folder}/$name").takeIf { it.exists() } ?: File(from, "raw/$name")
                        append("            ${quote(file.readText().trim())},\n")
                    }
                    append("        ),\n    )\n}\n")
                },
            )
        }
        write(
            "Icons.kt",
            """
            |import androidx.compose.ui.graphics.Color
            |import androidx.compose.ui.graphics.PathFillType
            |import androidx.compose.ui.graphics.SolidColor
            |import androidx.compose.ui.graphics.StrokeCap
            |import androidx.compose.ui.graphics.vector.ImageVector
            |import androidx.compose.ui.graphics.vector.addPathNodes
            |import androidx.compose.ui.unit.dp
            |
            |internal const val ICONS = ${icons.size}
            |
            |/** Drawn in black; whoever shows one gives it the colour. */
            |internal fun icon(id: Int): ImageVector = when (id) {
            |
            """.trimMargin() + icons.withIndex().joinToString("") { (i, file) -> "    $i -> ${vector(file)}\n" } +
                "    else -> throw IllegalArgumentException(\"icon \$id\")\n}\n",
        )
    }

    private fun vector(file: File): String = buildString {
        val root = root(file)
        fun Element.a(name: String) = getAttribute("android:$name")
        fun Element.number(name: String, otherwise: Float) = a(name).toFloatOrNull() ?: otherwise
        append("ImageVector.Builder(\"${file.nameWithoutExtension}\", ${root.a("width").removeSuffix("dp")}.dp, ${root.a("height").removeSuffix("dp")}.dp, ")
        append("${root.a("viewportWidth").toFloat()}f, ${root.a("viewportHeight").toFloat()}f, autoMirror = ${root.a("autoMirrored") == "true"})")
        for (path in children(root)) {
            require(path.tagName == "path") { "${file.name}: ${path.tagName} is not supported" }
            append(".addPath(addPathNodes(\"${path.a("pathData").replace(Regex("\\s+"), " ")}\")")
            if (path.a("fillType") == "evenOdd") append(", pathFillType = PathFillType.EvenOdd")
            if (path.a("fillColor").isNotEmpty()) append(", fill = SolidColor(Color.Black), fillAlpha = ${path.number("fillAlpha", 1f)}f")
            if (path.a("strokeColor").isNotEmpty()) {
                append(", stroke = SolidColor(Color.Black), strokeAlpha = ${path.number("strokeAlpha", 1f)}f, strokeLineWidth = ${path.number("strokeWidth", 1f)}f")
                append(", strokeLineCap = StrokeCap.${path.a("strokeLineCap").ifEmpty { "butt" }.replaceFirstChar { it.uppercase() }}")
            }
            append(")")
        }
        append(".build()")
    }

    private fun root(file: File): Element = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    private fun children(parent: Element): List<Element> =
        (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>()

    private fun elements(file: File): List<Element> = children(root(file))

    /** Colours as the numbers Compose takes, in the order of the file. */
    private fun colors(file: File): Map<String, String> = elements(file).filter { it.tagName == "color" }.associate {
        val hex = it.textContent.trim().removePrefix("#")
        val argb = (if (hex.length == 6) "FF$hex" else hex).toLong(16).toInt()
        it.getAttribute("name") to argb.toString()
    }

    /** Undoes the escapes of Android's text files. */
    private fun text(element: Element): String {
        require(children(element).isEmpty()) { "${element.getAttribute("name")} has markup inside" }
        val source = element.textContent.trim().replace(Regex("\\s+"), " ")
        return Regex("""\\(u[0-9a-fA-F]{4}|.)""").replace(source) {
            val code = it.groupValues[1]
            when {
                code.length == 5 -> code.drop(1).toInt(16).toChar().toString()
                code == "n" -> "\n"
                else -> code
            }.let(Regex::escapeReplacement)
        }
    }

    private fun quote(text: String): String = buildString {
        append('"')
        for (char in text) {
            when (char) {
                '\\', '"', '$' -> append('\\').append(char)
                '\n' -> append("\\n")
                '\r' -> Unit
                '\u00A0', '\u202F' -> append("\\u%04X".format(char.code))
                else -> append(char)
            }
        }
        append('"')
    }
}
