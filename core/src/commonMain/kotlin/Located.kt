package xyz.malefic.parz.core

data class Located<out L, out K>(
    val at: L,
    val kind: K,
)

fun <L, K> Sink<Located<L, K>>.at(location: L) = Sink<K> { report(Located(location, it)) }

fun <A, B, K> Sink<Located<B, K>>.relocated(f: (A) -> B): Sink<Located<A, K>> = Sink { (val at, val kind) -> report(Located(f(at), kind)) }
