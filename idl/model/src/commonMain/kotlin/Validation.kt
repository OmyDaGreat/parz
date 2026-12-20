package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Checked
import xyz.malefic.parz.core.Errors
import xyz.malefic.parz.core.Located
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.at
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.relocated
import xyz.malefic.parz.core.sink
import xyz.malefic.parz.idl.model.Decl.Alias
import xyz.malefic.parz.idl.model.Decl.Record
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant
import xyz.malefic.parz.idl.model.SchemaKind.BadAnnotationArguments
import xyz.malefic.parz.idl.model.SchemaKind.CyclicType
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateAnnotation
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateDecl
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateFieldName
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateMemberName
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateMemberTag
import xyz.malefic.parz.idl.model.SchemaKind.DuplicateTable
import xyz.malefic.parz.idl.model.SchemaKind.InternalReference
import xyz.malefic.parz.idl.model.SchemaKind.InvalidMapKey
import xyz.malefic.parz.idl.model.SchemaKind.InvalidTarget
import xyz.malefic.parz.idl.model.SchemaKind.MisplacedAnnotation
import xyz.malefic.parz.idl.model.SchemaKind.MisplacedTable
import xyz.malefic.parz.idl.model.SchemaKind.MissingTable
import xyz.malefic.parz.idl.model.SchemaKind.UnknownAnnotation
import xyz.malefic.parz.idl.model.SchemaKind.UnknownType

/**
 * An enum representing the different steps in a type path.
 */
enum class Step { Inner, Key, Value }

/**
 * A type alias for a list of steps representing a path within a type.
 */
typealias TypePath = List<Step>

/**
 * A data class that represents a type and its path within the schema.
 */
data class Walked(
    val path: TypePath,
    val type: Type,
)

/**
 * Walks the type and its subtypes, yielding a sequence of [Walked] objects representing each type and its path.
 */
fun Type.walk(path: TypePath = emptyList()): Sequence<Walked> =
    sequence {
        val t = this@walk
        yield(Walked(path, t))
        when (t) {
            is Type.Collection.Single -> {
                yieldAll(t.inner.walk(path + Step.Inner))
            }

            is Type.Collection.Map -> {
                yieldAll(t.keys.walk(path + Step.Key))
                yieldAll(t.values.walk(path + Step.Value))
            }

            else -> {}
        }
    }

/**
 * Declarations paired with their index in the list given to [validate].
 */
typealias IndexedDecls = List<IndexedValue<Decl>>

/**
 * Declarations by name, each with its index in the list given to [validate].
 */
private typealias ByName = Map<String, IndexedValue<Decl>>

/**
 * An issue located within one declaration.
 */
private typealias DeclIssue = Located<DeclLocation, SchemaKind>

/**
 * An issue located by its path within one written type.
 */
private typealias TypeIssue = Located<TypePath, SchemaKind>

/**
 * Validates a list of declarations, reporting any errors found at the index of the declaration they're in.
 * @param decls The declarations to validate
 * @param known The annotations to check against; any other is reported as [UnknownAnnotation]
 * @return A list of errors found within the declarations through [Checked]
 */
fun validate(
    decls: List<Decl>,
    known: Map<String, AnnotationSpec> = coreAnnotations,
): Errors<SchemaIssue> =
    collecting {
        val sink = sink<SchemaIssue>()
        val distinct = decls.withIndex().distinctDecls()
        val byName = distinct.associateBy { it.value.name }
        val tables = tableTargets(distinct)
        val reportedCycles = HashSet<String>()
        val internal = distinct.filter { it.value.annotations.hasInternal }.mapTo(HashSet()) { it.value.name }
        val context = Context(byName, tables, known, internal)
        distinct.forEach { (val index, val decl = value) ->
            context(sink.relocated { at: DeclLocation -> SchemaLocation(index, at) }) {
                decl.check(context, reportedCycles)
            }
        }

        val buildable = buildable(distinct)
        for (start in distinct.map { it.value.name }.filter { it !in buildable }) {
            val path = mutableListOf<String>()
            var current = start
            while (current !in path) {
                path += current
                current = byName.getValue(current).value.blame(buildable, byName.keys)!!
            }
            val cycle = path.drop(path.indexOf(current)) + current
            if (cycle.none { it in reportedCycles }) {
                reportedCycles += cycle
                val rotated = cycle.rotateCycleTo { byName[it]?.value is Record }
                sink.report(SchemaIssue(SchemaLocation(byName.getValue(rotated.first()).index), CyclicType(rotated)))
            }
        }
    }

/**
 * Drops every declaration whose name repeats an earlier one, reporting each as [DuplicateDecl] at its own index.
 */
context(sink: Sink<SchemaIssue>)
private fun Iterable<IndexedValue<Decl>>.distinctDecls(): IndexedDecls {
    val set = HashSet<String>()
    val list = ArrayList<IndexedValue<Decl>>()
    for (e in this) {
        val key = e.value.name.generatorDistinct()
        if (set.add(key)) list.add(e) else sink.report(SchemaIssue(SchemaLocation(e.index), DuplicateDecl(e.value.name)))
    }
    return list
}

/**
 * What every declaration is checked against.
 * @property tables The names of every declaration some `table<…>` holds.
 * @property known The annotations to check against.
 * @property internal The names of every `@internal` declaration.
 */
private data class Context(
    val byName: ByName,
    val tables: Set<String>,
    val known: Map<String, AnnotationSpec>,
    val internal: Set<String>,
) {
    /**
     * The `@internal` declarations a type may not refer to without [InternalReference]: none if the type is itself in an internal
     * declaration, member or field ([public] is false), since docs don't show it.
     */
    fun hidden(public: Boolean) = if (public) internal else emptySet()
}

/**
 * Validates one declaration: its annotations, and its fields or members, or its aliased type.
 * @param reportedCycles Names already in a reported cycle, so each cycle is reported once.
 */
context(sink: Sink<DeclIssue>)
private fun Decl.check(
    context: Context,
    reportedCycles: MutableSet<String>,
) {
    val byName = context.byName
    val tables = context.tables
    val public = !annotations.hasInternal
    annotations.check(Target.DECL, context.known) { DeclLocation(annotation = it) }
    when (this) {
        is Record -> {
            fields.check(null, context, public)
        }

        is Variant -> {
            val memberNames = mutableSetOf<String>()
            val memberTags = mutableSetOf<Int>()
            members.forEachIndexed { m, (val name, val tag, val payload) ->
                val memberAnnotations = members[m].annotations
                memberAnnotations.check(Target.MEMBER, context.known) { DeclLocation(member = m, annotation = it) }
                payload.check(m, context, public && !memberAnnotations.hasInternal)
                if (!memberNames.add(name.generatorDistinct())) {
                    sink.at(DeclLocation(member = m)).report(DuplicateMemberName(name))
                }
                if (!memberTags.add(tag)) {
                    sink.at(DeclLocation(member = m, tag = true)).report(DuplicateMemberTag(tag))
                }
            }
        }

        is Alias -> {
            isCyclic(byName)?.let { cycle ->
                if (cycle.none { it in reportedCycles }) {
                    reportedCycles += cycle
                    sink.at(DeclLocation()).report(CyclicType(cycle))
                }
            }
            context(sink.relocated { at: TypePath -> DeclLocation(type = at) }) {
                type.check(byName, tables, context.hidden(public))
            }
        }
    }
}

/**
 * Validates annotations written on a [target]: each must be known ([UnknownAnnotation], only a warning), not repeated
 * ([DuplicateAnnotation]), allowed on [target] ([MisplacedAnnotation]), and given the arguments its spec takes
 * ([BadAnnotationArguments]). Each annotation gets at most one issue, reported at the location [at] gives for its index.
 */
context(sink: Sink<DeclIssue>)
private fun List<Annotation>.check(
    target: Target,
    known: Map<String, AnnotationSpec>,
    at: (Int) -> DeclLocation,
) {
    val seen = HashSet<String>()
    forEachIndexed { i, (val name, val args) ->
        val spec = known[name]
        val here = sink.at(at(i))
        when {
            spec == null -> here.report(UnknownAnnotation(name))
            !seen.add(name) -> here.report(DuplicateAnnotation(name))
            target !in spec.targets -> here.report(MisplacedAnnotation(name, target, spec.targets))
            !spec.accepts(args) -> here.report(BadAnnotationArguments(name, spec, args))
        }
    }
}

/**
 * Validates the fields of a record, or the payload of the variant member at index [member]: each field's annotations and type, and
 * that no two fields share a name or hold a table for the same target.
 * @param public Whether the record or member is shown in contract-facing docs (isn't `@internal`).
 */
context(sink: Sink<DeclIssue>)
private fun List<Field>.check(
    member: Int?,
    context: Context,
    public: Boolean,
) {
    val byName = context.byName
    val tables = context.tables
    val fieldNames = mutableSetOf<String>()
    val targets = mutableSetOf<String>()
    forEachIndexed { i, (val name, val type, val annotations) ->
        annotations.check(Target.FIELD, context.known) { DeclLocation(member, i, annotation = it) }
        context(sink.relocated { at: TypePath -> DeclLocation(member, i, at) }) {
            type.check(byName, tables, context.hidden(public && !annotations.hasInternal))
        }
        val here = sink.at(DeclLocation(member, i))
        if (!fieldNames.add(name.generatorDistinct())) {
            here.report(DuplicateFieldName(name))
        }
        (type.tableOf(byName)?.inner as? Type.Ref)?.let {
            if (!targets.add(it.name)) here.report(DuplicateTable(it.name))
        }
    }
}

/**
 * Validates one written type, reporting each issue at its path in the type:
 * - Every name and `id<…>` target must be declared ([UnknownType])
 * - A table may only be the whole type, not nested in another ([MisplacedTable])
 * - Every map key must be allowed ([InvalidMapKey]), reported at the key
 * - Every `id<…>` and `table<…>` must target a record or variant, and every id needs a table ([targetIssue])
 * - Names in [hidden] (`@internal` declarations, when this type isn't internal itself) should not be used ([InternalReference])
 */
context(sink: Sink<TypeIssue>)
private fun Type.check(
    byName: ByName,
    tables: Set<String>,
    hidden: Set<String>,
) = walk().forEach { (val path, val type) ->
    val here = sink.at(path)
    when (type) {
        is Type.Ref -> {
            if (type.name !in byName) here.report(UnknownType(type.name))
            if (type.name in hidden) here.report(InternalReference(type.name))
        }

        is Type.Primitive.Id -> {
            if (type.target !in byName) here.report(UnknownType(type.target))
            if (type.target in hidden) here.report(InternalReference(type.target))
        }

        is Type.Collection.Map -> {
            if (!type.keys.isAllowedKey(byName)) sink.at(path + Step.Key).report(InvalidMapKey(type.keys))
        }

        else -> {}
    }
    if (path.isNotEmpty() && type.tableOf(byName) != null) here.report(MisplacedTable(type))
    type.targetIssue(byName, tables)?.let(here::report)
}

/**
 * The issue with this `id<…>` or `table<…>`'s target, if any; `null` for every other type:
 * - Its target must name a record or variant directly ([InvalidTarget]); unknown names are left to [UnknownType]
 * - Every `id<T>` needs a `table<T>` somewhere in the schema ([MissingTable])
 */
private fun Type.targetIssue(
    byName: ByName,
    tables: Set<String>,
): SchemaKind? {
    val target =
        when (this) {
            is Type.Primitive.Id -> target
            is Type.Collection.Single.Table -> (inner as? Type.Ref)?.name
            else -> return null
        }
    return when {
        target == null -> InvalidTarget(this)
        target !in byName -> null
        byName.getValue(target).value is Alias -> InvalidTarget(this)
        this is Type.Primitive.Id && target !in tables -> MissingTable(target)
        else -> null
    }
}

/**
 * Whether this type can key a map: any primitive but void or a ref to an enum variant, directly or through aliases.
 *
 * Unknown refs and alias cycles aren't dealt with, since they're already reported as [UnknownType] and [CyclicType] elsewhere.
 */
private fun Type.isAllowedKey(
    byName: ByName,
    seen: Set<String> = emptySet(),
): Boolean =
    when (this) {
        is Type.Primitive -> {
            this !is Type.Primitive.Void
        }

        is Type.Collection -> {
            false
        }

        is Type.Ref -> {
            when (val decl = byName[name]?.value) {
                null -> true
                is Record -> false
                is Variant -> decl.members.all { it.payload.isEmpty() }
                is Alias -> name in seen || decl.type.isAllowedKey(byName, seen + name)
            }
        }
    }

/**
 * Every type written in this declaration: its fields, member payloads, or aliased type.
 */
private fun Decl.types(): List<Type> =
    when (this) {
        is Record -> fields.map { it.type }
        is Variant -> members.flatMap { m -> m.payload.map { it.type } }
        is Alias -> listOf(type)
    }

/**
 * The names of every declaration some `table<…>` in [decls] holds.
 */
private fun tableTargets(decls: IndexedDecls): Set<String> =
    decls
        .asSequence()
        .flatMap { it.value.types() }
        .flatMap { it.walk() }
        .map { it.type }
        .filterIsInstance<Type.Collection.Single.Table>()
        .mapNotNullTo(HashSet()) { (it.inner as? Type.Ref)?.name }

/**
 * The table this type is, directly or through aliases, or `null` if it isn't one.
 */
private fun Type.tableOf(
    byName: ByName,
    seen: Set<String> = emptySet(),
): Type.Collection.Single.Table? =
    when (this) {
        is Type.Collection.Single.Table -> this
        is Type.Ref -> (byName[name]?.value as? Alias)?.takeIf { name !in seen }?.type?.tableOf(byName, seen + name)
        else -> null
    }

/**
 * Every name this type refers to, including `id<…>` targets.
 */
fun Type.refs(): Set<String> =
    walk()
        .mapNotNull { (val type) ->
            when (type) {
                is Type.Ref -> type.name
                is Type.Primitive.Id -> type.target
                else -> null
            }
        }.toSet()

/**
 * Creates a distinct name safe for generators by removing underscores and lowercasing the name.
 */
fun String.generatorDistinct() = replace("_", "").lowercase()
