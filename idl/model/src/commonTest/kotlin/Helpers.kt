package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

fun dec(
    unscaled: Int,
    scale: Int = 0,
) = Value.Decimal(BigInteger(unscaled), scale)

fun dec(
    unscaled: BigInteger,
    scale: Int = 0,
) = Value.Decimal(unscaled, scale)

fun mismatch(kind: ConformanceKind) = ConformanceIssue(listOf(), kind)

/**
 * Validates [decls] and returns every issue with its location.
 */
fun issues(vararg decls: Decl) = validate(decls.toList()).diagnostics

/**
 * Validates [decls] and returns only the kind of every issue.
 */
fun kinds(vararg decls: Decl) = issues(*decls).map { it.kind }

/**
 * An issue in the declaration at index [decl] of the validated list, at [part] of it.
 */
fun issue(
    decl: Int,
    kind: SchemaKind,
    part: DeclLocation = DeclLocation(),
) = SchemaIssue(SchemaLocation(decl, part), kind)

/**
 * A type path, written as its steps.
 */
fun path(vararg steps: Step): TypePath = steps.toList()

/**
 * One value of every kind, used to check that a type rejects kinds it does not model.
 */
private val samples =
    listOf(
        Value.Void,
        Value.Bool(true),
        dec(0),
        Value.Str(""),
        Value.Bytes(ByteArray(0)),
        Value.Seq(emptyList()),
        Value.Map(emptyMap()),
        Value.Record(emptyMap()),
        Value.Variant(""),
        Value.Some(Value.Void),
        Value.None,
    )

/**
 * A schema holding a single declaration, with a reference to it.
 */
data class Declared(
    val schema: Schema,
    val ref: Type.Ref,
)

fun record(vararg fields: Decl.Record.Field) = Declared(Schema(listOf(Decl.Record("Test", fields.toList()))), Type.Ref("Test"))

fun variant(vararg members: Decl.Variant.Member) = Declared(Schema(listOf(Decl.Variant("Test", members.toList()))), Type.Ref("Test"))

fun Type.assertAccepts(
    vararg values: Value,
    schema: Schema = Schema.EMPTY,
) = values.forEach { assertTrue(accepts(it, schema), "$this should accept $it") }

fun Type.assertRejects(
    vararg values: Value,
    schema: Schema = Schema.EMPTY,
) = values.forEach { assertFalse(accepts(it, schema), "$this should reject $it") }

fun Declared.assertAccepts(vararg values: Value) = ref.assertAccepts(*values, schema = schema)

fun Declared.assertRejects(vararg values: Value) = ref.assertRejects(*values, schema = schema)

/**
 * Assert that this type rejects a sample of every value kind not in [kinds].
 */
fun Type.assertRejectsOtherKinds(
    kinds: Set<String> = setOf(kind),
    schema: Schema = Schema.EMPTY,
) = assertRejects(*samples.filter { it.kind !in kinds }.toTypedArray(), schema = schema)

fun Declared.assertRejectsOtherKinds(kind: String) = ref.assertRejectsOtherKinds(setOf(kind), schema)

/**
 * Asserts that [actual] is [expected] written the same way: the same number at the same scale. `==` only compares numbers.
 */
fun assertExact(
    expected: Value.Decimal,
    actual: Value?,
    message: String? = null,
) {
    assertEquals(expected, actual, message)
    assertEquals(expected.scale, (actual as Value.Decimal).scale, message)
}
