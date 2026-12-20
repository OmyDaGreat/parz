package xyz.malefic.parz.idl.model

/**
 * A location within a declaration, or a part of one.
 */
data class DeclLocation(
    val member: Int? = null,
    val field: Int? = null,
    val type: TypePath? = null,
    val tag: Boolean = false,
    val annotation: Int? = null,
)

/**
 * A location within a schema, or a part of one.
 */
data class SchemaLocation(
    val decl: Int,
    val part: DeclLocation = DeclLocation(),
)
