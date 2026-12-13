package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import com.ionspin.kotlin.bignum.integer.toBigInteger
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.at
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyName
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRange
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyRecord
import xyz.malefic.parz.idl.model.ShapeErrorKind.EmptyVariant
import xyz.malefic.parz.idl.model.ShapeErrorKind.EnumPayload
import xyz.malefic.parz.idl.model.ShapeErrorKind.NegativeLength
import xyz.malefic.parz.idl.model.ShapeErrorKind.NegativeTag
import xyz.malefic.parz.idl.model.ShapeErrorKind.NonPositiveLength
import xyz.malefic.parz.idl.model.ShapeErrorKind.VariantNoPayloads

/*
 * Shape checks: the problems a declaration or type has on its own, written once for the model's constructors and the syntax's
 * lowering.
 */

/**
 * What the shape checks need of a field, so both [Decl.Record.Field] and its syntax can be checked.
 */
interface FieldLike {
    val name: String
}

/**
 * What the shape checks need of a variant member, so both [Decl.Variant.Member] and its syntax can be checked.
 */
interface MemberLike {
    val name: String
    val tag: Int
    val payload: List<FieldLike>
}

/**
 * A shape issue located within one declaration.
 */
typealias ShapeIssue = Located<DeclLocation, ShapeErrorKind>

fun nameShape(name: String): ShapeErrorKind? = if (name.isBlank()) EmptyName else null

fun tagShape(tag: Int): ShapeErrorKind? = if (tag < 0) NegativeTag(tag) else null

fun bytesShape(
    min: Long,
    max: Long,
): ShapeErrorKind? =
    when {
        min < 0 -> NegativeLength(min)
        min > max -> EmptyRange(min.toBigInteger(), max.toBigInteger())
        else -> null
    }

fun strShape(maxLen: Long): ShapeErrorKind? = if (maxLen <= 0) NonPositiveLength(maxLen) else null

fun decimalShape(
    min: BigInteger,
    max: BigInteger,
): ShapeErrorKind? = if (min > max) EmptyRange(min, max) else null

context(sink: Sink<ShapeIssue>)
fun recordShape(
    name: String,
    fields: List<FieldLike>,
) {
    val here = sink.at(DeclLocation())
    nameShape(name)?.let(here::report)
    if (fields.isEmpty()) here.report(EmptyRecord)
    fieldsShape(null, fields)
}

/**
 * Checks the fields of a record, or the payload of the variant member at index [member].
 */
context(sink: Sink<ShapeIssue>)
private fun fieldsShape(
    member: Int?,
    fields: List<FieldLike>,
) = fields.forEachIndexed { i, field ->
    nameShape(field.name)?.let(sink.at(DeclLocation(member, i))::report)
}

/**
 * Checks a variant. A plain variant whose members all lack a payload gets [VariantNoPayloads], since it could be an enum.
 */
context(sink: Sink<ShapeIssue>)
fun variantShape(
    name: String,
    members: List<MemberLike>,
    isEnum: Boolean = false,
) {
    val here = sink.at(DeclLocation())
    nameShape(name)?.let(here::report)
    if (members.isEmpty()) here.report(EmptyVariant)
    if (!isEnum && members.isNotEmpty() && members.all { it.payload.isEmpty() }) here.report(VariantNoPayloads)
    members.forEachIndexed { m, member ->
        val at = sink.at(DeclLocation(member = m))
        nameShape(member.name)?.let(at::report)
        tagShape(member.tag)?.let(sink.at(DeclLocation(member = m, tag = true))::report)
        if (isEnum && member.payload.isNotEmpty()) at.report(EnumPayload(member.name))
        fieldsShape(m, member.payload)
    }
}

context(sink: Sink<ShapeIssue>)
fun aliasShape(name: String) {
    nameShape(name)?.let(sink.at(DeclLocation())::report)
}

/**
 * Throws if [issue] is not `null`.
 */
fun requireShape(issue: ShapeErrorKind?) = require(issue == null) { "Shape validation failed: ${issue?.message}" }

/**
 * Throws if [check] reports any issue of severity error.
 */
fun requireShape(check: context(Sink<ShapeIssue>) () -> Unit) {
    val errors = collecting(check).diagnostics.filter { it.kind.severity == Severity.ERROR }
    require(errors.isEmpty()) { "Shape validation failed: ${errors.joinToString { it.kind.message }}" }
}
