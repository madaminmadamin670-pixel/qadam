import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

/** Writes settings from gradle.properties into Kotlin, as Android's BuildConfig does. */
abstract class ConfigTask : DefaultTask() {
    @get:Input
    abstract val values: MapProperty<String, String>

    @get:OutputDirectory
    abstract val out: DirectoryProperty

    @TaskAction
    fun generate() {
        val lines = values.get().toSortedMap().map { (name, value) ->
            "    const val $name = \"${value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")}\"\n"
        }
        File(out.get().asFile.apply { mkdirs() }, "Config.kt")
            .writeText("// Generated from gradle.properties. Do not edit.\npackage uz.qadam.app\n\ninternal object Config {\n${lines.joinToString("")}}\n")
    }
}
