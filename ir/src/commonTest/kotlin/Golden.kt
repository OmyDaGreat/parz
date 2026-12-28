import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.idl.encoding.GralFile
import xyz.malefic.parz.ir.goldenFiles
import xyz.malefic.parz.ir.irSchema
import xyz.malefic.parz.ir.irSchemaId
import xyz.malefic.parz.ir.irSchemaRoot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class Golden {
    @Test
    fun thereAreGoldenFiles() = assertTrue(goldenFiles.isNotEmpty())

    @Test
    fun goldenFilesDecodeCleanly() {
        val problems =
            goldenFiles.flatMap { [path, text] ->
                GralFile
                    .decode(text, irSchema, irSchemaId, irSchemaRoot)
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
                val value = GralFile.decode(text, irSchema, irSchemaId, irSchemaRoot).value?.value ?: return@filter true
                !GralFile.sameUpToLayout(text, GralFile.encode(value, irSchemaRoot, irSchema, irSchemaId))
            }
        assertEquals(emptyList(), notCanonical.keys.toList())
    }
}
