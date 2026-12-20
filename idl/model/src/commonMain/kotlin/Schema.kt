package xyz.malefic.parz.idl.model

import xyz.malefic.parz.core.Severity
import xyz.malefic.parz.core.severity
import xyz.malefic.parz.idl.model.Decl.Alias
import xyz.malefic.parz.idl.model.Decl.Record
import xyz.malefic.parz.idl.model.Decl.Record.Field
import xyz.malefic.parz.idl.model.Decl.Variant

sealed interface Decl {
    val name: String
    val annotations: List<Annotation>

    data class Record(
        override val name: String,
        val fields: List<Field>,
        override val annotations: List<Annotation> = emptyList(),
    ) : Decl {
        init {
            requireShape { recordShape(name, fields) }
        }

        data class Field(
            override val name: String,
            val type: Type,
            val annotations: List<Annotation> = emptyList(),
        ) : FieldLike {
            init {
                requireShape(nameShape(name))
            }
        }
    }

    data class Variant(
        override val name: String,
        val members: List<Member>,
        val isEnum: Boolean = false,
        override val annotations: List<Annotation> = emptyList(),
    ) : Decl {
        init {
            requireShape { variantShape(name, members, isEnum) }
        }

        data class Member(
            override val name: String,
            override val tag: Int,
            override val payload: List<Field> = emptyList(),
            val annotations: List<Annotation> = emptyList(),
        ) : MemberLike {
            init {
                requireShape(nameShape(name) ?: tagShape(tag))
            }
        }
    }

    data class Alias(
        override val name: String,
        val type: Type,
        override val annotations: List<Annotation> = emptyList(),
    ) : Decl {
        init {
            requireShape { aliasShape(name) }
        }
    }
}

sealed interface Resolved {
    data class Record(
        val decl: Decl.Record,
    ) : Resolved

    data class Variant(
        val decl: Decl.Variant,
    ) : Resolved

    data class Other(
        val type: Type,
    ) : Resolved
}

data class Schema(
    val decls: List<Decl>,
) {
    private val byName = decls.associateBy { it.name }

    init {
        val problems = validate()
        require(problems.diagnostics.none { it.kind.severity == Severity.ERROR }) {
            "Schema validation failed: ${problems.diagnostics.joinToString { it.kind.message }}"
        }
    }

    companion {
        @Suppress("PropertyName")
        val EMPTY = Schema(emptyList())
    }

    operator fun get(name: String) = byName[name]

    fun resolve(type: Type): Resolved =
        when (type) {
            is Type.Ref -> {
                when (val decl = get(type.name) ?: error("Unresolved type reference in schema: ${type.name}")) {
                    is Record -> Resolved.Record(decl)
                    is Variant -> Resolved.Variant(decl)
                    is Alias -> resolve(decl.type)
                }
            }

            else -> {
                Resolved.Other(type)
            }
        }

    fun validate() = validate(decls)
}
