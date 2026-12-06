package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Checked
import xyz.malefic.parz.core.Diagnostic
import xyz.malefic.parz.core.Errors
import xyz.malefic.parz.core.Sink
import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.idl.model.Decl.Alias
import xyz.malefic.parz.idl.model.Decl.Record
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant
import xyz.malefic.parz.idl.model.SchemaIssueKind.CyclicType
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateDecl
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateFieldName
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateMemberName
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateMemberTag
import xyz.malefic.parz.idl.model.SchemaIssueKind.DuplicateTable
import xyz.malefic.parz.idl.model.SchemaIssueKind.FieldPath.RecordPath
import xyz.malefic.parz.idl.model.SchemaIssueKind.FieldPath.VariantPath
import xyz.malefic.parz.idl.model.SchemaIssueKind.InvalidMapKey
import xyz.malefic.parz.idl.model.SchemaIssueKind.InvalidTarget
import xyz.malefic.parz.idl.model.SchemaIssueKind.MissingTable
import xyz.malefic.parz.idl.model.SchemaIssueKind.UnknownType

enum class Step { Inner, Key, Value }
typealias TypePath = List<Step>

data class Walked(
    val path: TypePath,
    val type: Type,
)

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

context(sink: Sink<Diagnostic<SchemaIssueKind>>)
private fun Type.misplacedTables(
    decl: Decl,
    field: SchemaIssueKind.FieldPath?,
    map: Map<String, Decl>,
) = walk()
    .filter { (val path, val type) -> path.isNotEmpty() && type.tableOf(map) != null }
    .forEach { (val type) -> sink.report(Diagnostic(null, SchemaIssueKind.MisplacedTable(type, decl, field))) }

/**
 * Validates the fields of a record. Also calls [checkMapKeys].
 * @param sink The sink to report errors to.
 * @param decl The record declaration.
 * @param fields The fields to validate.
 * @param declarationMap A map of declaration names to declarations.
 * @param pathOf A function that returns the path of a field.
 */
context(sink: Sink<Diagnostic<SchemaIssueKind>>)
private fun checkFieldDecls(
    decl: Decl,
    fields: List<Field>,
    declarationMap: Map<String, Decl>,
    tables: Set<String>,
    pathOf: (Field) -> SchemaIssueKind.FieldPath,
) {
    fun report(kind: SchemaIssueKind) = sink.report(Diagnostic(null, kind))
    val fieldNames = mutableSetOf<String>()
    val targets = mutableSetOf<String>()
    fields.forEach { field ->
        val path = pathOf(field)
        field.type
            .also { it.misplacedTables(decl, path, declarationMap) }
            .refs()
            .filter { it !in declarationMap }
            .forEach {
                report(UnknownType(it, decl, path))
            }
        checkMapKeys(field.type, decl, path, declarationMap)
        checkReferenceTypes(field.type, decl, path, declarationMap, tables)
        if (!fieldNames.add(field.name.generatorDistinct())) {
            report(DuplicateFieldName(path, decl))
        }
        (field.type.tableOf(declarationMap)?.inner as? Type.Ref)?.let {
            if (!targets.add(it.name)) report(DuplicateTable(it.name, decl, path))
        }
    }
}

/**
 * The key type of every map in this type, including maps nested in options, sequences, and other maps.
 */
private fun Type.mapKeys() =
    walk()
        .filter { (val type) -> type is Type.Collection.Map }
        .map { (val type) -> (type as Type.Collection.Map).keys }

/**
 * Whether this type can key a map: any primitive but void or a ref to an enum variant, directly or through aliases.
 *
 * Unknown refs and alias cycles count aren't dealt with, since they're already reported as [UnknownType] and [CyclicType] elsewhere.
 */
private fun Type.isAllowedKey(
    declarationMap: Map<String, Decl>,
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
            when (val decl = declarationMap[name]) {
                null -> true
                is Record -> false
                is Variant -> decl.members.all { it.payload.isEmpty() }
                is Alias -> name in seen || decl.type.isAllowedKey(declarationMap, seen + name)
            }
        }
    }

/**
 * Validates the keys of a map.
 * @param sink The sink to report errors to.
 * @param type The map type to validate.
 * @param decl The declaration of the map.
 * @param field The path of the map.
 * @param declarationMap A map of declaration names to declarations.
 */
context(sink: Sink<Diagnostic<SchemaIssueKind>>)
private fun checkMapKeys(
    type: Type,
    decl: Decl,
    field: SchemaIssueKind.FieldPath?,
    declarationMap: Map<String, Decl>,
) = type.mapKeys().filterNot { it.isAllowedKey(declarationMap) }.forEach { sink.report(Diagnostic(null, InvalidMapKey(it, decl, field))) }

/**
 * Every `id<…>` and `table<…>` in this type, including ones nested in other types.
 */
private fun Type.references() = walk().filter { (val type) -> type is Type.Primitive.Id || type is Type.Collection.Single.Table }.toList()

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
private fun tableTargets(decls: List<Decl>): Set<String> =
    decls
        .asSequence()
        .flatMap { it.types() }
        .flatMap { it.references() }
        .map { (val type) -> type }
        .filterIsInstance<Type.Collection.Single.Table>()
        .mapNotNullTo(HashSet()) { (it.inner as? Type.Ref)?.name }

/**
 * Validates every `id<…>` and `table<…>` in a type:
 * - Its target must name a record or variant directly ([InvalidTarget]); unknown names are left to [UnknownType]
 * - Every `id<T>` needs a `table<T>` somewhere in the schema ([MissingTable])
 */
context(sink: Sink<Diagnostic<SchemaIssueKind>>)
private fun checkReferenceTypes(
    type: Type,
    decl: Decl,
    field: SchemaIssueKind.FieldPath?,
    declarationMap: Map<String, Decl>,
    tables: Set<String>,
) = type.references().forEach { ref ->
    val target =
        when (ref.type) {
            is Type.Primitive.Id -> ref.type.target
            is Type.Collection.Single.Table -> (ref.type.inner as? Type.Ref)?.name
            else -> null
        }
    val kind =
        when {
            target == null -> InvalidTarget(ref.type, decl, field)
            target !in declarationMap -> null
            declarationMap.getValue(target) is Alias -> InvalidTarget(ref.type, decl, field)
            ref.type is Type.Primitive.Id && target !in tables -> MissingTable(target, decl, field)
            else -> null
        }
    kind?.let { sink.report(Diagnostic(null, it)) }
}

/**
 * Validates a list of declarations, reporting any errors found.
 * @param decls The declarations to validate
 * @return A list of errors found within the declarations through [Checked]
 */
fun validate(decls: List<Decl>): Errors<Diagnostic<SchemaIssueKind>> =
    collecting {
        fun report(kind: SchemaIssueKind) = contextOf<Sink<Diagnostic<SchemaIssueKind>>>().report(Diagnostic(null, kind))

        val distinct = decls.distinctDecls()
        val declarations = distinct.mapTo(HashSet()) { it.name }
        val declarationMap = distinct.associateBy { it.name }
        val reportedCycles = HashSet<String>()
        val tables = tableTargets(distinct)
        distinct.forEach { decl ->
            when (decl) {
                is Record -> {
                    checkFieldDecls(decl, decl.fields, declarationMap, tables, ::RecordPath)
                }

                is Variant -> {
                    val memberNames = mutableSetOf<String>()
                    val memberTags = mutableSetOf<Int>()
                    decl.members.forEach { member ->
                        checkFieldDecls(decl, member.payload, declarationMap, tables) { VariantPath(member, it) }
                        if (!memberNames.add(member.name.generatorDistinct())) {
                            report(DuplicateMemberName(member.name, decl, member))
                        }
                        if (!memberTags.add(member.tag)) {
                            report(DuplicateMemberTag(member.tag, decl, member))
                        }
                    }
                }

                is Alias -> {
                    decl.type.misplacedTables(decl, null, declarationMap)
                    decl.isCyclic(declarationMap)?.let { it ->
                        if (it.none { it in reportedCycles }) {
                            reportedCycles += it
                            report(CyclicType(it, decl))
                        }
                    }
                    decl.type
                        .refs()
                        .filter { it !in declarations }
                        .forEach { report(UnknownType(it, decl, null)) }
                    checkMapKeys(decl.type, decl, null, declarationMap)
                    checkReferenceTypes(decl.type, decl, null, declarationMap, tables)
                }
            }
        }

        val known = buildable(distinct)
        for (start in distinct.map { it.name }.filter { it !in known }) {
            val path = mutableListOf<String>()
            var current = start
            while (current !in path) {
                path += current
                current = declarationMap.getValue(current).blame(known, declarations)!!
            }
            val cycle = path.drop(path.indexOf(current)) + current
            if (cycle.none { it in reportedCycles }) {
                reportedCycles += cycle
                val rotated = cycle.rotateCycleTo { declarationMap[it] is Record }
                report(CyclicType(rotated, declarationMap.getValue(rotated.first())))
            }
        }
    }

context(sink: Sink<Diagnostic<SchemaIssueKind>>)
private fun List<Decl>.distinctDecls(): List<Decl> {
    val set = HashSet<String>()
    val list = ArrayList<Decl>()
    for (e in this) {
        val key = e.name.generatorDistinct()
        if (set.add(key)) list.add(e) else sink.report(Diagnostic(null, DuplicateDecl(e)))
    }
    return list
}

fun Type.refs(): Set<String> =
    walk()
        .mapNotNull { (val type) ->
            when (type) {
                is Type.Ref -> type.name
                is Type.Primitive.Id -> type.target
                else -> null
            }
        }.toSet()

fun String.generatorDistinct() = replace("_", "").lowercase()

private fun Type.tableOf(
    declarationMap: Map<String, Decl>,
    seen: Set<String> = emptySet(),
): Type.Collection.Single.Table? =
    when (this) {
        is Type.Collection.Single.Table -> this
        is Type.Ref -> (declarationMap[name] as? Alias)?.takeIf { name !in seen }?.type?.tableOf(declarationMap, seen + name)
        else -> null
    }
