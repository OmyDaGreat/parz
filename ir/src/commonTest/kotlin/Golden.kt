import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.idl.encoding.GralFile
import xyz.malefic.parz.idl.encoding.SchemaId
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.ir.goldenFiles
import xyz.malefic.parz.ir.irSchema
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Golden {
    private val id = SchemaId("ir", 0)
    private val root = Type.Ref("Module")

    @Test
    fun thereAreGoldenFiles() = assertTrue(goldenFiles.isNotEmpty())

    @Test
    fun goldenFilesDecodeCleanly() {
        val problems =
            goldenFiles.flatMap { [path, text] ->
                GralFile
                    .decode(text, irSchema, id, root)
                    .diagnostics
                    .renderAll(text)
                    .map { "$path: $it" }
            }
        assertEquals(emptyList(), problems)
    }

    @Test
    fun goldenFilesAreCanonicalUpToLayout() {
        val notCanonical =
            goldenFiles.filter { [_, text] ->
                val value = GralFile.decode(text, irSchema, id, root).value?.value ?: return@filter true
                !GralFile.sameUpToLayout(text, GralFile.encode(value, root, irSchema, id))
            }
        assertEquals(emptyList(), notCanonical.keys.toList())
    }
}
