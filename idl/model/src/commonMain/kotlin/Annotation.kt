package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger

data class Annotation(
    val name: String,
    val args: List<Arg> = emptyList(),
) {
    sealed interface Arg {
        data class Word(
            val text: String,
        ) : Arg

        data class Number(
            val value: BigInteger,
        ) : Arg
    }
}
