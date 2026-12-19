package xyz.malefic.parz.idl.encoding.vector

data class Case(
    val file: String,
    val name: String,
    val line: Int,
    val sections: Map<String, Section>,
)
