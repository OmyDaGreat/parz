package xyz.malefic.parz.idl.model

data class DeclLocation(
    val member: Int? = null,
    val field: Int? = null,
    val type: TypePath? = null,
    val tag: Boolean = false,
)

data class SchemaLocation(
    val decl: Int,
    val part: DeclLocation = DeclLocation(),
)
