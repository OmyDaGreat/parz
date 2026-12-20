package xyz.malefic.parz.idl.encoding.vector

/**
 * Represents a test case for the vector tests.
 *
 * @param file The name of the file containing the test case.
 * @param name The name of the test case.
 * @param line The line number in the source file where the test case starts.
 * @param sections The sections of the test case, keyed by their names.
 */
data class Case(
    val file: String,
    val name: String,
    val line: Int,
    val sections: Map<String, Section>,
)

/**
 * Represents a section of a test case.
 *
 * @param text The text of the section.
 * @param line The line number in the source file where the section starts.
 */
data class Section(
    val text: String,
    val line: Int,
)
