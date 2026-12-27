# parz

parz is a Kotlin Multiplatform IDL and IR toolchain for business code. It builds for the JVM, JS (node), Android and iOS. COBOL is a large source language and `lang/miniml` a small second one (mostly just for example, as that language can and will be changed through this project significantly), but **the IR is language-neutral**: never narrow the design, names or suggestions to any one specific language (though they can and should be used as examples).

The specs (`*/Spec.adoc`) are the authority on what the IDL, the encoding and the IR mean. A git-ignored `PLAN.md` may hold the maintainer's plan and dated decisions; when it exists, read it before suggesting what to do next. Personal working preferences go in a git-ignored `CLAUDE.local.md`, not here.

## Conventions

- **Nothing is stable before 1.0.** Don't raise public API breaks or release-note items, and don't bump schema or file-format versions. Specs may describe post-1.0 versioning rules, as applying only from 1.0.0.
- **Tests:** one file per topic, the way `idl/model` tests are laid out.
- **To check a behavior,** write a throwaway `ZzProbe.kt` test and delete it afterward (the `probe` skill).

## Build and verify

- `./gradlew build -x lintKotlin --continue` (every target, including the iOS compile), then `./gradlew lintKotlin`. The `verify` skill runs both and summarizes failures.
- A project hook (`.claude/hooks/format-kotlin.sh`) runs the module's `formatKotlin` after every Claude edit to a `.kt`/`.kts` file under a module's `src/`, so files may change right after an edit. Files edited outside Claude still need `./gradlew formatKotlin`.
- A failing test's message is in `<module>/build/test-results/jvmTest/*.xml` when the console output is cut short.
- **On iOS/native, a test function must return `Unit`:** `fun x() { assertIs<…>(…) }`, not `fun x() = assertIs<…>(…)`.

## Kotlin in this repo

Compiler flags (in `build-logic`): `-Xreturn-value-checker=full`, `-Xname-based-destructuring=complete`, `-Xcompanion-blocks-and-extensions`, `-Xstrict-equality-for-structural-classes`.

- **Destructuring is by name:** `val (value, diagnostics) = checked` only works if the names match properties. In lambdas, write `{ (val name, val type) -> }`. Positional destructuring is `val [a, b] = pair`.
- **Companion blocks** `companion { … }` and companion extensions (`companion val Annotation.LEVEL`). Extensions can't be declared *inside* a companion block; use private top-level functions.
- **Context parameters** carry sinks: `context(sink: Sink<E>)`, collected with `collecting { … }`.
- **Guarded `when` branches:** `is Token.Symbol if token.char == '-' -> …`.
- An unused return value is an error; discard on purpose with `val _ = f()`.
- For Kotlin language questions, the `kotlinlang` MCP server (`search_kotlinlang`, `get_kotlinlang_page`) has the current docs.

## Layout

| Module | Package | Contents |
|---|---|---|
| `core` | `xyz.malefic.parz.core` | `Sink<E>`, `collecting { }` → `Checked(value, diagnostics)`, `Located<L, K>(at, kind)`, `Diagnostic<K>` = `Located<SourceSpan?, K>` with `render(source)` / `renderAll`, `DiagnosticKind` (code, message; `id` and `severity` come from the code), `SourceSpan`, `Severity` |
| `idl/model` | `xyz.malefic.parz.idl.model` | `Type.kt`, `Value.kt`, `Schema.kt`, `Validation.kt`, `Cycles.kt` (buildability), `Conformance.kt`, `Locations.kt`, `Annotation.kt` (`coreAnnotations`), `Shapes.kt`, `*Diagnostics.kt`, `Decimal.kt` (`rescale`, `coerce`, `text`), `Spec.adoc` |
| `idl/syntax` | `xyz.malefic.parz.idl.syntax` | `Token.kt` (`lex`), `Parser.kt` (`parse`, with recovery), `Syntax.kt` (`pretty()`, `toType()`/`toDecl()`), `Validation.kt` (`accept`, `locate`, `spanOf`), `Spec.adoc` |
| `idl/encoding` | `xyz.malefic.parz.idl.encoding` | `Sexp.kt`, `Reader.kt`, `Encode.kt`, `Decode.kt`, `KeyOrder.kt`, `GralFile.kt`, `Spec.adoc`; conformance vectors in `vectors/*.vectors` |
| `tooling/cli` | `xyz.malefic.parz.tooling.cli` | A REPL `Session` (`accept` against earlier declarations) and directives (`#load`, `#check`, …) |
| `ir` | `xyz.malefic.parz.ir` | `ir.parz` (the IR schema), `irAnnotations` (core + `@level`), `checkIrSchema()`, `irSchema`; `Spec.adoc` (IR meaning and typing); `golden/*.gral` |
| `lang/miniml` | (OCaml, dune) | MiniML, a small expression language; an example frontend that will emit IR |

File names: `.parz` is an IDL schema, `.gral` is encoded data (header `(gral <format> (schema <name> <version>) <Root>)`).

**Text embedded at build time:** files read by tests or tools (`vectors/*.vectors`, `ir.parz`, `golden/*.gral`) stay outside `src` so the OCaml side can read them too, and a Gradle task embeds them as string literals into a generated source (`generateVectors`, `generateIrSchema`, `generateGolden`).

**Vector archives:** `== case ==` starts a case and `-- section --` a section (`schema.parz`, `input.gral` or `input.hex`, then `canonical.gral` or `expect`). `expect` lines are `<severity> <code> [line:col]`, 1-based, columns in code points. Archives are LF-only. Warnings are ignored unless the case has `expect`.

## Diagnostic codes

Codes are stable once released: a new code takes the next free number in its range, and a retired code is never reused. Keep this table current.

| Range | Codes |
|---|---|
| Syntax `IDL0xx` | 001 UnexpectedCharacter, 002 InlineDecl, 003 ExpectedDeclKeyword, 004, 005 ExpectedWord, 006 ExpectedInt, 007, 008 PrecisionOutOfRange, 009 ExpectedDecimalBounds, 011, 012 EmptyPayload (also `ExpectedSymbol`, `ExpectedOption`, `IntegerOutOfRange`, `InvalidType` wrapping a shape error) |
| Schema `IDL10x`–`IDL11x` | 101 UnknownType, 102 DuplicateFieldName, 103 DuplicateMemberName, 104 DuplicateMemberTag, 105 CyclicType, 106 DuplicateDecl, 107 InvalidMapKey, 108 MissingTable (**warning**), 109 InvalidTarget, 110 MisplacedTable, 111 DuplicateTable, 112 UnknownAnnotation (**warning**), 113 MisplacedAnnotation, 114 BadAnnotationArguments, 115 DuplicateAnnotation, 116 InternalReference (**warning**) |
| Shape `IDL12x` | 120 EmptyRecord, 121 EmptyVariant, 122 EmptyName, 123 NegativeTag, 124 EmptyRange, 126 EnumPayload, 127 NegativeLength, 128 VariantNoPayloads (**info**); 125 retired |
| Read `IDL20x` | 201 UnexpectedClose, 202 UnclosedList, 203 UnterminatedString, 204 BadEscape |
| Decode `IDL21x`–`IDL22x` | 210 Expected, 211 UnknownMember, 212 MissingField, 213 UnknownField, 214 DuplicateField, 216 ExpectedOneValue, 217 MissingHeader, 218 UnsupportedVersion, 219 SchemaMismatch, 220 UnknownRootType, 221 WrongRootType, 222 DuplicateKey; 215 and 223 retired |
| Conformance `IDL30x`–`IDL31x` | 301 WrongKind, 302 UnknownMember, 303 MissingField, 304 ExtraField, 305 DanglingId, 306 MissingTable, 307 NegativeId, 308 OutOfRange, 309 TooLong, 310 TooShort, 311 InexactLength, 312 InexactScale |

## Design principles

- **The IDL has two jobs:** a contract language, and the IR's meta-language. Keep it small: compiler-only features (`id`, `table`, `@level`) stay out of contract-facing docs or behind `@internal`.
- **The IDL owns shape, the verifier owns well-formedness, the oracle owns meaning.** `@level` is data the verifier enforces, not an IDL rule.
- **Absent never means "look it up".** Policy (rounding, overflow, conversion) is explicit data on each IR operation, never a default or an `option`.
- **The IR is language-neutral.** Check new nodes and names against more than one source language. Constructs from one language are `@level(high)` or lowered by its frontend; a high-level node has to earn its place by having a lowering worth checking.
- **Where lowering runs:** in an IR pass when two backends or the oracle must agree on the result; in the frontend for pure syntax; in the backend for target-only choices.
- **The low level is ANF:** atoms as operands, `let` names every compound value, `if` only in tail position, join points (blocks with parameters, entered by `jump`) for merges, loops and gotos.

## IDL facts that guide code

- **Variants have members with named fields,** like records. `enum` is a variant whose members have no fields (IDL126). Integer shorthands (`u8`…`i64`) are scale-0 decimals.
- **Recursion:** a type is rejected only if it can never be built. Primitives, `option`, `seq`, `map`, `table` and `id` break cycles.
- **Decimals:** `decimal(p, scale)`, `decimal(min..max, scale)`, either side open (`0..`, `..5`, `..`); `decimal(scale)` alone is an error. `pretty()` writes the shortest form (shorthand, precision, range). Rounding and overflow are not part of the type.
- **Lengths:** `bytes`, `bytes(n)`, `bytes(min..max)` with either side open; `string` or `string(max)`. No maximum is `null`, not a sentinel; a length of 0 is valid.
- **Map keys** may be bool, decimal, string, bytes, id, or an enum-like variant, also through aliases (IDL107).
- **`id<T>`/`table<T>`:** `T` names a record or variant directly (IDL109). A `table<T>` is only ever a field's type, and an id resolves to the innermost `table<T>` in scope (D1). Ids index from 0.
- **Conformance** reports into a `Sink<ConformanceIssue>` and passes structural paths down; `Segment.Entry(key)` names the map key.
- **Encoding:** canonical S-expressions with typed map-key order; decoding is lenient about field order, missing decimal places and uppercase hex. Strict functions return no value on any diagnostic, the `…Lenient` ones keep partial values.
- **`accept`** rejects declarations with errors, repeating until nothing changes, and reports warnings once for what it accepted.

## Useful skills

Project skills (in `.claude/skills/`):

- `verify`: format, build every target, lint, and report only the failures (reads the test XML). Use it instead of running the commands by hand.
- `probe`: answer a behavior question with a throwaway `ZzProbe.kt` test.
- `new-diagnostic`: every place a new, changed or retired `IDLnnn` code must appear.
- `ir-change`: the follow-up checklist after editing `ir/ir.parz` (golden files, IR spec, `Ty` mirror).
- `spec-sync`: check the `Spec.adoc` files against the code.
- `plan-sync`: audit `PLAN.md` (when present) for stale names, done-but-unticked items and unrecorded decisions.

Other skills:

- `/code-review` to review a diff of the user's work before giving feedback, and `/simplify` for a cleanup pass on changed code.
- `engineering:architecture` when a design decision needs its tradeoffs written down (then record the outcome briefly in `PLAN.md`).
- `engineering:testing-strategy` when planning tests for a new area (verifier, generator, vectors).
- `engineering:documentation` when writing or restructuring a `Spec.adoc`.
- `engineering:tech-debt` for a periodic audit; the small items go into `PLAN.md`'s smaller-points list.
- `kotlin-tooling-native-build-performance` if iOS/native compile or link times become a problem.
- `fewer-permission-prompts` to allowlist the read-only Gradle and git commands used here.
