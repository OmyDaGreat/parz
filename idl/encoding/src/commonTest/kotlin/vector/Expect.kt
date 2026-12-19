package xyz.malefic.parz.idl.encoding.vector

import xyz.malefic.parz.core.Severity

data class At(
    val line: Int,
    val column: Int,
)

data class Expect(
    val severity: Severity,
    val code: String,
    val at: At?,
)
