package xyz.malefic.parz.idl.syntax

import com.ionspin.kotlin.bignum.integer.BigInteger
import xyz.malefic.parz.core.SourceSpan
import xyz.malefic.parz.idl.model.Type.Primitive.Decimal
import xyz.malefic.parz.idl.syntax.TypeSyntax.Named
import xyz.malefic.parz.idl.syntax.TypeSyntax.Primitive
import xyz.malefic.parz.idl.syntax.TypeSyntax.Seq
import kotlin.test.Test
import kotlin.test.assertEquals

class Examples {
    @Test
    fun paymentSchema() {
        assertEquals(
            SchemaSyntax(
                listOf(
                    DeclSyntax.Record(
                        "Payment",
                        SourceSpan(0, 14),
                        listOf(
                            FieldSyntax(
                                "amount",
                                SourceSpan(17, 23),
                                Primitive(Decimal(BigInteger(-999999999), BigInteger(999999999), 2), SourceSpan(25, 38)),
                            ),
                            FieldSyntax("status", SourceSpan(40, 46), Named("Status", SourceSpan(48, 54))),
                        ),
                    ),
                    DeclSyntax.Variant(
                        "Status",
                        SourceSpan(57, 68),
                        listOf(
                            MemberSyntax("pending", SourceSpan(71, 78), 0, null),
                            MemberSyntax("settled", SourceSpan(80, 87), 5, SourceSpan(90, 91)),
                        ),
                        isEnum = true,
                    ),
                    DeclSyntax.Alias(
                        "Payments",
                        SourceSpan(94, 107),
                        Seq(Named("Payment", SourceSpan(114, 121)), SourceSpan(110, 122)),
                    ),
                ),
            ),
            SchemaSyntax
                .parse(
                    """
                    record Payment { amount: decimal(9, 2), status: Status }
                    enum Status { pending, settled = 5 }
                    type Payments = seq<Payment>
                    """.trimIndent(),
                ).value,
        )
    }
}
