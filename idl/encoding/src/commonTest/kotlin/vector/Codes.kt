package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Code
import xyz.malefic.parz.idl.encoding.DecodeCode
import xyz.malefic.parz.idl.encoding.ReadCode
import xyz.malefic.parz.idl.model.ConformanceCode
import xyz.malefic.parz.idl.model.SchemaCode
import xyz.malefic.parz.idl.model.ShapeCode
import xyz.malefic.parz.idl.syntax.SyntaxCode

val schemaCodes: List<Code> =
    buildList {
        addAll(SyntaxCode.entries)
        addAll(SchemaCode.entries)
        addAll(ShapeCode.entries)
    }
val inputCodes: List<Code> =
    buildList {
        addAll(ReadCode.entries)
        addAll(DecodeCode.entries)
        addAll(ConformanceCode.entries)
    }

/**
 * The map of all errors throughout the project, keyed by their IDs.
 */
val codes: Map<String, Code> =
    buildList {
        addAll(schemaCodes)
        addAll(inputCodes)
    }.associateBy { it.id }
