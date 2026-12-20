package xyz.malefic.parz.idl.model

import com.ionspin.kotlin.bignum.integer.BigInteger

/**
 * An annotation on a declaration, field or member, such as `@internal` or `@level(5)`. Annotations are schema metadata: they never
 * change how a value is encoded.
 */
data class Annotation(
    val name: String,
    val args: List<Arg> = emptyList(),
) {
    sealed interface Arg {
        val pretty: String

        /**
         * A word, such as `internal` or `level`.
         */
        data class Word(
            val text: String,
        ) : Arg {
            override val pretty get() = text
        }

        /**
         * A number, such as `5` or `-1`.
         */
        data class Number(
            val value: BigInteger,
        ) : Arg {
            override val pretty get() = value.toString()
        }
    }

    val pretty get() = "@$name" + if (args.isEmpty()) "" else args.joinToString(", ", "(", ")") { it.pretty }

    companion {
        /**
         * The name of the annotation that keeps an item out of contract-facing docs.
         */
        const val INTERNAL = "internal"
    }
}

/**
 * Whether these annotations include `@internal`.
 */
val List<Annotation>.hasInternal get() = any { it.name == Annotation.INTERNAL }

/**
 * What an annotation can be written on.
 */
enum class Target(
    val pretty: String,
) {
    DECL("declaration"),
    FIELD("field"),
    MEMBER("member"),
}

/**
 * What a known annotation may be written on, and the arguments it takes, in order.
 *
 * @param targets The targets this annotation may be written on.
 * @param args The arguments this annotation takes, all required.
 */
data class AnnotationSpec(
    val targets: Set<Target>,
    val args: List<ArgSpec> = emptyList(),
) {
    /**
     * Whether [args] are accepted by this spec.
     */
    fun accepts(args: List<Annotation.Arg>) =
        args.size == this.args.size &&
            this.args.zip(args).all { (val first, val second) -> first.accepts(second) }

    /**
     * The arguments this spec takes, written like `(1..49)`, or `no arguments`.
     */
    val pretty get() = if (args.isEmpty()) "no arguments" else args.joinToString(", ", "(", ")") { it.pretty }
}

/**
 * One argument a known annotation takes.
 */
sealed interface ArgSpec {
    val pretty: String

    /**
     * Whether this spec accepts [arg].
     */
    fun accepts(arg: Annotation.Arg): Boolean

    /**
     * A word from [allowed].
     */
    data class Word(
        val allowed: Set<String>,
    ) : ArgSpec {
        override val pretty get() = allowed.joinToString(" | ")

        override fun accepts(arg: Annotation.Arg) = arg is Annotation.Arg.Word && arg.text in allowed
    }

    /**
     * An integer in [range].
     */
    data class Number(
        val range: IntRange,
    ) : ArgSpec {
        override val pretty get() = "${range.first}..${range.last}"

        override fun accepts(arg: Annotation.Arg) =
            arg is Annotation.Arg.Number && arg.value >= BigInteger(range.first) && arg.value <= BigInteger(range.last)
    }
}

/**
 * The core annotations every schema knows.
 */
val coreAnnotations =
    mapOf(Annotation.INTERNAL to AnnotationSpec(setOf(Target.DECL, Target.FIELD, Target.MEMBER)))
