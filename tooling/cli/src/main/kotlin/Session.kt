package xyz.malefic.parz.tooling.cli

import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.renderAll
import xyz.malefic.parz.idl.syntax.Accepted
import xyz.malefic.parz.idl.syntax.SchemaSyntax
import xyz.malefic.parz.idl.syntax.accept
import xyz.malefic.parz.idl.syntax.lex
import xyz.malefic.parz.idl.syntax.parse

class Session {
    val decls = linkedMapOf<String, Accepted>()
    var debug = false
    var running = true

    fun run(source: String) {
        val (value, diagnostics) =
            collecting {
                val accepted = parse(lex(source)).accept(decls.values.map { it.decl })
                accepted.forEach { decls[it.decl.name] = it }
                accepted.map { it.syntax }
            }

        val output = if (debug) SchemaSyntax(value).toString() else SchemaSyntax(value).pretty
        val blocks = diagnostics.renderAll(source) + listOf(output).filter { it.isNotEmpty() }
        if (blocks.isNotEmpty()) println(blocks.joinToString("\n\n"))
    }
}
