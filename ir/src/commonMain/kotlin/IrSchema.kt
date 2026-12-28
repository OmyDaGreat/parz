package xyz.malefic.parz.ir

import xyz.malefic.parz.core.AnyDiagnostic
import xyz.malefic.parz.core.Checked
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.idl.encoding.SchemaId
import xyz.malefic.parz.idl.model.Annotation
import xyz.malefic.parz.idl.model.AnnotationSpec
import xyz.malefic.parz.idl.model.ArgSpec
import xyz.malefic.parz.idl.model.Schema
import xyz.malefic.parz.idl.model.Target
import xyz.malefic.parz.idl.model.Type
import xyz.malefic.parz.idl.model.coreAnnotations
import xyz.malefic.parz.idl.syntax.Accepted
import xyz.malefic.parz.idl.syntax.accept
import xyz.malefic.parz.idl.syntax.lex
import xyz.malefic.parz.idl.syntax.parse

companion val Annotation.LEVEL = "level"

val levelArg = listOf(ArgSpec.Word(setOf("high", "low")))

val irAnnotations = coreAnnotations + (Annotation.LEVEL to AnnotationSpec(setOf(Target.DECL, Target.MEMBER), levelArg))

val irSchemaId = SchemaId("ir", 0)
val irSchemaRoot = Type.Ref("Module")

/**
 * Lexes, parses and accepts [irSchemaText] against [irAnnotations], collecting every diagnostic (warnings included).
 */
fun checkIrSchema(): Checked<List<Accepted>, AnyDiagnostic> = collecting { parse(lex(irSchemaText)).accept(emptyList(), irAnnotations) }

/**
 * The IR schema, built from [irSchemaText].
 *
 * The IR's own schema must be clean: any diagnostic, even a warning, is a bug in `ir.parz`, so this throws with every diagnostic rendered.
 */
val irSchema: Schema by lazy {
    val (value, diagnostics) = checkIrSchema()
    check(diagnostics.isEmpty()) { "ir.parz is not clean:\n" + diagnostics.renderAll(irSchemaText).joinToString("\n") }
    Schema(value.map { it.decl })
}
