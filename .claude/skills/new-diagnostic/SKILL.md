---
name: new-diagnostic
description: Add, change or retire a parz diagnostic code (IDLnnn) everywhere it has to appear. Use whenever a change introduces a new error/warning, renames or re-words one, changes its severity, or stops reporting one.
---

# Add or retire a diagnostic

Codes are stable once released: a new code takes the **next free number in its range**, and a retired number is **never reused**. Check the table in `CLAUDE.md` for the next free number.

| Family | Code enum and kinds | Spec table | Code test |
|---|---|---|---|
| Syntax IDL0xx | `idl/syntax/.../Diagnostics.kt` (`SyntaxCode`, `SyntaxKind`) | `idl/syntax/Spec.adoc` "Diagnostics" | `idl/syntax/src/commonTest/kotlin/Codes.kt` |
| Schema IDL10x–11x | `idl/model/.../SchemaDiagnostics.kt` | `idl/model/Spec.adoc` | `idl/syntax/.../Codes.kt` (`schema` list, `releasedCodesAreStable`) |
| Shape IDL12x | `idl/model/.../ShapeDiagnostics.kt` | `idl/model/Spec.adoc` | `idl/syntax/.../Codes.kt` (`shape` list, `releasedCodesAreStable`) |
| Read/Decode IDL20x–22x | `idl/encoding/.../Diagnostics.kt` | `idl/encoding/Spec.adoc` (no code table yet) | `idl/encoding/src/commonTest/kotlin/Codes.kt` |
| Conformance IDL30x–31x | `idl/model/.../ConformanceDiagnostics.kt` | `idl/model/Spec.adoc` | `idl/model/src/commonTest/kotlin/Codes.kt` |

## Adding

1. Enum entry `Name("IDLnnn", SEVERITY)` and a `Kind` with a `message` (backticks around names and values, like the existing ones).
2. Report it at the right location (`DeclLocation`/`SchemaLocation`/path); for schema issues make sure `spanOf` points at the offending text.
3. Spec row, `CLAUDE.md` table, and the code-test lists.
4. A test that triggers it (in the topic's test file), and, if it's reachable from a `.gral` input or a schema, a case in `idl/encoding/vectors/*.vectors` with `expect` `<severity> IDLnnn line:col`. Vector lint picks up new enum entries automatically.

## Retiring

Remove the enum entry and kind, every use, and the spec row; drop it from the code-test lists (the stable list skips the number); mark it "retired" in `CLAUDE.md`'s table (and in `PLAN.md`'s notes, if it exists). Never give the number to something else.

Finish with the `verify` skill.
