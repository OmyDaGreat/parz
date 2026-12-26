import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.ir.checkIrSchema
import xyz.malefic.parz.ir.irSchemaText
import kotlin.test.Test
import kotlin.test.assertEquals

class IrSchema {
    @Test
    fun irSchemaNoDiagnostics() = assertEquals(emptyList(), checkIrSchema().diagnostics.renderAll(irSchemaText))
}
