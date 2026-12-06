package xyz.malefic.parz.tooling.cli

import xyz.malefic.parz.core.collecting
import xyz.malefic.parz.core.render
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
        (val accepted = value, val diagnostics) =
            collecting {
                val accepted = parse(lex(source)).accept(decls.values.map { it.decl })
                accepted.forEach { decls[it.decl.name] = it }
                accepted.map { it.syntax }
            }

        val output = if (debug) SchemaSyntax(accepted).toString() else SchemaSyntax(accepted).pretty()
        val blocks =
            diagnostics.sortedWith(compareBy(nullsLast()) { it.at?.start }).map { it.render(source) } +
                listOf(output).filter { it.isNotEmpty() }
        if (blocks.isNotEmpty()) println(blocks.joinToString("\n\n"))
    }
}
