package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.id
import xyz.malefic.parz.core.severity
import xyz.malefic.parz.idl.model.Annotation.Arg
import xyz.malefic.parz.idl.model.Decl.Alias
import xyz.malefic.parz.idl.model.Decl.Record
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant
import xyz.malefic.parz.idl.model.Decl.Variant.Member
import xyz.malefic.parz.idl.model.SchemaKind.BadAnnotationArguments
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateAnnotation
import xyz.malefic.parz.idl.model.SchemaKind.InternalReference
import xyz.malefic.parz.idl.model.SchemaKind.MisplacedAnnotation
import xyz.malefic.parz.idl.model.SchemaKind.UnknownAnnotation
import xyz.malefic.parz.idl.model.Step.Inner
import xyz.malefic.parz.idl.model.Type.Collection.Single.Seq
import xyz.malefic.parz.idl.model.Type.Collection.Single.Table
import xyz.malefic.parz.idl.model.Type.Primitive.Bool
import xyz.malefic.parz.idl.model.Type.Primitive.Id
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Annotations in [validate]: known and unknown ones (IDL112 to IDL115) and `@internal` references (IDL116).
 */
class Annotations {
    private val internal = Annotation(Annotation.INTERNAL)

    private val x = Field("x", Bool)

    private val ref = Type.Ref("H")

    /** A known `@level(1..49)` for members and a known `@rounding(half_even | down)` for declarations and fields. */
    private val known =
        coreAnnotations +
            mapOf(
                "level" to AnnotationSpec(setOf(Target.MEMBER), listOf(ArgSpec.Number(1..49))),
                "rounding" to AnnotationSpec(setOf(Target.DECL, Target.FIELD), listOf(ArgSpec.Word(setOf("half_even", "down")))),
            )

    private fun checked(vararg decls: Decl) = validate(decls.toList(), known).diagnostics

    private fun on(vararg annotations: Annotation) = Record("A", listOf(x), annotations.toList())

    private fun level(vararg args: Arg) = Annotation("level", args.toList())

    private fun rounding(vararg args: Arg) = Annotation("rounding", args.toList())

    private fun number(value: Int) =
        Arg.Number(
            com.ionspin.kotlin.bignum.integer
                .BigInteger(value),
        )

    /** `@internal record H { x: bool }`, for references to an internal declaration. */
    private val hidden = Record("H", listOf(x), listOf(internal))

    @Test
    fun internalIsAllowedEverywhere() {
        val decls =
            listOf(
                Record("A", listOf(Field("x", Bool, listOf(internal))), listOf(internal)),
                Variant(
                    "V",
                    listOf(Member("a", 0, listOf(x)), Member("b", 1, annotations = listOf(internal))),
                    annotations = listOf(internal),
                ),
                Alias("T", Bool, listOf(internal)),
            )
        assertEquals(emptyList(), validate(decls).diagnostics)
    }

    @Test
    fun unknownOnADeclarationIsAWarningAtTheAnnotation() {
        val issues = issues(on(Annotation("nope")))
        assertEquals(listOf(issue(0, UnknownAnnotation("nope"), DeclLocation(annotation = 0))), issues)
        assertEquals(Severity.WARNING, issues.single().kind.severity)
    }

    @Test
    fun unknownOnAField() =
        assertEquals(
            listOf(issue(0, UnknownAnnotation("nope"), DeclLocation(field = 1, annotation = 0))),
            issues(Record("A", listOf(x, Field("y", Bool, listOf(Annotation("nope")))))),
        )

    @Test
    fun unknownOnAMember() =
        assertEquals(
            listOf(issue(0, UnknownAnnotation("nope"), DeclLocation(member = 1, annotation = 0))),
            issues(Variant("V", listOf(Member("a", 0, listOf(x)), Member("b", 1, annotations = listOf(Annotation("nope")))))),
        )

    @Test
    fun unknownOnAPayloadField() =
        assertEquals(
            listOf(issue(0, UnknownAnnotation("nope"), DeclLocation(member = 0, field = 0, annotation = 1))),
            issues(Variant("V", listOf(Member("a", 0, listOf(Field("x", Bool, listOf(internal, Annotation("nope")))))))),
        )

    @Test
    fun unknownOnAnAlias() =
        assertEquals(
            listOf(issue(0, UnknownAnnotation("nope"), DeclLocation(annotation = 0))),
            issues(Alias("T", Bool, listOf(Annotation("nope")))),
        )

    @Test
    fun unknownMayRepeatAndTakeAnyArguments() =
        assertEquals(
            listOf(UnknownAnnotation("nope"), UnknownAnnotation("nope")),
            kinds(on(Annotation("nope", listOf(Arg.Word("a"))), Annotation("nope"))),
        )

    @Test
    fun unknownDoesNotStopASchema() {
        val schema = Schema(listOf(on(Annotation("nope"))))
        assertEquals(listOf(Annotation("nope")), schema["A"]?.annotations)
    }

    @Test
    fun duplicateIsReportedAtTheRepeat() =
        assertEquals(listOf(issue(0, DuplicateAnnotation("internal"), DeclLocation(annotation = 1))), issues(on(internal, internal)))

    @Test
    fun duplicateIsAnError() {
        assertFailsWith<IllegalArgumentException> { Schema(listOf(on(internal, internal))) }
    }

    @Test
    fun misplaced() {
        val issues = checked(on(level(number(5))))
        assertEquals(
            listOf(issue(0, MisplacedAnnotation("level", Target.DECL, setOf(Target.MEMBER)), DeclLocation(annotation = 0))),
            issues,
        )
        assertEquals("`@level` can't be on a declaration, only on a member", issues.single().kind.message)
    }

    @Test
    fun misplacedListsEveryAllowedTarget() =
        assertEquals(
            "`@rounding` can't be on a member, only on a declaration or field",
            MisplacedAnnotation("rounding", Target.MEMBER, setOf(Target.FIELD, Target.DECL)).message,
        )

    @Test
    fun internalTakesNoArguments() {
        val issues = issues(on(Annotation("internal", listOf(Arg.Word("x")))))
        assertEquals(listOf(BadAnnotationArguments::class), issues.map { it.kind::class })
        assertEquals("`@internal` takes no arguments, not (x)", issues.single().kind.message)
    }

    @Test
    fun numberArgumentsMustBeInRange() {
        fun member(vararg args: Arg) = Variant("V", listOf(Member("a", 0, listOf(x), listOf(level(*args)))))
        assertEquals(emptyList(), checked(member(number(1))))
        assertEquals(emptyList(), checked(member(number(49))))
        assertEquals(listOf(BadAnnotationArguments::class), checked(member(number(0))).map { it.kind::class })
        val over = checked(member(number(50)))
        assertEquals("`@level` takes (1..49), not (50)", over.single().kind.message)
        assertEquals(DeclLocation(member = 0, annotation = 0), over.single().at.part)
    }

    @Test
    fun wordArgumentsMustBeAllowed() {
        assertEquals(emptyList(), checked(on(rounding(Arg.Word("half_even")))))
        assertEquals(emptyList(), checked(on(rounding(Arg.Word("down")))))
        assertEquals("`@rounding` takes (half_even | down), not (up)", checked(on(rounding(Arg.Word("up")))).single().kind.message)
    }

    @Test
    fun argumentsMustBeTheRightKind() =
        assertEquals(listOf(BadAnnotationArguments::class), checked(on(rounding(number(1)))).map { it.kind::class })

    @Test
    fun argumentsMustBeTheRightCount() {
        assertEquals("`@rounding` takes (half_even | down), not no arguments", checked(on(rounding())).single().kind.message)
        assertEquals(
            listOf(BadAnnotationArguments::class),
            checked(on(rounding(Arg.Word("down"), Arg.Word("down")))).map { it.kind::class },
        )
    }

    @Test
    fun oneIssuePerAnnotation() =
        assertEquals(
            listOf(MisplacedAnnotation("level", Target.DECL, setOf(Target.MEMBER))),
            checked(on(level(Arg.Word("x")))).map { it.kind },
        )

    @Test
    fun theDefaultRegistryIsTheCoreOne() = assertEquals(listOf(UnknownAnnotation("level")), kinds(on(level(number(5)))))

    @Test
    fun publicFieldUsingAnInternalDeclaration() {
        val issues = issues(Record("A", listOf(Field("h", ref))), hidden)
        assertEquals(listOf(issue(0, InternalReference("H"), DeclLocation(field = 0, type = path()))), issues)
        assertEquals(Severity.WARNING, issues.single().kind.severity)
    }

    @Test
    fun internalReferenceIsReportedWhereTheNameIs() =
        assertEquals(
            listOf(issue(0, InternalReference("H"), DeclLocation(field = 0, type = path(Inner)))),
            issues(Record("A", listOf(Field("hs", Seq(ref)))), hidden),
        )

    @Test
    fun idTargetsAndTablesCount() =
        assertEquals(
            listOf(InternalReference("H"), InternalReference("H")),
            kinds(Record("A", listOf(Field("hs", Table(ref)), Field("h", Id("H")))), hidden),
        )

    @Test
    fun publicMemberPayloadUsingAnInternalDeclaration() =
        assertEquals(
            listOf(issue(0, InternalReference("H"), DeclLocation(member = 0, field = 0, type = path()))),
            issues(Variant("V", listOf(Member("a", 0, listOf(Field("h", ref))))), hidden),
        )

    @Test
    fun publicAliasUsingAnInternalDeclaration() =
        assertEquals(listOf(issue(0, InternalReference("H"), DeclLocation(type = path()))), issues(Alias("T", ref), hidden))

    @Test
    fun internalFieldMayUseIt() = assertEquals(emptyList(), issues(Record("A", listOf(Field("h", ref, listOf(internal)))), hidden))

    @Test
    fun internalMemberMayUseIt() =
        assertEquals(
            emptyList(),
            issues(Variant("V", listOf(Member("a", 0, listOf(Field("h", ref)), listOf(internal)), Member("b", 1, listOf(x)))), hidden),
        )

    @Test
    fun internalDeclarationMayUseIt() {
        assertEquals(emptyList(), issues(Record("A", listOf(Field("h", ref)), listOf(internal)), hidden))
        assertEquals(emptyList(), issues(Alias("T", ref, listOf(internal)), hidden))
    }

    @Test
    fun internalDeclarationMayUseItself() =
        assertEquals(emptyList(), issues(Record("H", listOf(x, Field("next", Type.Collection.Single.Option(ref))), listOf(internal))))

    @Test
    fun internalFieldsAndMembersCantBeReferencedByName() =
        assertEquals(
            emptyList(),
            issues(Record("A", listOf(Field("b", Type.Ref("B")))), Record("B", listOf(Field("x", Bool, listOf(internal))))),
        )

    @Test
    fun codes() =
        assertEquals(
            (112..116).map { "IDL$it" },
            listOf(
                UnknownAnnotation("a"),
                MisplacedAnnotation("a", Target.DECL, emptySet()),
                BadAnnotationArguments("a", AnnotationSpec(emptySet()), emptyList()),
                DuplicateAnnotation("a"),
                InternalReference("A"),
            ).map { it.id },
        )

    @Test
    fun pretty() {
        assertEquals("@internal", internal.pretty)
        assertEquals("@level(5, x)", level(number(5), Arg.Word("x")).pretty)
    }
}
